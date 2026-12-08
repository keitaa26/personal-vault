package com.personalvault.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Module-scoped category entity (`PASSWORD`, `TUTORIAL`, `FINANCE`, `NOTE`, `DOCUMENT`).
 */
@Entity(
    tableName = "categories",
    indices = [
        Index(
            value = ["module_type", "normalized_name"],
            unique = true,
            name = "idx_categories_module_name"
        )
    ]
)
data class CategoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "module_type")
    val moduleType: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "normalized_name")
    val normalizedName: String,
    @ColumnInfo(name = "icon")
    val icon: String?,
    @ColumnInfo(name = "color")
    val color: String?,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
    @ColumnInfo(name = "is_system")
    val isSystem: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)
