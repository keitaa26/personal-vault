package com.personalvault.app.domain.model

/**
 * Decrypted password entry returned only on explicit detail/edit requests after authorization.
 */
data class PasswordEntrySecret(
    val summary: PasswordEntrySummary,
    val password: CharArray,
    val notes: String?
) {
    fun clear() {
        password.fill('\u0000')
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PasswordEntrySecret) return false
        return summary == other.summary &&
            password.contentEquals(other.password) &&
            notes == other.notes
    }

    override fun hashCode(): Int {
        var result = summary.hashCode()
        result = 31 * result + password.contentHashCode()
        result = 31 * result + (notes?.hashCode() ?: 0)
        return result
    }
}
