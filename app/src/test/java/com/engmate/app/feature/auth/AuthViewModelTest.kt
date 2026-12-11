package com.engmate.app.feature.auth

import com.engmate.app.feature.auth.domain.*
import com.engmate.app.feature.auth.presentation.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private class Fake : AuthService, UserSession {
        override val isDemo = false
        override val user = MutableStateFlow<SessionUser?>(null)
        var calls = 0
        var failure: Exception? = null
        override suspend fun signIn(email: String, password: String) { calls++; failure?.let { throw it }; user.value = SessionUser("one", email) }
        override suspend fun register(name: String, email: String, password: String) { calls++ }
        override suspend fun resetPassword(email: String) { calls++ }
        override suspend fun signInWithGoogle(idToken: String) { calls++; failure?.let { throw it }; user.value = SessionUser("g-$idToken", "an@gmail.com") }
        override fun signOut() { user.value = null }
    }
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun invalidInputsNeverReachService() = runTest(dispatcher) {
        val fake = Fake(); val vm = AuthViewModel(fake, fake)
        vm.page(AuthPage.REGISTER)
        vm.update { it.copy(name = "Nguyễn An", email = "an@example.com", password = "matkhau123", confirm = "different") }
        vm.submit(); advanceUntilIdle()
        assertEquals(0, fake.calls); assertTrue(vm.state.value.error)
        assertEquals(AuthValidator.CONFIRM_MISMATCH, vm.state.value.fieldErrors[AuthInput.CONFIRM])
    }
    @Test fun registrationRejectsWeakPasswordsAtTheField() = runTest(dispatcher) {
        val fake = Fake(); val vm = AuthViewModel(fake, fake)
        vm.page(AuthPage.REGISTER)
        listOf("123456", "abcdefgh", "12345678", "a1").forEach { weak ->
            vm.update { it.copy(name = "Nguyễn An", email = "an@example.com", password = weak, confirm = weak) }
            vm.submit(); advanceUntilIdle()
            assertEquals(weak, AuthValidator.PASSWORD_INVALID, vm.state.value.fieldErrors[AuthInput.PASSWORD])
        }
        assertEquals(0, fake.calls)
    }
    @Test fun registrationPromptsVerificationAndClearsPasswords() = runTest(dispatcher) {
        val fake = Fake(); val vm = AuthViewModel(fake, fake)
        vm.page(AuthPage.REGISTER)
        vm.update { it.copy(name = "Nguyễn An", email = "an@example.com", password = "matkhau123", confirm = "matkhau123") }
        vm.submit(); advanceUntilIdle()
        assertEquals(1, fake.calls); assertEquals(AuthPage.SIGN_IN, vm.state.value.page)
        assertTrue(vm.state.value.message!!.contains("xác minh")); assertEquals("", vm.state.value.password)
    }
    @Test fun signInShowsFieldErrorsForBlankOrMalformedInput() = runTest(dispatcher) {
        val fake = Fake(); val vm = AuthViewModel(fake, fake)
        vm.update { it.copy(email = "an@", password = "") }
        vm.submit(); advanceUntilIdle()
        assertEquals(0, fake.calls)
        assertEquals(AuthValidator.EMAIL_INVALID, vm.state.value.fieldErrors[AuthInput.EMAIL])
        assertEquals(AuthValidator.PASSWORD_REQUIRED, vm.state.value.fieldErrors[AuthInput.PASSWORD])
        vm.update { it.copy(email = "an@example.com") }
        assertTrue("editing clears the errors", vm.state.value.fieldErrors.isEmpty())
    }
    @Test fun serviceFailuresShowTheirWording() = runTest(dispatcher) {
        val fake = Fake(); val vm = AuthViewModel(fake, fake)
        fake.failure = AuthFailure(AuthFailure.WRONG_CREDENTIALS)
        vm.update { it.copy(email = "an@example.com", password = "sai-mat-khau1") }
        vm.submit(); advanceUntilIdle()
        assertEquals(AuthFailure.WRONG_CREDENTIALS, vm.state.value.message); assertFalse(vm.state.value.busy)
        fake.failure = RuntimeException("java.net.UnknownHostException: firebase")
        vm.submit(); advanceUntilIdle()
        assertEquals("raw SDK text never reaches the learner", AuthFailure.UNKNOWN, vm.state.value.message)
    }
    @Test fun googleSignInOpensTheSession() = runTest(dispatcher) {
        val fake = Fake(); val vm = AuthViewModel(fake, fake)
        vm.signInWithGoogle("token"); advanceUntilIdle()
        assertEquals("g-token", fake.user.value?.uid); assertNull(vm.state.value.message)
        vm.showFailure(AuthFailure.GOOGLE_CANCELLED)
        assertEquals(AuthFailure.GOOGLE_CANCELLED, vm.state.value.message); assertTrue(vm.state.value.error)
    }
    @Test fun signOutClearsSession() = runTest(dispatcher) {
        val fake = Fake(); val vm = AuthViewModel(fake, fake)
        vm.update { it.copy(email = "an@example.com", password = "matkhau123") }
        vm.submit(); advanceUntilIdle(); assertNotNull(fake.user.value)
        vm.signOut(); assertNull(fake.user.value)
    }
}
