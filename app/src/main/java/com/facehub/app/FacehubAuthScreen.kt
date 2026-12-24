package com.facehub.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.OtpType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
    var code by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun runAuth(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
            } catch (e: Exception) {
                isError = true
                message = e.message ?: "Something went wrong. Please try again."
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Facehub", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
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
        }
        if (mode == AuthMode.VERIFY_SIGN_UP || mode == AuthMode.VERIFY_RECOVERY) {
            OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("6-digit email code") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(10.dp))
        }
        if (mode == AuthMode.VERIFY_RECOVERY) {
            OutlinedTextField(newPassword, { newPassword = it }, label = { Text("New password") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
            Spacer(Modifier.height(10.dp))
        }

        message?.let {
            Text(it, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
        }

        Button(
            enabled = !busy && when (mode) {
                AuthMode.SIGN_IN -> email.contains("@") && password.length >= 6
                AuthMode.SIGN_UP -> name.isNotBlank() && email.contains("@") && password.length >= 6
                AuthMode.VERIFY_SIGN_UP -> code.length == 6
                AuthMode.FORGOT -> email.contains("@")
                AuthMode.VERIFY_RECOVERY -> code.length == 6 && newPassword.length >= 6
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
                            message = "We sent a 6-digit verification code to $email. Enter it below."
                        }
                    }
                    AuthMode.VERIFY_SIGN_UP -> runAuth {
                        FacehubBackend.client.auth.verifyEmailOtp(
                            type = OtpType.Email.SIGNUP,
                            email = email.trim(),
                            token = code
                        )
                        withContext(Dispatchers.Main) { onAuthenticated() }
                    }
                    AuthMode.FORGOT -> runAuth {
                        FacehubBackend.client.gotrue.sendRecoveryEmail(email = email.trim())
                        withContext(Dispatchers.Main) {
                            mode = AuthMode.VERIFY_RECOVERY
                            message = "Recovery code sent to $email. Enter the 6-digit code and choose a new password."
                        }
                    }
                    AuthMode.VERIFY_RECOVERY -> runAuth {
                        FacehubBackend.client.auth.verifyEmailOtp(
                            type = OtpType.Email.RECOVERY,
                            email = email.trim(),
                            token = code
                        )
                        FacehubBackend.client.gotrue.modifyUser {
                            password = newPassword
                        }
                        withContext(Dispatchers.Main) {
                            mode = AuthMode.SIGN_IN
                            password = ""
                            code = ""
                            newPassword = ""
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

        Spacer(Modifier.height(8.dp))
        when (mode) {
            AuthMode.SIGN_IN -> {
                TextButton(onClick = { mode = AuthMode.FORGOT; message = null }, modifier = Modifier.fillMaxWidth()) { Text("Forgot password?") }
                TextButton(onClick = { mode = AuthMode.SIGN_UP; message = null }, modifier = Modifier.fillMaxWidth()) { Text("Create a new account") }
            }
            AuthMode.SIGN_UP, AuthMode.VERIFY_SIGN_UP, AuthMode.FORGOT, AuthMode.VERIFY_RECOVERY -> {
                TextButton(onClick = { mode = AuthMode.SIGN_IN; message = null; code = "" }, modifier = Modifier.fillMaxWidth()) { Text("Back to sign in") }
            }
        }
    }
}
