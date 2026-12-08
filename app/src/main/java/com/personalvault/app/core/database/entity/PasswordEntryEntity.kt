package com.personalvault.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Password vault entry storing encrypted password and optional encrypted notes inside
 * the SQLCipher-encrypted database (defense-in-depth).
 */
@Entity(
    tableName = "password_entries",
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
            name = "idx_password_category_updated"
        )
    ]
)
data class PasswordEntryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String?,
    @ColumnInfo(name = "service_name")
    val serviceName: String,
    @ColumnInfo(name = "username")
    val username: String?,
    @ColumnInfo(name = "password_ciphertext")
    val passwordCiphertext: ByteArray,
    @ColumnInfo(name = "password_nonce")
    val passwordNonce: ByteArray,
    @ColumnInfo(name = "password_crypto_version")
    val passwordCryptoVersion: Int,
    @ColumnInfo(name = "login_url")
    val loginUrl: String?,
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
        if (other !is PasswordEntryEntity) return false
        return id == other.id &&
            categoryId == other.categoryId &&
            serviceName == other.serviceName &&
            username == other.username &&
            passwordCiphertext.contentEquals(other.passwordCiphertext) &&
            passwordNonce.contentEquals(other.passwordNonce) &&
            passwordCryptoVersion == other.passwordCryptoVersion &&
            loginUrl == other.loginUrl &&
            notesCiphertext.contentEqualsOrNull(other.notesCiphertext) &&
            notesNonce.contentEqualsOrNull(other.notesNonce) &&
            createdAt == other.createdAt &&
            updatedAt == other.updatedAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + (categoryId?.hashCode() ?: 0)
        result = 31 * result + serviceName.hashCode()
        result = 31 * result + (username?.hashCode() ?: 0)
        result = 31 * result + passwordCiphertext.contentHashCode()
        result = 31 * result + passwordNonce.contentHashCode()
        result = 31 * result + passwordCryptoVersion
        result = 31 * result + (loginUrl?.hashCode() ?: 0)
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
