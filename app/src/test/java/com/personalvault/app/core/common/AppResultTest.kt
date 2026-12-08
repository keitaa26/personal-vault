package com.personalvault.app.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppResultTest {

    @Test
    fun success_holdsExpectedValue() {
        val result: AppResult<String> = AppResult.Success("ok")
        assertTrue(result is AppResult.Success)
        assertEquals("ok", (result as AppResult.Success).value)
    }

    @Test
    fun failure_holdsTypedVaultError() {
        val error = VaultError.InvalidInput(field = "title", reason = "Required")
        val result: AppResult<Unit> = AppResult.Failure(error)
        assertTrue(result is AppResult.Failure)
        assertEquals(error, (result as AppResult.Failure).error)
    }
}
