package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.KoraUiState
import com.example.ui.components.ConfigNoticeCard
import com.example.ui.components.KoraBrandLogo
import com.example.ui.components.KoraStatusBanner
import com.example.ui.theme.*

enum class AuthMode { LOGIN, SIGNUP, FORGOT_PASSWORD }

@Composable
fun AuthScreen(
    uiState: KoraUiState,
    initialMode: AuthMode = AuthMode.LOGIN,
    onBack: () -> Unit,
    onSignIn: (String, String) -> Unit,
    onSignUp: (email: String, password: String, fullName: String, username: String, role: String, storeName: String) -> Unit,
    onRecoverPassword: (String) -> Unit,
    onResendVerification: (String) -> Unit,
    onDismissMessage: () -> Unit,
) {
    var mode by remember { mutableStateOf(initialMode) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var storeName by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("creator") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val validEmail = email.trim().let { it.contains("@") && it.substringAfter("@").contains(".") }
    val canSubmit = !uiState.isBusy && uiState.isAppwriteConfigured &&
        validEmail && (mode == AuthMode.FORGOT_PASSWORD || password.length >= 6) &&
        (mode != AuthMode.SIGNUP || (fullName.trim().length >= 2 && username.trim().length >= 3))

    Column(
        modifier = Modifier.fillMaxSize().background(KoraSurface)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.widthIn(max = 500.dp).fillMaxWidth().height(48.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).testTag("auth_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            KoraBrandLogo(modifier = Modifier.align(Alignment.Center), compact = true)
        }

        Spacer(Modifier.height(24.dp))
        Surface(
            modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = KoraWhite,
            shadowElevation = 5.dp,
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    when (mode) {
                        AuthMode.LOGIN -> "Welcome back"
                        AuthMode.SIGNUP -> "Create your account"
                        AuthMode.FORGOT_PASSWORD -> "Reset your password"
                    },
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = KoraInk,
                )
                Text(
                    when (mode) {
                        AuthMode.LOGIN -> "Sign in to continue to your Kora marketplace."
                        AuthMode.SIGNUP -> "Join Kora to discover or sell digital products."
                        AuthMode.FORGOT_PASSWORD -> "We’ll email you a secure password reset link."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoraMutedInk,
                )

                if (mode != AuthMode.FORGOT_PASSWORD) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = mode == AuthMode.LOGIN,
                            onClick = { mode = AuthMode.LOGIN; localError = null },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text("Sign in") }
                        SegmentedButton(
                            selected = mode == AuthMode.SIGNUP,
                            onClick = { mode = AuthMode.SIGNUP; localError = null },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text("Create account") }
                    }
                } else {
                    TextButton(onClick = { mode = AuthMode.LOGIN; localError = null }) {
                        Text("Back to sign in")
                    }
                }

                AnimatedVisibility(visible = mode == AuthMode.SIGNUP) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("I want to", style = MaterialTheme.typography.labelLarge, color = KoraInk)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = role == "creator",
                                onClick = { role = "creator" },
                                label = { Text("Sell products") },
                                leadingIcon = { Icon(Icons.Default.Storefront, null, Modifier.size(18.dp)) },
                            )
                            FilterChip(
                                selected = role == "customer",
                                onClick = { role = "customer" },
                                label = { Text("Buy / learn") },
                                leadingIcon = { Icon(Icons.Default.ShoppingBag, null, Modifier.size(18.dp)) },
                            )
                        }
                        OutlinedTextField(
                            value = fullName, onValueChange = { fullName = it },
                            modifier = Modifier.fillMaxWidth().testTag("signup_fullname_input"),
                            label = { Text("Full name") }, leadingIcon = { Icon(Icons.Default.PersonOutline, null) },
                            singleLine = true, shape = RoundedCornerShape(14.dp),
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' || c == '-' } },
                            modifier = Modifier.fillMaxWidth().testTag("signup_username_input"),
                            label = { Text("Username / store handle") },
                            supportingText = { Text("Your Kora profile address") },
                            leadingIcon = { Icon(Icons.Default.AlternateEmail, null) },
                            singleLine = true, shape = RoundedCornerShape(14.dp),
                        )
                        if (role == "creator") {
                            OutlinedTextField(
                                value = storeName, onValueChange = { storeName = it },
                                modifier = Modifier.fillMaxWidth().testTag("signup_storename_input"),
                                label = { Text("Store name") }, leadingIcon = { Icon(Icons.Default.Store, null) },
                                singleLine = true, shape = RoundedCornerShape(14.dp),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = email, onValueChange = { email = it },
                    modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                    label = { Text("Email address") }, leadingIcon = { Icon(Icons.Default.Email, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true, shape = RoundedCornerShape(14.dp),
                )

                if (mode != AuthMode.FORGOT_PASSWORD) {
                    OutlinedTextField(
                        value = password, onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                        label = { Text("Password") }, leadingIcon = { Icon(Icons.Default.Lock, null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Toggle password visibility")
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true, shape = RoundedCornerShape(14.dp),
                    )
                    if (mode == AuthMode.LOGIN) {
                        TextButton(
                            onClick = { mode = AuthMode.FORGOT_PASSWORD; localError = null },
                            modifier = Modifier.align(Alignment.End),
                        ) { Text("Forgot password?") }
                    } else {
                        Text("Use at least 6 characters for your password.", style = MaterialTheme.typography.bodySmall, color = KoraMutedInk)
                    }
                }

                if (!uiState.isAppwriteConfigured) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Appwrite is not configured. Add APPWRITE_ENDPOINT and APPWRITE_PROJECT_ID to GitHub Actions secrets, then rebuild Kora.", modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                    }
                }

                KoraStatusBanner(
                    message = localError ?: uiState.errorBanner ?: uiState.authNotice,
                    isError = localError != null || uiState.errorBanner != null,
                    onDismiss = { localError = null; onDismissMessage() },
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = {
                        localError = null
                        val cleanEmail = email.trim()
                        if (!validEmail) {
                            localError = "Enter a valid email address."
                        } else when (mode) {
                            AuthMode.LOGIN -> {
                                if (password.length < 6) localError = "Password must be at least 6 characters."
                                else onSignIn(cleanEmail, password)
                            }
                            AuthMode.SIGNUP -> {
                                when {
                                    fullName.trim().length < 2 -> localError = "Enter your full name."
                                    username.trim().length < 3 -> localError = "Choose a username with at least 3 characters."
                                    password.length < 6 -> localError = "Password must be at least 6 characters."
                                    else -> onSignUp(cleanEmail, password, fullName.trim(), username.trim(), role, storeName.trim())
                                }
                            }
                            AuthMode.FORGOT_PASSWORD -> onRecoverPassword(cleanEmail)
                        }
                    },
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth().height(54.dp).testTag("auth_submit_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (uiState.isBusy) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = KoraWhite, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        when (mode) {
                            AuthMode.LOGIN -> "Sign in securely"
                            AuthMode.SIGNUP -> "Create Kora account"
                            AuthMode.FORGOT_PASSWORD -> "Send reset link"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (mode == AuthMode.LOGIN && validEmail) {
                    TextButton(
                        onClick = { onResendVerification(email.trim()) },
                        enabled = !uiState.isBusy && uiState.isAppwriteConfigured,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) { Text("Resend verification email") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = KoraMutedInk, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Your account is secured with Appwrite authentication.", style = MaterialTheme.typography.labelSmall, color = KoraMutedInk)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("By continuing, you agree to use Kora responsibly.", style = MaterialTheme.typography.labelSmall, color = KoraMutedInk)
    }
}
