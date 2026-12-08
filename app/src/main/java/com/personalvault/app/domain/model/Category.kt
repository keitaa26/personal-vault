package com.personalvault.app.domain.model

/**
 * Domain model for a module-scoped category.
 */
data class Category(
    val id: String,
    val moduleType: VaultModuleType,
    val name: String,
    val icon: String? = null,
    val color: String? = null,
    val sortOrder: Int = 0,
    val isSystem: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
