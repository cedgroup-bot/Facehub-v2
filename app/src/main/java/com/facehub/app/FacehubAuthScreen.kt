package com.facehub.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.OtpType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private enum class AuthMode { SIGN_IN, SIGN_UP, VERIFY_SIGN_UP, FORGOT, VERIFY_RECOVERY }

@Composable
fun FacehubAuthScreen(onAuthenticated: () -> Unit) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(AuthMode.SIGN_IN) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var resendCooldown by remember { mutableIntStateOf(0) }
    var code by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmNewPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            delay(1_000)
            resendCooldown -= 1
        }
    }

    fun runAuth(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        isError = false
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
            } catch (e: Exception) {
                isError = true
                message = FacehubErrors.message(e, "Something went wrong. Please try again.")
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFDDE7FF), Color(0xFFF1F4FF), Color(0xFFE7EDFF))))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(Modifier.height(20.dp))
        Surface(color = Color(0xFF3157D5), shape = RoundedCornerShape(22.dp), shadowElevation = 18.dp, tonalElevation = 8.dp) {
            Text("F", modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(18.dp))
        Text("FACEHUB", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold)
        Text("Your people. Your space.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color(0xFF172B68))
        Text("A better place to connect, share and belong.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        Text(
            when (mode) {
                AuthMode.SIGN_IN -> "Welcome back"
                AuthMode.SIGN_UP -> "Create your account"
                AuthMode.VERIFY_SIGN_UP -> "Verify your email"
                AuthMode.FORGOT -> "Reset your password"
                AuthMode.VERIFY_RECOVERY -> "Enter your recovery code"
            },
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(20.dp))

        if (mode == AuthMode.SIGN_UP) {
            OutlinedTextField(name, { name = it }, label = { Text("Display name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(10.dp))
        }
        if (mode != AuthMode.VERIFY_SIGN_UP && mode != AuthMode.VERIFY_RECOVERY) {
            OutlinedTextField(email, { email = it }, label = { Text("Email address") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(10.dp))
        }
        if (mode == AuthMode.SIGN_IN || mode == AuthMode.SIGN_UP) {
            OutlinedTextField(password, { password = it }, label = { Text("Password (at least 6 characters)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
            Spacer(Modifier.height(10.dp))
            if (mode == AuthMode.SIGN_UP) {
                OutlinedTextField(confirmPassword, { confirmPassword = it }, label = { Text("Confirm password") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
                Spacer(Modifier.height(10.dp))
            }
        }
        if (mode == AuthMode.VERIFY_SIGN_UP || mode == AuthMode.VERIFY_RECOVERY) {
            Text(
                "We sent a 6-digit code to $email",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.filter(Char::isDigit).take(6); message = null },
                label = { Text("Verification code") },
                supportingText = { Text("${code.length}/6 digits") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(10.dp))
        }
        if (mode == AuthMode.VERIFY_RECOVERY) {
            OutlinedTextField(newPassword, { newPassword = it }, label = { Text("New password (at least 6 characters)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(confirmNewPassword, { confirmNewPassword = it }, label = { Text("Confirm new password") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
            Spacer(Modifier.height(10.dp))
        }

        message?.let {
            Text(it, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
        }

        Button(
            enabled = !busy && when (mode) {
                AuthMode.SIGN_IN -> email.contains("@") && password.length >= 6
                AuthMode.SIGN_UP -> name.isNotBlank() && email.trim().contains("@") && email.trim().substringAfter("@").contains(".") && password.length >= 6 && password == confirmPassword
                AuthMode.VERIFY_SIGN_UP -> code.length == 6
                AuthMode.FORGOT -> email.contains("@")
                AuthMode.VERIFY_RECOVERY -> code.length == 6 && newPassword.length >= 6 && newPassword == confirmNewPassword
            },
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                isError = false
                when (mode) {
                    AuthMode.SIGN_IN -> runAuth {
                        FacehubBackend.client.auth.signInWith(Email) {
                            this.email = email.trim()
                            this.password = password
                        }
                        SocialRepository.ensureMyProfile()
                        withContext(Dispatchers.Main) { onAuthenticated() }
                    }
                    AuthMode.SIGN_UP -> runAuth {
                        FacehubBackend.client.auth.signUpWith(Email) {
                            this.email = email.trim()
                            this.password = password
                            data = buildJsonObject { put("display_name", name.trim()) }
                        }
                        withContext(Dispatchers.Main) {
                            mode = AuthMode.VERIFY_SIGN_UP
                            code = ""
                            resendCooldown = 30
                            message = "We sent a 6-digit verification code to $email. Enter it below."
                        }
                    }
                    AuthMode.VERIFY_SIGN_UP -> runAuth {
                        FacehubBackend.client.auth.verifyEmailOtp(
                            type = OtpType.Email.SIGNUP,
                            email = email.trim(),
                            token = code
                        )
                        SocialRepository.ensureMyProfile(name.trim())
                        withContext(Dispatchers.Main) { onAuthenticated() }
                    }
                    AuthMode.FORGOT -> runAuth {
                        FacehubBackend.client.auth.resetPasswordForEmail(email = email.trim())
                        withContext(Dispatchers.Main) {
                            mode = AuthMode.VERIFY_RECOVERY
                            code = ""
                            resendCooldown = 30
                            message = "Recovery code sent to $email. Enter the 6-digit code and choose a new password."
                        }
                    }
                    AuthMode.VERIFY_RECOVERY -> runAuth {
                        require(newPassword == confirmNewPassword) { "New passwords do not match." }
                        FacehubBackend.client.auth.verifyEmailOtp(
                            type = OtpType.Email.RECOVERY,
                            email = email.trim(),
                            token = code
                        )
                        FacehubBackend.client.auth.updateUser {
                            password = newPassword
                        }
                        withContext(Dispatchers.Main) {
                            mode = AuthMode.SIGN_IN
                            password = ""
                            code = ""
                            newPassword = ""
                            confirmNewPassword = ""
                            message = "Password updated. Sign in with your new password."
                        }
                    }
                }
            }
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Text(when (mode) {
                AuthMode.SIGN_IN -> "Sign in"
                AuthMode.SIGN_UP -> "Create account"
                AuthMode.VERIFY_SIGN_UP -> "Verify code"
                AuthMode.FORGOT -> "Send recovery code"
                AuthMode.VERIFY_RECOVERY -> "Verify code and reset password"
            })
        }

        if (mode == AuthMode.VERIFY_SIGN_UP || mode == AuthMode.VERIFY_RECOVERY) {
            TextButton(
                enabled = !busy && resendCooldown == 0,
                onClick = {
                    runAuth {
                        if (mode == AuthMode.VERIFY_SIGN_UP) {
                            FacehubBackend.client.auth.resendEmail(OtpType.Email.SIGNUP, email.trim())
                        } else {
                            FacehubBackend.client.auth.resetPasswordForEmail(email = email.trim())
                        }
                        withContext(Dispatchers.Main) {
                            resendCooldown = 30
                            message = if (mode == AuthMode.VERIFY_SIGN_UP) "A new verification code was sent to $email." else "A new recovery code was sent to $email."
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (resendCooldown > 0) "Resend code in ${resendCooldown}s" else "Resend code")
            }
        }
        Spacer(Modifier.height(8.dp))
        when (mode) {
            AuthMode.SIGN_IN -> {
                TextButton(onClick = { mode = AuthMode.FORGOT; message = null }, modifier = Modifier.fillMaxWidth()) { Text("Forgot password?") }
                TextButton(onClick = { mode = AuthMode.SIGN_UP; message = null }, modifier = Modifier.fillMaxWidth()) { Text("Create a new account") }
            }
            AuthMode.SIGN_UP, AuthMode.VERIFY_SIGN_UP, AuthMode.FORGOT, AuthMode.VERIFY_RECOVERY -> {
                if (mode == AuthMode.VERIFY_SIGN_UP || mode == AuthMode.VERIFY_RECOVERY) {
                    TextButton(
                        onClick = {
                            mode = if (mode == AuthMode.VERIFY_SIGN_UP) AuthMode.SIGN_UP else AuthMode.FORGOT
                            code = ""
                            message = null
                            resendCooldown = 0
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Change email address") }
                }
                TextButton(
                    onClick = {
                        mode = AuthMode.SIGN_IN
                        message = null
                        code = ""
                        confirmPassword = ""
                        confirmNewPassword = ""
                        resendCooldown = 0
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Back to sign in") }
            }
        }
    }
}
