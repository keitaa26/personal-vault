package com.personalvault.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.personalvault.app.core.database.entity.PasswordEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PasswordEntryDao {
    @Query("SELECT * FROM password_entries ORDER BY updated_at DESC, service_name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<PasswordEntryEntity>>

    @Query("SELECT * FROM password_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PasswordEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PasswordEntryEntity)

    @Query("DELETE FROM password_entries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM password_entries WHERE category_id = :categoryId")
    suspend fun countByCategoryId(categoryId: String): Int

    @Query("UPDATE password_entries SET category_id = :toCategoryId, updated_at = :updatedAt WHERE category_id = :fromCategoryId")
    suspend fun reassignCategory(fromCategoryId: String, toCategoryId: String?, updatedAt: Long)
}
