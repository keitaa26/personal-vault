package com.personalvault.app.domain.model

/**
 * Domain model for a private encrypted note (UC-07).
 */
data class PrivateNote(
    val id: String,
    val categoryId: String?,
    val title: String,
    val body: String,
    val tags: List<String>,
    val createdAt: Long,
    val updatedAt: Long
)
