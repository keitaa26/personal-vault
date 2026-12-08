package com.personalvault.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.personalvault.app.core.database.entity.FinanceTransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceTransactionDao {
    @Query("SELECT * FROM finance_transactions ORDER BY transaction_date DESC, updated_at DESC")
    fun observeAll(): Flow<List<FinanceTransactionEntity>>

    @Query("SELECT * FROM finance_transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): FinanceTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FinanceTransactionEntity)

    @Query("DELETE FROM finance_transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM finance_transactions WHERE category_id = :categoryId")
    suspend fun countByCategoryId(categoryId: String): Int

    @Query("UPDATE finance_transactions SET category_id = :toCategoryId, updated_at = :updatedAt WHERE category_id = :fromCategoryId")
    suspend fun reassignCategory(fromCategoryId: String, toCategoryId: String?, updatedAt: Long)
}
