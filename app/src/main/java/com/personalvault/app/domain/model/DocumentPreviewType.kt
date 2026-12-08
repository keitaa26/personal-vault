package com.personalvault.app.domain.model

/**
 * Supported local preview categories in Document Vault MVP.
 */
enum class DocumentPreviewType(val displayLabel: String) {
    PDF("PDF"),
    IMAGE("Gambar"),
    PLAIN_TEXT("Teks"),
    UNSUPPORTED("Tanpa Preview");

    companion object {
        fun fromMimeType(mimeType: String?): DocumentPreviewType {
            val normalized = mimeType?.trim()?.lowercase()?.substringBefore(';').orEmpty()
            return when (normalized) {
                "application/pdf" -> PDF
                "image/jpeg", "image/jpg", "image/png", "image/webp" -> IMAGE
                "text/plain", "text/markdown", "text/csv", "application/json" -> PLAIN_TEXT
                else -> UNSUPPORTED
            }
        }
    }
}
