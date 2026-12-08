package com.personalvault.app.domain.model

/**
 * Domain model for an imported encrypted document (UC-08).
 */
data class VaultDocument(
    val id: String,
    val categoryId: String?,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val previewType: DocumentPreviewType,
    val createdAt: Long,
    val updatedAt: Long
)
