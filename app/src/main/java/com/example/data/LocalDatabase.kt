package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_children")
data class LocalChildEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val fullName: String,
    val dateOfBirth: String,
    val gender: String,
    val className: String,
    val educationLevel: String,
    val fatherName: String,
    val motherName: String,
    val parentPhone: String,
    val oldVillage: String,
    val currentAddress: String,
    val notes: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toChildRecord(): ChildRecord = ChildRecord(
        id = localId.toString(),
        userId = "local",
        fullName = fullName,
        dateOfBirth = dateOfBirth,
        gender = gender,
        className = className,
        educationLevel = educationLevel,
        fatherName = fatherName,
        motherName = motherName,
        parentPhone = parentPhone,
        oldVillage = oldVillage,
        currentAddress = currentAddress,
        notes = notes,
    )

    companion object {
        fun fromRecord(record: ChildRecord, existingLocalId: Long = 0L): LocalChildEntity {
            val now = System.currentTimeMillis()
            val dob = record.dateOfBirth.trim().take(10)
            val level = (EducationLevel.fromRaw(record.educationLevel) ?: EducationLevel.fromAge(calculateAge(dob))).name
            return LocalChildEntity(
                localId = existingLocalId,
                fullName = record.fullName.trim().take(100),
                dateOfBirth = dob,
                gender = when (record.gender.trim()) {
                    "Nam", "Nữ", "Khác" -> record.gender.trim()
                    else -> "Nam"
                },
                className = record.className.trim().take(40),
                educationLevel = level,
                fatherName = record.fatherName.trim().take(100),
                motherName = record.motherName.trim().take(100),
                parentPhone = record.parentPhone.trim().take(25),
                oldVillage = record.oldVillage.trim().take(80),
                currentAddress = record.currentAddress.trim().take(200),
                notes = record.notes.trim().take(300),
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        }
    }
}

@Dao
interface LocalChildDao {
    @Query("SELECT * FROM local_children ORDER BY localId ASC")
    fun observeAll(): Flow<List<LocalChildEntity>>

    @Query("SELECT * FROM local_children ORDER BY localId ASC")
    suspend fun getAllOnce(): List<LocalChildEntity>

    @Query("SELECT COUNT(*) FROM local_children")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LocalChildEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<LocalChildEntity>): List<Long>

    @Update
    suspend fun update(entity: LocalChildEntity)

    @Query("SELECT createdAtMillis FROM local_children WHERE localId = :id LIMIT 1")
    suspend fun getCreatedAt(id: Long): Long?

    @Query("DELETE FROM local_children WHERE localId = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM local_children")
    suspend fun deleteAll()
}

@Database(entities = [LocalChildEntity::class], version = 1, exportSchema = false)
abstract class LocalDatabase : RoomDatabase() {
    abstract fun childDao(): LocalChildDao

    companion object {
        @Volatile
        private var INSTANCE: LocalDatabase? = null

        fun getInstance(context: Context): LocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalDatabase::class.java,
                    "bansam_local.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
