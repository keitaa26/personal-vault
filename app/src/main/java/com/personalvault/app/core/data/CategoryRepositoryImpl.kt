package com.personalvault.app.core.data

import androidx.room.withTransaction
import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.database.SqlCipherVaultDatabaseManager
import com.personalvault.app.core.database.entity.CategoryEntity
import com.personalvault.app.core.security.VaultSessionManager
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.model.Category
import com.personalvault.app.domain.model.VaultModuleType
import com.personalvault.app.domain.repository.CategoryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryRepositoryImpl(
    private val dispatchers: DispatcherProvider,
    private val databaseManager: SqlCipherVaultDatabaseManager,
    private val sessionManager: VaultSessionManager,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : CategoryRepository {

    override fun observeCategories(moduleType: VaultModuleType): Flow<List<Category>> {
        return sessionManager.sessionState.flatMapLatest { state ->
            val db = if (state == VaultSessionState.UNLOCKED) {
                databaseManager.requireOpenDatabase()
            } else {
                null
            }
            if (db == null) {
                flowOf(emptyList())
            } else {
                db.categoryDao().observeByModule(moduleType.name).map { entities ->
                    entities.map { it.toDomain() }
                }
            }
        }
    }

    override suspend fun ensureDefaultCategories(moduleType: VaultModuleType): AppResult<Unit> =
        withContext(dispatchers.io) {
            val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            try {
                if (db.categoryDao().countAllByModule(moduleType.name) == 0) {
                    val now = clockMs()
                    val defaults = defaultNamesFor(moduleType).mapIndexed { index, name ->
                        CategoryEntity(
                            id = UUID.randomUUID().toString(),
                            moduleType = moduleType.name,
                            name = name,
                            normalizedName = normalizeName(name),
                            icon = null,
                            color = null,
                            sortOrder = index,
                            isSystem = true,
                            createdAt = now,
                            updatedAt = now
                        )
                    }
                    if (defaults.isNotEmpty()) {
                        db.categoryDao().insertAll(defaults)
                    }
                }
                AppResult.Success(Unit)
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "category_seed"))
            }
        }

    override suspend fun createCategory(
        moduleType: VaultModuleType,
        name: String,
        icon: String?,
        color: String?
    ): AppResult<Category> = withContext(dispatchers.io) {
        val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
        val trimmed = name.trim()
        val normalized = normalizeName(trimmed)
        try {
            val existing = db.categoryDao().findByNormalizedName(moduleType.name, normalized)
            if (existing != null) {
                return@withContext AppResult.Failure(
                    VaultError.InvalidInput(
                        field = "name",
                        reason = "Kategori \"$trimmed\" sudah ada di modul ini."
                    )
                )
            }
            val existingList = db.categoryDao().getByModule(moduleType.name)
            val nextOrder = (existingList.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val now = clockMs()
            val entity = CategoryEntity(
                id = UUID.randomUUID().toString(),
                moduleType = moduleType.name,
                name = trimmed,
                normalizedName = normalized,
                icon = icon,
                color = color,
                sortOrder = nextOrder,
                isSystem = false,
                createdAt = now,
                updatedAt = now
            )
            db.categoryDao().insert(entity)
            AppResult.Success(entity.toDomain())
        } catch (_: Exception) {
            AppResult.Failure(VaultError.DatabaseFailure(category = "category_create"))
        }
    }

    override suspend fun renameCategory(categoryId: String, newName: String): AppResult<Category> =
        withContext(dispatchers.io) {
            val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            val trimmed = newName.trim()
            val normalized = normalizeName(trimmed)
            try {
                val target = db.categoryDao().getById(categoryId)
                    ?: return@withContext AppResult.Failure(
                        VaultError.InvalidInput(reason = "Kategori tidak ditemukan.")
                    )
                val conflict = db.categoryDao().findByNormalizedName(target.moduleType, normalized)
                if (conflict != null && conflict.id != categoryId) {
                    return@withContext AppResult.Failure(
                        VaultError.InvalidInput(
                            field = "name",
                            reason = "Kategori \"$trimmed\" sudah digunakan."
                        )
                    )
                }
                val updated = target.copy(
                    name = trimmed,
                    normalizedName = normalized,
                    updatedAt = clockMs()
                )
                db.categoryDao().update(updated)
                AppResult.Success(updated.toDomain())
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "category_rename"))
            }
        }

    override suspend fun countUsage(moduleType: VaultModuleType, categoryId: String): AppResult<Int> =
        withContext(dispatchers.io) {
            val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
            try {
                val count = when (moduleType) {
                    VaultModuleType.PASSWORD -> db.passwordEntryDao().countByCategoryId(categoryId)
                    VaultModuleType.TUTORIAL -> db.tutorialLinkDao().countByCategoryId(categoryId)
                    VaultModuleType.FINANCE -> db.financeTransactionDao().countByCategoryId(categoryId)
                    VaultModuleType.NOTE -> db.privateNoteDao().countByCategoryId(categoryId)
                    VaultModuleType.DOCUMENT -> db.documentDao().countByCategoryId(categoryId)
                    else -> 0
                }
                AppResult.Success(count)
            } catch (_: Exception) {
                AppResult.Failure(VaultError.DatabaseFailure(category = "category_usage"))
            }
        }

    override suspend fun deleteCategorySafely(
        moduleType: VaultModuleType,
        categoryId: String,
        replacementCategoryId: String?
    ): AppResult<Unit> = withContext(dispatchers.io) {
        val db = requireUnlockedDb() ?: return@withContext AppResult.Failure(VaultError.VaultLocked)
        try {
            val target = db.categoryDao().getById(categoryId)
                ?: return@withContext AppResult.Failure(
                    VaultError.InvalidInput(reason = "Kategori tidak ditemukan.")
                )
            if (target.moduleType != moduleType.name) {
                return@withContext AppResult.Failure(
                    VaultError.InvalidInput(reason = "Kategori tidak sesuai modul.")
                )
            }
            if (replacementCategoryId != null) {
                val replacement = db.categoryDao().getById(replacementCategoryId)
                if (replacement == null || replacement.moduleType != moduleType.name) {
                    return@withContext AppResult.Failure(
                        VaultError.InvalidInput(reason = "Kategori pengganti tidak valid.")
                    )
                }
            }

            val now = clockMs()
            db.withTransaction {
                when (moduleType) {
                    VaultModuleType.PASSWORD -> db.passwordEntryDao().reassignCategory(
                        fromCategoryId = categoryId,
                        toCategoryId = replacementCategoryId,
                        updatedAt = now
                    )
                    VaultModuleType.TUTORIAL -> db.tutorialLinkDao().reassignCategory(
                        fromCategoryId = categoryId,
                        toCategoryId = replacementCategoryId,
                        updatedAt = now
                    )
                    VaultModuleType.FINANCE -> db.financeTransactionDao().reassignCategory(
                        fromCategoryId = categoryId,
                        toCategoryId = replacementCategoryId,
                        updatedAt = now
                    )
                    VaultModuleType.NOTE -> db.privateNoteDao().reassignCategory(
                        fromCategoryId = categoryId,
                        toCategoryId = replacementCategoryId,
                        updatedAt = now
                    )
                    VaultModuleType.DOCUMENT -> db.documentDao().reassignCategory(
                        fromCategoryId = categoryId,
                        toCategoryId = replacementCategoryId,
                        updatedAt = now
                    )
                    else -> Unit
                }
                db.categoryDao().deleteById(categoryId)
            }
            AppResult.Success(Unit)
        } catch (_: Exception) {
            AppResult.Failure(VaultError.DatabaseFailure(category = "category_delete"))
        }
    }

    private fun requireUnlockedDb() =
        if (sessionManager.sessionState.value == VaultSessionState.UNLOCKED) {
            databaseManager.requireOpenDatabase()
        } else {
            null
        }

    private fun normalizeName(name: String): String = name.trim().lowercase()

    private fun defaultNamesFor(moduleType: VaultModuleType): List<String> = when (moduleType) {
        VaultModuleType.PASSWORD -> listOf(
            "Media Sosial",
            "Email",
            "Kerja & Kampus",
            "Developer & Hosting",
            "Lainnya"
        )
        VaultModuleType.TUTORIAL -> listOf(
            "Pemrograman",
            "Desain & Video",
            "Produktivitas",
            "Lainnya"
        )
        VaultModuleType.FINANCE -> listOf(
            "Gaji & Pendapatan",
            "Makan & Minum",
            "Transportasi",
            "Tagihan & Utilitas",
            "Belanja",
            "Lainnya"
        )
        VaultModuleType.NOTE -> listOf(
            "Pribadi",
            "Ide & Proyek",
            "Penting",
            "Lainnya"
        )
        VaultModuleType.DOCUMENT -> listOf(
            "Identitas",
            "Keuangan & Pajak",
            "Pendidikan & Kerja",
            "Sertifikat",
            "Lainnya"
        )
        else -> emptyList()
    }

    private fun CategoryEntity.toDomain(): Category = Category(
        id = id,
        moduleType = VaultModuleType.valueOf(moduleType),
        name = name,
        icon = icon,
        color = color,
        sortOrder = sortOrder,
        isSystem = isSystem,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
