package com.personalvault.app.domain.usecase.links

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.domain.model.TutorialLink
import com.personalvault.app.domain.model.TutorialSourceType
import com.personalvault.app.domain.repository.TutorialLinkRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class TutorialLinksUseCasesTest {

    private class FakeTutorialLinkRepository : TutorialLinkRepository {
        val saved = linkedMapOf<String, TutorialLink>()
        private val flow = MutableStateFlow<List<TutorialLink>>(emptyList())

        override fun observeLinks(): Flow<List<TutorialLink>> = flow

        override suspend fun getLinkById(linkId: String): AppResult<TutorialLink> =
            saved[linkId]?.let { AppResult.Success(it) }
                ?: AppResult.Failure(VaultError.InvalidInput(reason = "Not found"))

        override suspend fun saveLink(
            linkId: String?,
            categoryId: String?,
            title: String,
            url: String,
            sourceType: TutorialSourceType,
            description: String?,
            notes: String?,
            tags: List<String>
        ): AppResult<TutorialLink> {
            val id = linkId ?: UUID.randomUUID().toString()
            val item = TutorialLink(
                id = id,
                categoryId = categoryId,
                title = title,
                url = url,
                sourceType = sourceType,
                description = description,
                notes = notes,
                tags = tags,
                createdAt = 1L,
                updatedAt = 1L
            )
            saved[id] = item
            flow.value = saved.values.toList()
            return AppResult.Success(item)
        }

        override suspend fun deleteLink(linkId: String): AppResult<Unit> {
            saved.remove(linkId)
            flow.value = saved.values.toList()
            return AppResult.Success(Unit)
        }
    }

    @Test
    fun validateTutorialUrl_allowsHttpAndHttpsAndRejectsUnsafeSchemes() {
        val validator = ValidateTutorialUrlUseCase()

        assertTrue(validator.execute("https://www.youtube.com/watch?v=abc") is AppResult.Success)
        assertTrue(validator.execute("http://example.com/guide") is AppResult.Success)
        assertTrue(validator.execute("javascript:alert(1)") is AppResult.Failure)
        assertTrue(validator.execute("file:///etc/passwd") is AppResult.Failure)
        assertTrue(validator.execute("intent://scan/#Intent;end") is AppResult.Failure)
        assertTrue(validator.execute("   ") is AppResult.Failure)
    }

    @Test
    fun saveTutorialLink_infersSourceAndDeduplicatesTags() = runTest {
        val repo = FakeTutorialLinkRepository()
        val saveUseCase = SaveTutorialLinkUseCase(ValidateTutorialUrlUseCase(), repo)

        val result = saveUseCase.execute(
            linkId = null,
            categoryId = "cat-dev",
            title = "  Compose State Guide  ",
            url = "https://youtu.be/xyz123",
            sourceType = null,
            description = "Ringkasan",
            notes = "Tonton menit 04:20",
            rawTags = listOf("Compose", "compose", " Android ", "")
        )

        assertTrue(result is AppResult.Success)
        val link = (result as AppResult.Success).value
        assertEquals("Compose State Guide", link.title)
        assertEquals(TutorialSourceType.YOUTUBE, link.sourceType)
        assertEquals(listOf("Compose", "Android"), link.tags)
    }

    @Test
    fun searchTutorialLinks_filtersByQueryCategoryAndSourceOffline() {
        val search = SearchTutorialLinksUseCase()
        val links = listOf(
            TutorialLink(
                "1", "dev", "Kotlin Coroutines", "https://youtube.com/watch?v=1",
                TutorialSourceType.YOUTUBE, "Async guide", null, listOf("kotlin", "async"), 1L, 1L
            ),
            TutorialLink(
                "2", "design", "Figma Auto Layout", "https://tiktok.com/@u/video/2",
                TutorialSourceType.TIKTOK, "UI tips", null, listOf("figma"), 1L, 2L
            )
        )

        assertEquals(listOf("1"), search.execute(links, "async", null, null).map { it.id })
        assertEquals(listOf("2"), search.execute(links, "", "design", TutorialSourceType.TIKTOK).map { it.id })
        assertEquals(emptyList<String>(), search.execute(links, "figma", "dev", null).map { it.id })
    }
}
