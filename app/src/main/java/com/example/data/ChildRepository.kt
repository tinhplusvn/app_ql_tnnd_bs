package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChildRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Người dùng cần đăng nhập Google trước khi truy cập dữ liệu." }
        return uid
    }

    private fun childrenCollection(userId: String) =
        db.collection("users").document(userId).collection("children")

    fun observeChildren(userId: String): Flow<List<ChildRecord>> = flow {
        require(userId.isNotBlank()) { "Thiếu mã người dùng." }
        val path = "users/$userId/children"
        emitAll(
            childrenCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChildRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ChildRecord> { it.levelEnum.ordinal }
                            .thenBy { normalizeText(it.oldVillage) }
                            .thenBy { normalizeText(it.className) }
                            .thenBy { normalizeText(it.fullName) }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    private fun buildValidatedPayload(uid: String, record: ChildRecord, includeCreateFields: Boolean): Map<String, Any> {
        val fullName = record.fullName.trim().take(100)
        require(fullName.isNotEmpty()) { "Vui lòng nhập họ và tên." }

        val dateOfBirth = record.dateOfBirth.trim().take(10)
        val gender = when (record.gender.trim()) {
            "Nam", "Nữ", "Khác" -> record.gender.trim()
            else -> "Nam"
        }
        val educationLevel = (EducationLevel.fromRaw(record.educationLevel) ?: EducationLevel.fromAge(calculateAge(dateOfBirth))).name
        val payload = mutableMapOf<String, Any>(
            "fullName" to fullName,
            "dateOfBirth" to dateOfBirth,
            "gender" to gender,
            "className" to record.className.trim().take(40),
            "educationLevel" to educationLevel,
            "fatherName" to record.fatherName.trim().take(100),
            "motherName" to record.motherName.trim().take(100),
            "parentPhone" to record.parentPhone.trim().take(25),
            "oldVillage" to record.oldVillage.trim().take(80),
            "currentAddress" to record.currentAddress.trim().take(200),
            "notes" to record.notes.trim().take(300),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (includeCreateFields) {
            payload["userId"] = uid
            payload["createdAt"] = FieldValue.serverTimestamp()
        }
        return payload
    }

    suspend fun addChild(userId: String, record: ChildRecord): Result<String> {
        var docPath = "users/$userId/children"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Tài khoản đăng nhập đã thay đổi." }
            val docRef = childrenCollection(uid).document()
            docPath = docRef.path
            val payload = buildValidatedPayload(uid, record, includeCreateFields = true)
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateChild(userId: String, childId: String, record: ChildRecord): Result<Unit> {
        val docPath = "users/$userId/children/$childId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Tài khoản đăng nhập đã thay đổi." }
            require(childId.isNotBlank()) { "Mã hồ sơ không hợp lệ." }
            val payload = buildValidatedPayload(uid, record, includeCreateFields = false)
            childrenCollection(uid).document(childId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteChild(userId: String, childId: String): Result<Unit> {
        val docPath = "users/$userId/children/$childId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Tài khoản đăng nhập đã thay đổi." }
            require(childId.isNotBlank()) { "Mã hồ sơ không hợp lệ." }
            childrenCollection(uid).document(childId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addChildrenBatch(userId: String, records: List<ChildRecord>): Result<Int> {
        val colPath = "users/$userId/children"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Tài khoản đăng nhập đã thay đổi." }
            val valid = records.filter { it.fullName.isNotBlank() }
            if (valid.isEmpty()) return Result.success(0)

            var written = 0
            // Firestore WriteBatch limit is 500 operations
            valid.chunked(400).forEach { chunk ->
                val batch = db.batch()
                val col = childrenCollection(uid)
                chunk.forEach { record ->
                    val docRef = col.document()
                    val payload = buildValidatedPayload(uid, record, includeCreateFields = true)
                    batch.set(docRef, payload)
                }
                batch.commit().await()
                written += chunk.size
            }
            Result.success(written)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAllChildren(userId: String, ids: List<String>): Result<Int> {
        val colPath = "users/$userId/children"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Tài khoản đăng nhập đã thay đổi." }
            var deleted = 0
            ids.filter { it.isNotBlank() }.chunked(400).forEach { chunk ->
                val batch = db.batch()
                val col = childrenCollection(uid)
                chunk.forEach { id -> batch.delete(col.document(id)) }
                batch.commit().await()
                deleted += chunk.size
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }
}
