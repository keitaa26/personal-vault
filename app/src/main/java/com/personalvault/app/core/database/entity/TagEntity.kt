package com.personalvault.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Shared normalized tag entity used across taggable modules.
 */
@Entity(
    tableName = "tags",
    indices = [
        Index(
            value = ["normalized_name"],
            unique = true,
            name = "idx_tags_normalized_name"
        )
    ]
)
data class TagEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "normalized_name")
    val normalizedName: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
