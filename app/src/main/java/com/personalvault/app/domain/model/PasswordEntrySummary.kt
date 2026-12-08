package com.personalvault.app.domain.model

/**
 * Non-secret password entry summary for lists and search. Never holds the plaintext password.
 */
data class PasswordEntrySummary(
    val id: String,
    val categoryId: String?,
    val serviceName: String,
    val username: String?,
    val loginUrl: String?,
    val hasNotes: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)
