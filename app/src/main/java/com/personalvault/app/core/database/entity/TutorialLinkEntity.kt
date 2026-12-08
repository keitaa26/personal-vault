package com.personalvault.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Saved tutorial or reference URL with optional encrypted private notes.
 */
@Entity(
    tableName = "tutorial_links",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(
            value = ["category_id", "created_at"],
            name = "idx_tutorial_category_created"
        )
    ]
)
data class TutorialLinkEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String?,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "url")
    val url: String,
    @ColumnInfo(name = "source_type")
    val sourceType: String?,
    @ColumnInfo(name = "description")
    val description: String?,
    @ColumnInfo(name = "notes_ciphertext")
    val notesCiphertext: ByteArray?,
    @ColumnInfo(name = "notes_nonce")
    val notesNonce: ByteArray?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TutorialLinkEntity) return false
        return id == other.id &&
            categoryId == other.categoryId &&
            title == other.title &&
            url == other.url &&
            sourceType == other.sourceType &&
            description == other.description &&
            notesCiphertext.contentEqualsOrNull(other.notesCiphertext) &&
            notesNonce.contentEqualsOrNull(other.notesNonce) &&
            createdAt == other.createdAt &&
            updatedAt == other.updatedAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + (categoryId?.hashCode() ?: 0)
        result = 31 * result + title.hashCode()
        result = 31 * result + url.hashCode()
        result = 31 * result + (sourceType?.hashCode() ?: 0)
        result = 31 * result + (description?.hashCode() ?: 0)
        result = 31 * result + (notesCiphertext?.contentHashCode() ?: 0)
        result = 31 * result + (notesNonce?.contentHashCode() ?: 0)
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + updatedAt.hashCode()
        return result
    }
}

private fun ByteArray?.contentEqualsOrNull(other: ByteArray?): Boolean = when {
    this == null && other == null -> true
    this != null && other != null -> this.contentEquals(other)
    else -> false
}
