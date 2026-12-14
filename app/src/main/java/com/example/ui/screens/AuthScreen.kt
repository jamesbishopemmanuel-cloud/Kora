package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.example.core.AppConfig
import com.example.ui.KoraUiState
import com.example.ui.components.ConfigNoticeCard
import com.example.ui.components.KoraBrandLogo
import com.example.ui.components.KoraStatusBanner
import com.example.ui.theme.*
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

enum class AuthMode { LOGIN, SIGNUP, FORGOT_PASSWORD }

@Composable
fun AuthScreen(
    uiState: KoraUiState,
    initialMode: AuthMode = AuthMode.LOGIN,
    onBack: () -> Unit,
    onSignIn: (String, String) -> Unit,
    onSignUp: (email: String, password: String, fullName: String, username: String, role: String, storeName: String) -> Unit,
    onGoogleToken: (String) -> Unit,
    onRecoverPassword: (String) -> Unit,
    onResendVerification: (String) -> Unit,
    onDismissMessage: () -> Unit,
) {
    var mode by remember { mutableStateOf(initialMode) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var storeName by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf("creator") }
    var localError by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KoraSurface)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .minimumInteractiveComponentSize()
                    .testTag("auth_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            KoraBrandLogo(modifier = Modifier.align(Alignment.Center), compact = true)
        }

        Spacer(Modifier.height(16.dp))

        if (!uiState.isSupabaseConfigured) {
            ConfigNoticeCard(modifier = Modifier.widthIn(max = 520.dp))
            Spacer(Modifier.height(16.dp))
        }

        KoraStatusBanner(
            message = localError ?: uiState.errorBanner ?: uiState.authNotice,
            isError = localError != null || uiState.errorBanner != null,
            onDismiss = {
                localError = null
                onDismissMessage()
            },
            modifier = Modifier.widthIn(max = 520.dp),
        )

        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            color = KoraWhite,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, KoraOutline),
            shadowElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Mode switcher
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == AuthMode.LOGIN,
                        onClick = { mode = AuthMode.LOGIN; localError = null },
                        shape = SegmentedButtonDefaults.itemShape(0, 3),
                    ) { Text("Login") }
                    SegmentedButton(
                        selected = mode == AuthMode.SIGNUP,
                        onClick = { mode = AuthMode.SIGNUP; localError = null },
                        shape = SegmentedButtonDefaults.itemShape(1, 3),
                    ) { Text("Sign Up") }
                    SegmentedButton(
                        selected = mode == AuthMode.FORGOT_PASSWORD,
                        onClick = { mode = AuthMode.FORGOT_PASSWORD; localError = null },
                        shape = SegmentedButtonDefaults.itemShape(2, 3),
                    ) { Text("Reset") }
                }

                Text(
                    text = when (mode) {
                        AuthMode.LOGIN -> "Welcome back to Kora"
                        AuthMode.SIGNUP -> "Create your Kora account"
                        AuthMode.FORGOT_PASSWORD -> "Reset your password"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = KoraInk,
                )

                AnimatedVisibility(visible = mode == AuthMode.SIGNUP) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Account Type", style = MaterialTheme.typography.labelLarge, color = KoraInk)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = selectedRole == "creator",
                                onClick = { selectedRole = "creator" },
                                label = { Text("Creator / Seller") },
                                leadingIcon = { Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            )
                            FilterChip(
                                selected = selectedRole == "customer",
                                onClick = { selectedRole = "customer" },
                                label = { Text("Customer / Learner") },
                                leadingIcon = { Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            )
                        }

                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Full Name") },
                            leadingIcon = { Icon(Icons.Filled.PersonOutline, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("signup_fullname_input"),
                        )

                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '-' } },
                            label = { Text("Username / Store Handle") },
                            supportingText = { Text("Storefront URL: kora.app/store/${username.ifBlank { "yourname" }}") },
                            leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("signup_username_input"),
                        )

                        if (selectedRole == "creator") {
                            OutlinedTextField(
                                value = storeName,
                                onValueChange = { storeName = it },
                                label = { Text("Store Name") },
                                leadingIcon = { Icon(Icons.Filled.Store, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("signup_storename_input"),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email Address") },
                    leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                )

                if (mode != AuthMode.FORGOT_PASSWORD) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Toggle password visibility",
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                    )
                }

                Button(
                    onClick = {
                        localError = null
                        val trimmedEmail = email.trim()
                        if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
                            localError = "Enter a valid email address."
                            return@Button
                        }
                        when (mode) {
                            AuthMode.LOGIN -> {
                                if (password.length < 6) {
                                    localError = "Password must be at least 6 characters."
                                    return@Button
                                }
                                onSignIn(trimmedEmail, password)
                            }
                            AuthMode.SIGNUP -> {
                                if (fullName.trim().length < 2) {
                                    localError = "Enter your full name."
                                    return@Button
                                }
                                if (username.trim().length < 3) {
                                    localError = "Choose a username with at least 3 characters."
                                    return@Button
                                }
                                if (password.length < 6) {
                                    localError = "Password must be at least 6 characters."
                                    return@Button
                                }
                                onSignUp(trimmedEmail, password, fullName, username, selectedRole, storeName)
                            }
                            AuthMode.FORGOT_PASSWORD -> {
                                onRecoverPassword(trimmedEmail)
                            }
                        }
                    },
                    enabled = !uiState.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("auth_submit_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (uiState.isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = KoraWhite, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = when (mode) {
                            AuthMode.LOGIN -> "Sign In"
                            AuthMode.SIGNUP -> "Create Free Account"
                            AuthMode.FORGOT_PASSWORD -> "Send Reset Link"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }

                if (mode == AuthMode.LOGIN && email.contains("@")) {
                    TextButton(
                        onClick = { onResendVerification(email.trim()) },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Resend email verification")
                    }
                }

                if (mode != AuthMode.FORGOT_PASSWORD) {
                    HorizontalDivider(color = KoraOutline)
                    OutlinedButton(
                        onClick = {
                            if (!AppConfig.isGoogleSignInConfigured) {
                                localError = "Add GOOGLE_WEB_CLIENT_ID in AI Studio Secrets to enable Google Sign-In."
                                return@OutlinedButton
                            }
                            scope.launch {
                                try {
                                    val cm = CredentialManager.create(context)
                                    val googleOption = GetSignInWithGoogleOption.Builder(AppConfig.googleWebClientId).build()
                                    val req = GetCredentialRequest.Builder().addCredentialOption(googleOption).build()
                                    val result = cm.getCredential(context, req)
                                    val googleCred = GoogleIdTokenCredential.createFrom(result.credential.data)
                                    onGoogleToken(googleCred.idToken)
                                } catch (e: Exception) {
                                    localError = e.localizedMessage ?: "Google Sign-In cancelled."
                                }
                            }
                        },
                        enabled = !uiState.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("google_signin_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = KoraPurplePrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Continue with Google", color = KoraInk)
                    }
                }
            }
        }
    }
}
