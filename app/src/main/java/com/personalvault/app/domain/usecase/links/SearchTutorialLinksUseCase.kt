package com.personalvault.app.domain.usecase.links

import com.personalvault.app.domain.model.TutorialLink
import com.personalvault.app.domain.model.TutorialSourceType

/**
 * Offline local filtering of tutorial links by keyword, category, and source platform.
 */
class SearchTutorialLinksUseCase {
    fun execute(
        links: List<TutorialLink>,
        query: String,
        selectedCategoryId: String?,
        selectedSourceType: TutorialSourceType?
    ): List<TutorialLink> {
        val normalizedQuery = query.trim().lowercase()
        return links.filter { link ->
            val matchesCategory = selectedCategoryId == null || link.categoryId == selectedCategoryId
            val matchesSource = selectedSourceType == null || link.sourceType == selectedSourceType
            if (!matchesCategory || !matchesSource) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true

            link.title.lowercase().contains(normalizedQuery) ||
                link.url.lowercase().contains(normalizedQuery) ||
                (link.description?.lowercase()?.contains(normalizedQuery) == true) ||
                link.tags.any { it.lowercase().contains(normalizedQuery) }
        }
    }
}
