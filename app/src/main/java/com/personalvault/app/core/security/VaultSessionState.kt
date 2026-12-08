package com.personalvault.app.core.security

/**
 * Lifecycle state of the local vault session in memory.
 */
enum class VaultSessionState {
    NOT_INITIALIZED,
    LOCKED,
    UNLOCKED
}
