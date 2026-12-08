package com.personalvault.app.domain.usecase.password

import com.personalvault.app.domain.model.PasswordEntrySummary

/**
 * Local in-memory filtering of password entry summaries without touching plaintext passwords.
 */
class SearchPasswordEntriesUseCase {
    fun execute(
        entries: List<PasswordEntrySummary>,
        query: String,
        selectedCategoryId: String?
    ): List<PasswordEntrySummary> {
        val normalizedQuery = query.trim().lowercase()
        return entries.filter { entry ->
            val matchesCategory = selectedCategoryId == null || entry.categoryId == selectedCategoryId
            if (!matchesCategory) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true

            entry.serviceName.lowercase().contains(normalizedQuery) ||
                (entry.username?.lowercase()?.contains(normalizedQuery) == true) ||
                (entry.loginUrl?.lowercase()?.contains(normalizedQuery) == true)
        }
    }
}
