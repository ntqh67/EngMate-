package com.engmate.app.feature.auth

import com.engmate.app.feature.auth.domain.AuthInput
import com.engmate.app.feature.auth.domain.AuthValidator
import org.junit.Assert.*
import org.junit.Test

/** SRS §5.6 input rules for the account screens. */
class AuthValidatorTest {
    @Test fun passwordIsEightToThirtyTwoWithLettersAndDigits() {
        listOf("matkhau1", "A1bcdefg", "a".repeat(31) + "1").forEach { assertTrue(it, AuthValidator.validPassword(it)) }
        listOf("", "abc1234", "abcdefgh", "12345678", "a".repeat(32) + "1").forEach { assertFalse(it, AuthValidator.validPassword(it)) }
    }
    @Test fun emailMustHaveAUserADomainAndASuffix() {
        listOf("an@example.com", "  an.nguyen+1@mail.edu.vn ").forEach { assertTrue(it, AuthValidator.validEmail(it)) }
        listOf("", "an", "an@", "@example.com", "an@example", "an example@mail.com").forEach { assertFalse(it, AuthValidator.validEmail(it)) }
    }
    @Test fun registerReportsEveryBrokenFieldWithTheSrsWording() {
        val errors = AuthValidator.register("A1", "an@", "123", "456")
        assertEquals(AuthValidator.NAME_INVALID, errors[AuthInput.NAME])
        assertEquals(AuthValidator.EMAIL_INVALID, errors[AuthInput.EMAIL])
        assertEquals(AuthValidator.PASSWORD_INVALID, errors[AuthInput.PASSWORD])
        assertEquals(AuthValidator.CONFIRM_MISMATCH, errors[AuthInput.CONFIRM])
        assertTrue(AuthValidator.register("Nguyễn An", "an@example.com", "matkhau123", "matkhau123").isEmpty())
    }
    @Test fun signInKeepsOlderShortPasswordsWorking() {
        assertTrue(AuthValidator.signIn("an@example.com", "123456").isEmpty())
        assertEquals(AuthValidator.PASSWORD_REQUIRED, AuthValidator.signIn("an@example.com", "")[AuthInput.PASSWORD])
    }
    @Test fun resetOnlyNeedsAValidEmail() {
        assertTrue(AuthValidator.reset("an@example.com").isEmpty())
        assertEquals(AuthValidator.EMAIL_INVALID, AuthValidator.reset("an")[AuthInput.EMAIL])
    }
}
