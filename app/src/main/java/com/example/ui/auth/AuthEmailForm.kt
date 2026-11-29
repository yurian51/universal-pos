package com.example.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPosColors

@Composable
internal fun AuthEmailForm(
    authState: AuthUiState,
    isSignUp: Boolean,
    isSwahili: Boolean,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String) -> Unit,
    onPasswordReset: (String) -> Unit,
    onResendVerification: (String, String) -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val posColors = LocalPosColors.current

    LaunchedEffect(authState.successMessage, authState.canResendVerification) {
        if (!authState.successMessage.isNullOrBlank() && !authState.canResendVerification) {
            password = ""
            confirmPassword = ""
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AnimatedVisibility(visible = !authState.errorMessage.isNullOrBlank()) {
            Surface(
                color = posColors.dangerContainer,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    posColors.danger.copy(alpha = 0.35f)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_error_banner")
                    .semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                Text(
                    text = authState.errorMessage.orEmpty(),
                    color = posColors.danger,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        AnimatedVisibility(visible = !authState.successMessage.isNullOrBlank()) {
            Surface(
                color = posColors.successContainer,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    posColors.success.copy(alpha = 0.35f)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_success_banner")
                    .semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                Text(
                    text = authState.successMessage.orEmpty(),
                    color = posColors.success,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_email_input"),
            label = { Text(if (isSwahili) "Barua pepe" else "Email") },
            singleLine = true,
            enabled = !authState.isLoading,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            )
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_password_input"),
            label = { Text(if (isSwahili) "Nenosiri" else "Password") },
            singleLine = true,
            enabled = !authState.isLoading,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done
            )
        )

        if (isSignUp) {
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_confirm_password_input"),
                label = { Text(if (isSwahili) "Thibitisha nenosiri" else "Confirm password") },
                singleLine = true,
                enabled = !authState.isLoading,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                )
            )
        }

        if (!isSignUp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        keyboardController?.hide()
                        onPasswordReset(email)
                    },
                    enabled = !authState.isLoading,
                    modifier = Modifier.testTag("auth_password_reset_button")
                ) {
                    Text(if (isSwahili) "Umesahau nenosiri?" else "Forgot password?")
                }
            }
        }

        Button(
            onClick = {
                keyboardController?.hide()
                if (isSignUp) {
                    onSignUp(email, password, confirmPassword)
                } else {
                    onSignIn(email, password)
                }
            },
            enabled = !authState.isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auth_email_submit_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            if (authState.loadingMethod == AuthLoadingMethod.EMAIL) {
                AuthProgressIndicator(
                    modifier = Modifier
                        .size(20.dp)
                        .testTag("email_sign_in_progress_indicator"),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    contentDescription = if (isSwahili) "Inathibitisha akaunti" else "Verifying account"
                )
                androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
            }
            Text(
                text = when {
                    authState.loadingMethod == AuthLoadingMethod.EMAIL && isSignUp ->
                        if (isSwahili) "Inatengeneza akaunti..." else "Creating account..."
                    authState.loadingMethod == AuthLoadingMethod.EMAIL ->
                        if (isSwahili) "Inaingia..." else "Signing in..."
                    isSignUp -> if (isSwahili) "Jisajili kwa barua pepe" else "Create account with email"
                    else -> if (isSwahili) "Ingia kwa barua pepe" else "Sign in with email"
                }
            )
        }

        if (authState.canResendVerification) {
            TextButton(
                onClick = {
                    keyboardController?.hide()
                    onResendVerification(email, password)
                },
                enabled = !authState.isLoading,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("auth_resend_verification_button")
            ) {
                Text(if (isSwahili) "Tuma tena uthibitisho" else "Resend verification email")
            }
        }
    }
}
