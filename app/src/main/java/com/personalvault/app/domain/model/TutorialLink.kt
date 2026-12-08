package com.personalvault.app.domain.model

/**
 * Domain model for a saved tutorial or reference link (UC-05).
 */
data class TutorialLink(
    val id: String,
    val categoryId: String?,
    val title: String,
    val url: String,
    val sourceType: TutorialSourceType,
    val description: String?,
    val notes: String?,
    val tags: List<String>,
    val createdAt: Long,
    val updatedAt: Long
)
