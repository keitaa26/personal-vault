package com.personalvault.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Manual income/expense transaction using integer minor currency units (`amount_minor`).
 */
@Entity(
    tableName = "finance_transactions",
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
            value = ["transaction_date", "transaction_type"],
            name = "idx_finance_date_type"
        ),
        Index(
            value = ["category_id", "transaction_date"],
            name = "idx_finance_category_date"
        )
    ]
)
data class FinanceTransactionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String?,
    @ColumnInfo(name = "transaction_type")
    val transactionType: String,
    @ColumnInfo(name = "amount_minor")
    val amountMinor: Long,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    @ColumnInfo(name = "transaction_date")
    val transactionDate: Long,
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
        if (other !is FinanceTransactionEntity) return false
        return id == other.id &&
            categoryId == other.categoryId &&
            transactionType == other.transactionType &&
            amountMinor == other.amountMinor &&
            currencyCode == other.currencyCode &&
            transactionDate == other.transactionDate &&
            description == other.description &&
            notesCiphertext.contentEqualsOrNull(other.notesCiphertext) &&
            notesNonce.contentEqualsOrNull(other.notesNonce) &&
            createdAt == other.createdAt &&
            updatedAt == other.updatedAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + (categoryId?.hashCode() ?: 0)
        result = 31 * result + transactionType.hashCode()
        result = 31 * result + amountMinor.hashCode()
        result = 31 * result + currencyCode.hashCode()
        result = 31 * result + transactionDate.hashCode()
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
