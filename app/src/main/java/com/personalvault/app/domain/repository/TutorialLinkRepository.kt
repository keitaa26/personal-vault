package com.personalvault.app.domain.repository

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.domain.model.TutorialLink
import com.personalvault.app.domain.model.TutorialSourceType
import kotlinx.coroutines.flow.Flow

/**
 * Repository contract for Tutorial & Link Manager CRUD operations.
 */
interface TutorialLinkRepository {
    fun observeLinks(): Flow<List<TutorialLink>>
    suspend fun getLinkById(linkId: String): AppResult<TutorialLink>
    suspend fun saveLink(
        linkId: String?,
        categoryId: String?,
        title: String,
        url: String,
        sourceType: TutorialSourceType,
        description: String?,
        notes: String?,
        tags: List<String>
    ): AppResult<TutorialLink>
    suspend fun deleteLink(linkId: String): AppResult<Unit>
}
