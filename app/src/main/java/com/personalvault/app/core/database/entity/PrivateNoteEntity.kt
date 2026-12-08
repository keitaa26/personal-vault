package com.personalvault.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Private note entity with AES-256-GCM field-level encryption for both title and body
 * inside the SQLCipher-encrypted database.
 */
@Entity(
    tableName = "private_notes",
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
            value = ["category_id", "updated_at"],
            name = "idx_private_notes_category_updated"
        )
    ]
)
data class PrivateNoteEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String?,
    @ColumnInfo(name = "title_ciphertext")
    val titleCiphertext: ByteArray,
    @ColumnInfo(name = "title_nonce")
    val titleNonce: ByteArray,
    @ColumnInfo(name = "body_ciphertext")
    val bodyCiphertext: ByteArray,
    @ColumnInfo(name = "body_nonce")
    val bodyNonce: ByteArray,
    @ColumnInfo(name = "crypto_version")
    val cryptoVersion: Int,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PrivateNoteEntity) return false
        return id == other.id &&
            categoryId == other.categoryId &&
            titleCiphertext.contentEquals(other.titleCiphertext) &&
            titleNonce.contentEquals(other.titleNonce) &&
            bodyCiphertext.contentEquals(other.bodyCiphertext) &&
            bodyNonce.contentEquals(other.bodyNonce) &&
            cryptoVersion == other.cryptoVersion &&
            createdAt == other.createdAt &&
            updatedAt == other.updatedAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + (categoryId?.hashCode() ?: 0)
        result = 31 * result + titleCiphertext.contentHashCode()
        result = 31 * result + titleNonce.contentHashCode()
        result = 31 * result + bodyCiphertext.contentHashCode()
        result = 31 * result + bodyNonce.contentHashCode()
        result = 31 * result + cryptoVersion
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + updatedAt.hashCode()
        return result
    }
}
