package com.personalvault.app.domain.usecase.password

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.DispatcherProvider
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.security.AesGcmCryptoService
import com.personalvault.app.core.security.HkdfSubkeyDeriver
import com.personalvault.app.core.security.InMemoryVaultSessionManager
import com.personalvault.app.core.security.KeyDerivation
import com.personalvault.app.core.security.KeyWrapping
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.core.security.VaultKeyEnvelope
import com.personalvault.app.core.security.VaultKeyStoreRepository
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.model.PasswordEntrySecret
import com.personalvault.app.domain.model.PasswordEntrySummary
import com.personalvault.app.domain.repository.PasswordRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class PasswordVaultUseCasesTest {

    private class TestDispatcherProvider : DispatcherProvider {
        private val d = UnconfinedTestDispatcher()
        override val io: CoroutineDispatcher = d
        override val default: CoroutineDispatcher = d
        override val main: CoroutineDispatcher = d
    }

    private class FakePasswordRepository : PasswordRepository {
        val savedEntries = linkedMapOf<String, PasswordEntrySummary>()
        private val summariesFlow = MutableStateFlow<List<PasswordEntrySummary>>(emptyList())

        override fun observeSummaries(): Flow<List<PasswordEntrySummary>> = summariesFlow

        override suspend fun getDecryptedEntry(entryId: String): AppResult<PasswordEntrySecret> =
            AppResult.Failure(VaultError.InvalidInput(reason = "Not used in unit test"))

        override suspend fun saveEntry(
            entryId: String?,
            categoryId: String?,
            serviceName: String,
            username: String?,
            password: CharArray,
            loginUrl: String?,
            notes: String?
        ): AppResult<PasswordEntrySummary> {
            val id = entryId ?: UUID.randomUUID().toString()
            val summary = PasswordEntrySummary(
                id = id,
                categoryId = categoryId,
                serviceName = serviceName,
                username = username,
                loginUrl = loginUrl,
                hasNotes = notes != null,
                createdAt = 1_000L,
                updatedAt = 1_000L
            )
            savedEntries[id] = summary
            summariesFlow.value = savedEntries.values.toList()
            return AppResult.Success(summary)
        }

        override suspend fun deleteEntry(entryId: String): AppResult<Unit> {
            savedEntries.remove(entryId)
            summariesFlow.value = savedEntries.values.toList()
            return AppResult.Success(Unit)
        }
    }

    @Test
    fun savePasswordUseCase_validatesServicePasswordAndUrl() = runTest {
        val repo = FakePasswordRepository()
        val useCase = SavePasswordUseCase(repo)

        val missingService = useCase.execute(
            entryId = null,
            categoryId = null,
            serviceName = "   ",
            username = "user",
            password = "secret".toCharArray(),
            loginUrl = null,
            notes = null
        )
        assertTrue(missingService is AppResult.Failure)

        val badScheme = useCase.execute(
            entryId = null,
            categoryId = null,
            serviceName = "GitHub",
            username = "octocat",
            password = "secret".toCharArray(),
            loginUrl = "javascript:alert(1)",
            notes = null
        )
        assertTrue(badScheme is AppResult.Failure)

        val validSave = useCase.execute(
            entryId = null,
            categoryId = "cat-1",
            serviceName = "GitHub",
            username = "octocat",
            password = "secret-password".toCharArray(),
            loginUrl = "https://github.com/login",
            notes = "2FA enabled"
        )
        assertTrue(validSave is AppResult.Success)
        assertEquals(1, repo.savedEntries.size)
    }

    @Test
    fun searchPasswordEntriesUseCase_filtersByQueryAndCategory() {
        val search = SearchPasswordEntriesUseCase()
        val entries = listOf(
            PasswordEntrySummary("1", "social", "Instagram", "user@ig", "https://instagram.com", false, 1, 1),
            PasswordEntrySummary("2", "dev", "GitHub", "dev@gh", "https://github.com", true, 1, 2),
            PasswordEntrySummary("3", "dev", "Cloudflare", "ops@cf", null, false, 1, 3)
        )

        val byQuery = search.execute(entries, "github", null)
        assertEquals(listOf("2"), byQuery.map { it.id })

        val byCategory = search.execute(entries, "", "dev")
        assertEquals(listOf("2", "3"), byCategory.map { it.id })

        val byBoth = search.execute(entries, "ops@", "dev")
        assertEquals(listOf("3"), byBoth.map { it.id })
    }

    @Test
    fun verifyReauthUseCase_acceptsValidPasswordAndRejectsWrongPasswordOrLockedVault() = runTest {
        val dispatchers = TestDispatcherProvider()
        val random = SecureRandomProvider()
        val keyWrapping = KeyWrapping(random, KeyDerivation(), AesGcmCryptoService(random), defaultIterations = 10_000)
        val dek = random.nextBytes(32)
        val envelope = VaultKeyEnvelope(
            vaultId = "v1",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
            passwordWrappedDek = keyWrapping.wrapDek(dek, "master-pass-123".toCharArray(), KeyWrapping.AAD_PASSWORD_WRAP),
            recoveryWrappedDek = keyWrapping.wrapDek(dek, "RECOVERY12345678".toCharArray(), KeyWrapping.AAD_RECOVERY_WRAP)
        )
        val keyStore = object : VaultKeyStoreRepository {
            override fun isInitialized(): Boolean = true
            override fun loadEnvelope(): AppResult<VaultKeyEnvelope> = AppResult.Success(envelope)
            override fun saveEnvelopeAtomically(envelope: VaultKeyEnvelope): AppResult<Unit> = AppResult.Success(Unit)
            override fun deleteEnvelope(): AppResult<Unit> = AppResult.Success(Unit)
        }
        val sessionManager = InMemoryVaultSessionManager(subkeyDeriver = HkdfSubkeyDeriver())
        val reauth = VerifyReauthUseCase(dispatchers, keyWrapping, keyStore, sessionManager)

        val whileLocked = reauth.execute("master-pass-123".toCharArray())
        assertTrue(whileLocked is AppResult.Failure)
        assertEquals(VaultError.VaultLocked, (whileLocked as AppResult.Failure).error)

        sessionManager.openSession(dek.copyOf())
        val wrongPw = reauth.execute("wrong-password".toCharArray())
        assertTrue(wrongPw is AppResult.Failure)
        assertEquals(VaultError.AuthenticationFailed, (wrongPw as AppResult.Failure).error)

        val rightPw = reauth.execute("master-pass-123".toCharArray())
        assertTrue(rightPw is AppResult.Success)
        assertEquals(VaultSessionState.UNLOCKED, sessionManager.sessionState.value)
    }
}
