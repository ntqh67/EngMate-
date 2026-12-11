package com.engmate.app.feature.auth.domain

import com.engmate.app.feature.profile.domain.ProfileField
import com.engmate.app.feature.profile.domain.ProfileInput
import com.engmate.app.feature.profile.domain.ProfileValidator

enum class AuthInput { NAME, EMAIL, PASSWORD, CONFIRM }

/** Input rules and messages of SRS §5.6 for sign-in, registration and password reset. */
object AuthValidator {
    const val EMAIL_INVALID = "Email không hợp lệ"
    const val PASSWORD_INVALID = "Mật khẩu tối thiểu 8 ký tự, gồm chữ và số"
    const val PASSWORD_REQUIRED = "Vui lòng nhập mật khẩu"
    const val CONFIRM_MISMATCH = "Mật khẩu xác nhận không khớp"
    const val NAME_INVALID = "Họ tên không hợp lệ"

    private val email = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validEmail(value: String): Boolean = email.matches(value.trim())

    /** 8–32 characters with at least one letter and one digit. */
    fun validPassword(value: String): Boolean =
        value.length in 8..32 && value.any { it.isLetter() } && value.any { it.isDigit() }

    fun signIn(email: String, password: String): Map<AuthInput, String> = buildMap {
        if (!validEmail(email)) put(AuthInput.EMAIL, EMAIL_INVALID)
        // Accounts made before the 8-character rule still sign in, so only an empty password is refused here.
        if (password.isEmpty()) put(AuthInput.PASSWORD, PASSWORD_REQUIRED)
    }

    fun register(name: String, email: String, password: String, confirm: String): Map<AuthInput, String> = buildMap {
        if (ProfileValidator.errors(ProfileInput(name)).containsKey(ProfileField.NAME)) put(AuthInput.NAME, NAME_INVALID)
        if (!validEmail(email)) put(AuthInput.EMAIL, EMAIL_INVALID)
        if (!validPassword(password)) put(AuthInput.PASSWORD, PASSWORD_INVALID)
        if (confirm != password) put(AuthInput.CONFIRM, CONFIRM_MISMATCH)
    }

    fun reset(email: String): Map<AuthInput, String> =
        if (validEmail(email)) emptyMap() else mapOf(AuthInput.EMAIL to EMAIL_INVALID)
}

/** A sign-in failure already worded for the learner (UC02 exceptions 4a, 4b). */
class AuthFailure(message: String, cause: Throwable? = null) : Exception(message, cause) {
    companion object {
        const val WRONG_CREDENTIALS = "Email hoặc mật khẩu không đúng"
        const val NO_INTERNET = "Không có kết nối Internet"
        const val EMAIL_IN_USE = "Email đã được đăng ký"
        const val TOO_MANY = "Bạn thử quá nhiều lần. Vui lòng đợi một lúc rồi thử lại."
        const val GOOGLE_NOT_CONFIGURED = "Đăng nhập Google chưa được bật cho ứng dụng."
        const val GOOGLE_CANCELLED = "Đã huỷ đăng nhập Google."
        const val UNKNOWN = "Không thể kết nối. Vui lòng thử lại."
    }
}
