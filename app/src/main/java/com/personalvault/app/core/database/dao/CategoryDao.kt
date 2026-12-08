package com.personalvault.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.personalvault.app.core.database.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE module_type = :moduleType ORDER BY sort_order ASC, name COLLATE NOCASE ASC")
    fun observeByModule(moduleType: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE module_type = :moduleType ORDER BY sort_order ASC, name COLLATE NOCASE ASC")
    suspend fun getByModule(moduleType: String): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE module_type = :moduleType AND normalized_name = :normalizedName LIMIT 1")
    suspend fun findByNormalizedName(moduleType: String, normalizedName: String): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories WHERE module_type = :moduleType")
    suspend fun countAllByModule(moduleType: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String)
}
