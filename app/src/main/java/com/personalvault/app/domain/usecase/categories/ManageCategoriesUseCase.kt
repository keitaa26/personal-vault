package com.personalvault.app.domain.usecase.categories

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.Flow

/**
 * UC-09 / FL-11: Validates and orchestrates module-scoped category management.
 */
class ManageCategoriesUseCase(
    private val categoryRepository: CategoryRepository
) {
    fun observeCategories(moduleType: VaultModuleType): Flow<List<Category>> =
        categoryRepository.observeCategories(moduleType)

    suspend fun ensureDefaults(moduleType: VaultModuleType): AppResult<Unit> =
        categoryRepository.ensureDefaultCategories(moduleType)

    suspend fun createCategory(
        moduleType: VaultModuleType,
        name: String,
        icon: String? = null,
        color: String? = null
    ): AppResult<Category> {
        val validatedName = validateName(name)
            ?: return AppResult.Failure(
                VaultError.InvalidInput(
                    field = "name",
                    reason = "Nama kategori wajib diisi (maksimal $MAX_CATEGORY_NAME_LENGTH karakter)."
                )
            )
        return categoryRepository.createCategory(
            moduleType = moduleType,
            name = validatedName,
            icon = icon,
            color = color
        )
    }

    suspend fun renameCategory(categoryId: String, newName: String): AppResult<Category> {
        val validatedName = validateName(newName)
            ?: return AppResult.Failure(
                VaultError.InvalidInput(
                    field = "name",
                    reason = "Nama kategori wajib diisi (maksimal $MAX_CATEGORY_NAME_LENGTH karakter)."
                )
            )
        return categoryRepository.renameCategory(categoryId, validatedName)
    }

    suspend fun getUsageCount(moduleType: VaultModuleType, categoryId: String): AppResult<Int> =
        categoryRepository.countUsage(moduleType, categoryId)

    suspend fun deleteCategory(
        moduleType: VaultModuleType,
        categoryId: String,
        replacementCategoryId: String? = null
    ): AppResult<Unit> {
        if (replacementCategoryId == categoryId) {
            return AppResult.Failure(
                VaultError.InvalidInput(
                    field = "replacementCategoryId",
                    reason = "Kategori pengganti tidak boleh sama dengan kategori yang dihapus."
                )
            )
        }
        return categoryRepository.deleteCategorySafely(
            moduleType = moduleType,
            categoryId = categoryId,
            replacementCategoryId = replacementCategoryId
        )
    }

    private fun validateName(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_CATEGORY_NAME_LENGTH) {
            return null
        }
        return trimmed
    }

    companion object {
        const val MAX_CATEGORY_NAME_LENGTH = 50
    }
}
