package com.personalvault.app.domain.usecase.password

import com.personalvault.app.core.common.AppResult
import com.personalvault.app.core.common.VaultError
import com.personalvault.app.core.security.SecureRandomProvider
import com.personalvault.app.domain.model.PasswordGeneratorConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratePasswordUseCaseTest {

    private val useCase = GeneratePasswordUseCase(SecureRandomProvider())

    @Test
    fun execute_generatesRequestedLengthWithAllEnabledClasses() {
        val result = useCase.execute(
            PasswordGeneratorConfig(
                length = 20,
                includeUppercase = true,
                includeLowercase = true,
                includeDigits = true,
                includeSymbols = true
            )
        )
        assertTrue(result is AppResult.Success)
        val chars = (result as AppResult.Success).value
        assertEquals(20, chars.size)
        assertTrue(chars.any { it in 'A'..'Z' })
        assertTrue(chars.any { it in 'a'..'z' })
        assertTrue(chars.any { it in '0'..'9' })
        assertTrue(chars.any { !it.isLetterOrDigit() })
    }

    @Test
    fun execute_rejectsInvalidLengthAndEmptyClasses() {
        val tooShort = useCase.execute(PasswordGeneratorConfig(length = 4))
        assertTrue(tooShort is AppResult.Failure)
        assertTrue((tooShort as AppResult.Failure).error is VaultError.InvalidInput)

        val noClasses = useCase.execute(
            PasswordGeneratorConfig(
                length = 12,
                includeUppercase = false,
                includeLowercase = false,
                includeDigits = false,
                includeSymbols = false
            )
        )
        assertTrue(noClasses is AppResult.Failure)
        assertTrue((noClasses as AppResult.Failure).error is VaultError.InvalidInput)
    }

    @Test
    fun execute_producesDistinctPasswords() {
        val first = (useCase.execute() as AppResult.Success).value
        val second = (useCase.execute() as AppResult.Success).value
        assertFalse(first.contentEquals(second))
    }
}
