package com.personalvault.app.domain.repository

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.VaultModuleType
import kotlinx.coroutines.flow.Flow

/**
 * Repository contract for module-scoped categories.
 */
interface CategoryRepository {
    fun observeCategories(moduleType: VaultModuleType): Flow<List<Category>>
    suspend fun ensureDefaultCategories(moduleType: VaultModuleType): AppResult<Unit>
    suspend fun createCategory(
        moduleType: VaultModuleType,
        name: String,
        icon: String? = null,
        color: String? = null
    ): AppResult<Category>
    suspend fun renameCategory(categoryId: String, newName: String): AppResult<Category>
    suspend fun countUsage(moduleType: VaultModuleType, categoryId: String): AppResult<Int>
    suspend fun deleteCategorySafely(
        moduleType: VaultModuleType,
        categoryId: String,
        replacementCategoryId: String? = null
    ): AppResult<Unit>
}
