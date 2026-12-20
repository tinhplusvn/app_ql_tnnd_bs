package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface ChildDataSource {
    val isCloud: Boolean
    fun observeChildren(): Flow<List<ChildRecord>>
    suspend fun addChild(record: ChildRecord): Result<String>
    suspend fun updateChild(childId: String, record: ChildRecord): Result<Unit>
    suspend fun deleteChild(childId: String): Result<Unit>
    suspend fun addChildrenBatch(records: List<ChildRecord>): Result<Int>
    suspend fun deleteAllChildren(ids: List<String>): Result<Int>
}

class FirestoreChildDataSource(
    private val repository: ChildRepository,
    private val userId: String,
) : ChildDataSource {
    override val isCloud: Boolean = true

    override fun observeChildren(): Flow<List<ChildRecord>> = repository.observeChildren(userId)

    override suspend fun addChild(record: ChildRecord): Result<String> = repository.addChild(userId, record)

    override suspend fun updateChild(childId: String, record: ChildRecord): Result<Unit> =
        repository.updateChild(userId, childId, record)

    override suspend fun deleteChild(childId: String): Result<Unit> = repository.deleteChild(userId, childId)

    override suspend fun addChildrenBatch(records: List<ChildRecord>): Result<Int> =
        repository.addChildrenBatch(userId, records)

    override suspend fun deleteAllChildren(ids: List<String>): Result<Int> =
        repository.deleteAllChildren(userId, ids)
}

class LocalChildDataSource(
    private val dao: LocalChildDao,
) : ChildDataSource {
    override val isCloud: Boolean = false

    override fun observeChildren(): Flow<List<ChildRecord>> = dao.observeAll().map { entities ->
        entities.map { it.toChildRecord() }.sortedWith(
            compareBy<ChildRecord> { it.levelEnum.ordinal }
                .thenBy { normalizeText(it.oldVillage) }
                .thenBy { normalizeText(it.className) }
                .thenBy { normalizeText(it.fullName) }
        )
    }

    override suspend fun addChild(record: ChildRecord): Result<String> = try {
        require(record.fullName.isNotBlank()) { "Vui lòng nhập họ và tên." }
        val id = dao.insert(LocalChildEntity.fromRecord(record))
        Result.success(id.toString())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun updateChild(childId: String, record: ChildRecord): Result<Unit> = try {
        require(record.fullName.isNotBlank()) { "Vui lòng nhập họ và tên." }
        val localId = childId.toLongOrNull() ?: error("Mã hồ sơ không hợp lệ.")
        val createdAt = dao.getCreatedAt(localId) ?: System.currentTimeMillis()
        val updated = LocalChildEntity.fromRecord(record, existingLocalId = localId)
            .copy(createdAtMillis = createdAt)
        dao.update(updated)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteChild(childId: String): Result<Unit> = try {
        val localId = childId.toLongOrNull() ?: error("Mã hồ sơ không hợp lệ.")
        dao.deleteById(localId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun addChildrenBatch(records: List<ChildRecord>): Result<Int> = try {
        val valid = records.filter { it.fullName.isNotBlank() }
        if (valid.isEmpty()) return Result.success(0)
        val entities = valid.map { LocalChildEntity.fromRecord(it) }
        dao.insertAll(entities)
        Result.success(entities.size)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteAllChildren(ids: List<String>): Result<Int> = try {
        val count = dao.getAllOnce().size
        dao.deleteAll()
        Result.success(count)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
