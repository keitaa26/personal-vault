package com.personalvault.app.core.security

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSessionManagerTest {

    @Test
    fun initialState_defaultsToNotInitialized() {
        val sessionManager = InMemoryVaultSessionManager()
        assertEquals(VaultSessionState.NOT_INITIALIZED, sessionManager.sessionState.value)
        assertTrue(sessionManager.requireDatabaseKey() is AppResult.Failure)
    }

    @Test
    fun markInitializedLocked_transitionsToLocked() {
        val sessionManager = InMemoryVaultSessionManager()
        sessionManager.markInitializedLocked()
        assertEquals(VaultSessionState.LOCKED, sessionManager.sessionState.value)
    }

    @Test
    fun openSession_providesSubkeysAndZeroesInputDek() {
        val sessionManager = InMemoryVaultSessionManager()
        val dek = ByteArray(32) { (it + 5).toByte() }

        sessionManager.openSession(dek)

        assertEquals(VaultSessionState.UNLOCKED, sessionManager.sessionState.value)
        assertTrue(dek.all { it == 0.toByte() })
        assertTrue(sessionManager.requireDatabaseKey() is AppResult.Success)
        assertTrue(sessionManager.requireFieldKey() is AppResult.Success)
        assertTrue(sessionManager.requireDocumentKey() is AppResult.Success)
    }

    @Test
    fun lock_clearsKeysNotifiesListenersAndLocksSession() {
        val sessionManager = InMemoryVaultSessionManager()
        var listenerCalled = false
        sessionManager.addOnLockListener { listenerCalled = true }

        sessionManager.openSession(ByteArray(32) { 9 })
        sessionManager.lock()

        assertTrue(listenerCalled)
        assertEquals(VaultSessionState.LOCKED, sessionManager.sessionState.value)
        val keyResult = sessionManager.requireDatabaseKey()
        assertTrue(keyResult is AppResult.Failure)
        assertEquals(VaultError.VaultLocked, (keyResult as AppResult.Failure).error)
    }

    @Test
    fun backgroundTimeout_locksOnlyAfterThresholdElapsed() {
        var nowMs = 10_000L
        val sessionManager = InMemoryVaultSessionManager(clockMs = { nowMs })
        sessionManager.openSession(ByteArray(32) { 3 })

        sessionManager.onAppBackgrounded()
        nowMs += 10_000L
        sessionManager.onAppForegrounded(backgroundTimeoutSeconds = 30L)
        assertEquals(VaultSessionState.UNLOCKED, sessionManager.sessionState.value)

        sessionManager.onAppBackgrounded()
        nowMs += 31_000L
        sessionManager.onAppForegrounded(backgroundTimeoutSeconds = 30L)
        assertEquals(VaultSessionState.LOCKED, sessionManager.sessionState.value)
    }

    @Test
    fun inactivityAndScreenOff_lockSession() {
        var nowMs = 1_000L
        val sessionManager = InMemoryVaultSessionManager(clockMs = { nowMs })
        sessionManager.openSession(ByteArray(32) { 4 })

        nowMs += 120_000L
        sessionManager.checkInactivityTimeout(inactivityTimeoutSeconds = 120L)
        assertEquals(VaultSessionState.LOCKED, sessionManager.sessionState.value)

        sessionManager.openSession(ByteArray(32) { 5 })
        sessionManager.onScreenOff()
        assertEquals(VaultSessionState.LOCKED, sessionManager.sessionState.value)
    }

    @Test
    fun markInitializedLocked_clearsKeysAndNotifiesLockListeners() {
        val sessionManager = InMemoryVaultSessionManager()
        var listenerCalled = false
        sessionManager.addOnLockListener { listenerCalled = true }

        sessionManager.openSession(ByteArray(32) { 7 })
        sessionManager.markInitializedLocked()

        assertTrue(listenerCalled)
        assertEquals(VaultSessionState.LOCKED, sessionManager.sessionState.value)
        val keyResult = sessionManager.requireDatabaseKey()
        assertTrue(keyResult is AppResult.Failure)
        assertEquals(VaultError.VaultLocked, (keyResult as AppResult.Failure).error)
    }
}
