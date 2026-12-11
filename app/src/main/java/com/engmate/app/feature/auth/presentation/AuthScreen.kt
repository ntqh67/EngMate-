package com.engmate.app.feature.auth.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.engmate.app.R
import com.engmate.app.core.ui.components.*
import com.engmate.app.core.ui.theme.Spacing
import com.engmate.app.feature.auth.domain.AuthFailure
import com.engmate.app.feature.auth.domain.AuthInput
import kotlinx.coroutines.launch

/** Đăng nhập and Quên mật khẩu; Đăng ký is [RegisterScreen]. Behavior lives in [AuthViewModel]. */
@Composable fun AuthScreen(vm: AuthViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.page == AuthPage.REGISTER) { RegisterScreen(state, vm); return }
    var passwordVisible by remember { mutableStateOf(false) }
    val reset = state.page == AuthPage.RESET
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun google() {
        vm.setBusy(true)
        scope.launch {
            // Any failure (also one Credential Manager does not document) ends in a message, never a crash or a stuck form.
            val token = try { requestGoogleIdToken(context) }
                catch (c: kotlinx.coroutines.CancellationException) { vm.setBusy(false); throw c }
                catch (e: AuthFailure) { vm.showFailure(e.message ?: AuthFailure.UNKNOWN); return@launch }
                catch (e: Exception) { vm.showFailure(AuthFailure.UNKNOWN); return@launch }
            vm.setBusy(false)
            vm.signInWithGoogle(token)
        }
    }
    AuthFrame(
        title = if (reset) "Quên mật khẩu?" else "Đăng nhập",
        subtitle = if (reset) "Nhập email đã đăng ký để nhận liên kết đặt lại mật khẩu." else "Chào mừng bạn quay trở lại!",
        onBack = if (reset) ({ vm.page(AuthPage.SIGN_IN) }) else null,
    ) {
        if (!vm.session.isDemo || reset) {
            AuthField(state.email, { value -> vm.update { it.copy(email = value) } }, "Email", R.drawable.ic_mail, state.busy,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Email), error = state.fieldErrors[AuthInput.EMAIL])
        }
        if (!reset && !vm.session.isDemo) {
            AuthField(state.password, { value -> vm.update { it.copy(password = value) } }, "Mật khẩu", R.drawable.ic_lock, state.busy,
                passwordVisible, { passwordVisible = !passwordVisible }, KeyboardOptions(keyboardType = KeyboardType.Password),
                error = state.fieldErrors[AuthInput.PASSWORD])
            TextButton(onClick = { vm.page(AuthPage.RESET) }, modifier = Modifier.align(Alignment.End), enabled = !state.busy) { Text("Quên mật khẩu?") }
        }
        AuthMessage(state)
        PrimaryButton(
            when { state.busy -> "Đang xử lý…"; reset -> "Gửi liên kết đặt lại mật khẩu"; vm.session.isDemo -> "Vào bản demo"; else -> "Đăng nhập" },
            vm::submit, Modifier.fillMaxWidth(), loading = state.busy,
        )
        if (reset) FeedbackBanner("Vì lý do bảo mật, liên kết chỉ được gửi nếu email đã đăng ký.", kind = FeedbackKind.SUCCESS)
        else if (!vm.session.isDemo) {
            OrDivider()
            GoogleButton(enabled = !state.busy, onClick = ::google)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text("Chưa có tài khoản?", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { vm.page(AuthPage.REGISTER) }, enabled = !state.busy) { Text("Đăng ký ngay") }
            }
        }
        else Text("Bản demo chỉ hỗ trợ tài khoản minh hoạ trên thiết bị.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun OrDivider() = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
    HorizontalDivider(Modifier.weight(1f))
    Text("hoặc", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    HorizontalDivider(Modifier.weight(1f))
}

/** Outlined like the secondary button, but the "G" keeps Google's colors, so it is an Image rather than a tinted Icon. */
@Composable
private fun GoogleButton(enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(52.dp), shape = MaterialTheme.shapes.medium) {
        Image(painterResource(R.drawable.ic_google), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Spacing.s))
        Text("Đăng nhập với Google", style = MaterialTheme.typography.labelLarge)
    }
}
