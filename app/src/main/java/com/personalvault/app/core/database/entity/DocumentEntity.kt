package com.personalvault.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Document metadata entity. File contents are stored separately as chunked AEAD-encrypted
 * files inside app-private storage (`vault/documents/<opaque-id>.bin`).
 */
@Entity(
    tableName = "documents",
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
            name = "idx_documents_category_created"
        ),
        Index(
            value = ["encrypted_relative_path"],
            unique = true,
            name = "idx_documents_encrypted_path"
        )
    ]
)
data class DocumentEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String?,
    @ColumnInfo(name = "display_name_ciphertext")
    val displayNameCiphertext: ByteArray,
    @ColumnInfo(name = "display_name_nonce")
    val displayNameNonce: ByteArray,
    @ColumnInfo(name = "mime_type")
    val mimeType: String?,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "encrypted_relative_path")
    val encryptedRelativePath: String,
    @ColumnInfo(name = "file_crypto_version")
    val fileCryptoVersion: Int,
    @ColumnInfo(name = "file_nonce")
    val fileNonce: ByteArray,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DocumentEntity) return false
        return id == other.id &&
            categoryId == other.categoryId &&
            displayNameCiphertext.contentEquals(other.displayNameCiphertext) &&
            displayNameNonce.contentEquals(other.displayNameNonce) &&
            mimeType == other.mimeType &&
            sizeBytes == other.sizeBytes &&
            encryptedRelativePath == other.encryptedRelativePath &&
            fileCryptoVersion == other.fileCryptoVersion &&
            fileNonce.contentEquals(other.fileNonce) &&
            createdAt == other.createdAt &&
            updatedAt == other.updatedAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + (categoryId?.hashCode() ?: 0)
        result = 31 * result + displayNameCiphertext.contentHashCode()
        result = 31 * result + displayNameNonce.contentHashCode()
        result = 31 * result + (mimeType?.hashCode() ?: 0)
        result = 31 * result + sizeBytes.hashCode()
        result = 31 * result + encryptedRelativePath.hashCode()
        result = 31 * result + fileCryptoVersion
        result = 31 * result + fileNonce.contentHashCode()
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + updatedAt.hashCode()
        return result
    }
}
