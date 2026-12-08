package com.personalvault.app.domain.usecase.categories

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.CategoryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class ManageCategoriesUseCaseTest {

    private class FakeCategoryRepository : CategoryRepository {
        val items = linkedMapOf<String, Category>()
        val usageMap = mutableMapOf<String, Int>()
        var lastReassignedTo: String? = null
        private val flow = MutableStateFlow<List<Category>>(emptyList())

        override fun observeCategories(moduleType: VaultModuleType): Flow<List<Category>> = flow

        override suspend fun ensureDefaultCategories(moduleType: VaultModuleType): AppResult<Unit> =
            AppResult.Success(Unit)

        override suspend fun createCategory(
            moduleType: VaultModuleType,
            name: String,
            icon: String?,
            color: String?
        ): AppResult<Category> {
            val dup = items.values.any {
                it.moduleType == moduleType && it.name.equals(name.trim(), ignoreCase = true)
            }
            if (dup) {
                return AppResult.Failure(VaultError.InvalidInput(field = "name", reason = "Duplicate"))
            }
            val cat = Category(
                id = UUID.randomUUID().toString(),
                moduleType = moduleType,
                name = name.trim(),
                createdAt = 1L,
                updatedAt = 1L
            )
            items[cat.id] = cat
            flow.value = items.values.toList()
            return AppResult.Success(cat)
        }

        override suspend fun renameCategory(categoryId: String, newName: String): AppResult<Category> {
            val current = items[categoryId] ?: return AppResult.Failure(VaultError.InvalidInput(reason = "Missing"))
            val updated = current.copy(name = newName.trim())
            items[categoryId] = updated
            flow.value = items.values.toList()
            return AppResult.Success(updated)
        }

        override suspend fun countUsage(moduleType: VaultModuleType, categoryId: String): AppResult<Int> =
            AppResult.Success(usageMap[categoryId] ?: 0)

        override suspend fun deleteCategorySafely(
            moduleType: VaultModuleType,
            categoryId: String,
            replacementCategoryId: String?
        ): AppResult<Unit> {
            lastReassignedTo = replacementCategoryId
            items.remove(categoryId)
            flow.value = items.values.toList()
            return AppResult.Success(Unit)
        }
    }

    @Test
    fun createAndDeleteCategory_enforcesValidationAndSafeReplacement() = runTest {
        val repo = FakeCategoryRepository()
        val useCase = ManageCategoriesUseCase(repo)

        val emptyName = useCase.createCategory(VaultModuleType.PASSWORD, "   ")
        assertTrue(emptyName is AppResult.Failure)

        val first = useCase.createCategory(VaultModuleType.PASSWORD, "Banking")
        assertTrue(first is AppResult.Success)
        val firstCat = (first as AppResult.Success).value

        val duplicate = useCase.createCategory(VaultModuleType.PASSWORD, "banking")
        assertTrue(duplicate is AppResult.Failure)

        val second = (useCase.createCategory(VaultModuleType.PASSWORD, "Other") as AppResult.Success).value

        val selfDelete = useCase.deleteCategory(
            moduleType = VaultModuleType.PASSWORD,
            categoryId = firstCat.id,
            replacementCategoryId = firstCat.id
        )
        assertTrue(selfDelete is AppResult.Failure)

        val safeDelete = useCase.deleteCategory(
            moduleType = VaultModuleType.PASSWORD,
            categoryId = firstCat.id,
            replacementCategoryId = second.id
        )
        assertTrue(safeDelete is AppResult.Success)
        assertEquals(second.id, repo.lastReassignedTo)
        assertEquals(1, repo.items.size)
    }
}
