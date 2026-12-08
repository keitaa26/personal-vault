package com.personalvault.app.domain.usecase.links

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.TutorialLink
import com.personalvault.app.domain.model.TutorialSourceType
import com.personalvault.app.domain.repository.TutorialLinkRepository

/**
 * Validates and persists a tutorial link along with normalized deduplicated tags.
 */
class SaveTutorialLinkUseCase(
    private val validateUrlUseCase: ValidateTutorialUrlUseCase,
    private val tutorialLinkRepository: TutorialLinkRepository
) {
    suspend fun execute(
        linkId: String?,
        categoryId: String?,
        title: String,
        url: String,
        sourceType: TutorialSourceType?,
        description: String?,
        notes: String?,
        rawTags: List<String>
    ): AppResult<TutorialLink> {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            return AppResult.Failure(
                VaultError.InvalidInput(field = "title", reason = "Judul tutorial wajib diisi.")
            )
        }

        val validatedUrl = when (val urlResult = validateUrlUseCase.execute(url)) {
            is AppResult.Success -> urlResult.value
            is AppResult.Failure -> return urlResult
        }

        val normalizedTags = normalizeTags(rawTags)
        val resolvedSource = sourceType ?: TutorialSourceType.inferFromUrl(validatedUrl)

        return tutorialLinkRepository.saveLink(
            linkId = linkId,
            categoryId = categoryId?.takeIf { it.isNotBlank() },
            title = trimmedTitle,
            url = validatedUrl,
            sourceType = resolvedSource,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            notes = notes?.trim()?.takeIf { it.isNotEmpty() },
            tags = normalizedTags
        )
    }

    private fun normalizeTags(rawTags: List<String>): List<String> {
        val seen = linkedSetOf<String>()
        val result = mutableListOf<String>()
        for (tag in rawTags) {
            val trimmed = tag.trim()
            if (trimmed.isNotEmpty()) {
                val key = trimmed.lowercase()
                if (seen.add(key)) {
                    result.add(trimmed)
                }
            }
        }
        return result
    }
}
