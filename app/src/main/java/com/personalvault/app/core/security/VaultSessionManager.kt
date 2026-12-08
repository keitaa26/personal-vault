package com.personalvault.app.core.security

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Holds domain-separated session subkeys in memory only while the vault is unlocked.
 */
class VaultSessionKeys(
    private val dbKey: ByteArray,
    private val fieldKey: ByteArray,
    private val documentKey: ByteArray
) {
    fun copyDatabaseKey(): ByteArray = dbKey.copyOf()
    fun copyFieldKey(): ByteArray = fieldKey.copyOf()
    fun copyDocumentKey(): ByteArray = documentKey.copyOf()

    fun zeroOut() {
        dbKey.fill(0)
        fieldKey.fill(0)
        documentKey.fill(0)
    }
}

/**
 * Tracks in-memory vault lock state, active subkeys, and auto-lock lifecycle policies.
 */
interface VaultSessionManager {
    val sessionState: StateFlow<VaultSessionState>

    fun addOnLockListener(listener: () -> Unit)
    fun markInitializedLocked()
    fun openSession(dek: ByteArray)
    fun requireDatabaseKey(): AppResult<ByteArray>
    fun requireFieldKey(): AppResult<ByteArray>
    fun requireDocumentKey(): AppResult<ByteArray>
    fun lock()

    fun onUserInteraction()
    fun onAppBackgrounded()
    fun onAppForegrounded(backgroundTimeoutSeconds: Long)
    fun onScreenOff()
    fun checkInactivityTimeout(inactivityTimeoutSeconds: Long)
}

class InMemoryVaultSessionManager(
    initialState: VaultSessionState = VaultSessionState.NOT_INITIALIZED,
    private val subkeyDeriver: HkdfSubkeyDeriver = HkdfSubkeyDeriver(),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : VaultSessionManager {

    private val _sessionState = MutableStateFlow(initialState)
    override val sessionState: StateFlow<VaultSessionState> = _sessionState.asStateFlow()

    private val lockListeners = CopyOnWriteArrayList<() -> Unit>()
    private var activeKeys: VaultSessionKeys? = null
    private var lastActivityMs: Long = clockMs()
    private var backgroundedAtMs: Long? = null

    override fun addOnLockListener(listener: () -> Unit) {
        lockListeners.add(listener)
    }

    override fun markInitializedLocked() {
        synchronized(this) {
            clearKeys()
            backgroundedAtMs = null
            _sessionState.value = VaultSessionState.LOCKED
        }
        notifyLockListeners()
    }

    @Synchronized
    override fun openSession(dek: ByteArray) {
        clearKeys()
        try {
            val dbKey = subkeyDeriver.deriveDatabaseKey(dek)
            val fieldKey = subkeyDeriver.deriveFieldKey(dek)
            val documentKey = subkeyDeriver.deriveDocumentKey(dek)
            activeKeys = VaultSessionKeys(
                dbKey = dbKey,
                fieldKey = fieldKey,
                documentKey = documentKey
            )
            lastActivityMs = clockMs()
            backgroundedAtMs = null
            _sessionState.value = VaultSessionState.UNLOCKED
        } finally {
            dek.fill(0)
        }
    }

    @Synchronized
    override fun requireDatabaseKey(): AppResult<ByteArray> =
        requireKey { it.copyDatabaseKey() }

    @Synchronized
    override fun requireFieldKey(): AppResult<ByteArray> =
        requireKey { it.copyFieldKey() }

    @Synchronized
    override fun requireDocumentKey(): AppResult<ByteArray> =
        requireKey { it.copyDocumentKey() }

    override fun lock() {
        val shouldNotify: Boolean
        synchronized(this) {
            clearKeys()
            backgroundedAtMs = null
            if (_sessionState.value == VaultSessionState.UNLOCKED) {
                _sessionState.value = VaultSessionState.LOCKED
                shouldNotify = true
            } else {
                shouldNotify = false
            }
        }
        if (shouldNotify) {
            notifyLockListeners()
        }
    }

    private fun notifyLockListeners() {
        for (listener in lockListeners) {
            listener()
        }
    }

    @Synchronized
    override fun onUserInteraction() {
        if (_sessionState.value == VaultSessionState.UNLOCKED) {
            lastActivityMs = clockMs()
        }
    }

    @Synchronized
    override fun onAppBackgrounded() {
        if (_sessionState.value == VaultSessionState.UNLOCKED && backgroundedAtMs == null) {
            backgroundedAtMs = clockMs()
        }
    }

    override fun onAppForegrounded(backgroundTimeoutSeconds: Long) {
        val shouldLock: Boolean
        synchronized(this) {
            val pausedAt = backgroundedAtMs
            backgroundedAtMs = null
            shouldLock = if (_sessionState.value == VaultSessionState.UNLOCKED && pausedAt != null) {
                val elapsedMs = clockMs() - pausedAt
                elapsedMs >= backgroundTimeoutSeconds * 1_000L
            } else {
                false
            }
            if (!shouldLock && _sessionState.value == VaultSessionState.UNLOCKED) {
                lastActivityMs = clockMs()
            }
        }
        if (shouldLock) {
            lock()
        }
    }

    override fun onScreenOff() {
        lock()
    }

    override fun checkInactivityTimeout(inactivityTimeoutSeconds: Long) {
        val shouldLock: Boolean
        synchronized(this) {
            shouldLock = if (_sessionState.value == VaultSessionState.UNLOCKED) {
                val elapsedMs = clockMs() - lastActivityMs
                elapsedMs >= inactivityTimeoutSeconds * 1_000L
            } else {
                false
            }
        }
        if (shouldLock) {
            lock()
        }
    }

    private fun requireKey(selector: (VaultSessionKeys) -> ByteArray): AppResult<ByteArray> {
        val keys = activeKeys
        return if (_sessionState.value == VaultSessionState.UNLOCKED && keys != null) {
            AppResult.Success(selector(keys))
        } else {
            AppResult.Failure(VaultError.VaultLocked)
        }
    }

    private fun clearKeys() {
        activeKeys?.zeroOut()
        activeKeys = null
    }
}
