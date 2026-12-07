package com.forge.workout.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.forge.workout.R
import com.forge.workout.data.auth.AuthState
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.components.ForgeHairline
import com.forge.workout.ui.components.ForgePrimaryButton
import com.forge.workout.ui.components.ForgeSurface
import com.forge.workout.ui.components.ForgeTonalButton
import com.forge.workout.ui.components.ForgeTopBar
import com.forge.workout.ui.components.forgeFieldColors
import com.forge.workout.ui.i18n.UiText
import com.forge.workout.ui.i18n.asString
import com.forge.workout.ui.theme.ForgeThemeTokens

@Composable
fun LoginScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSignUp: () -> Unit,
    onOpenResetPassword: () -> Unit,
    onSignedIn: () -> Unit,
) {
    val vm: AuthViewModel = viewModel(factory = AuthViewModel.factory(container))
    val form by vm.form.collectAsStateWithLifecycle()
    val authState by vm.authState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val c = ForgeThemeTokens.colors
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(authState) {
        if (authState is AuthState.SignedIn) {
            onSignedIn()
        }
    }

    LaunchedEffect(form.errorMessage, form.infoMessage) {
        if (form.errorMessage != null || form.infoMessage != null) {
            scrollState.animateScrollTo(0)
        }
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.auth_login_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.auth_login_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary,
            )

            AuthFeedbackBanner(error = form.errorMessage, info = form.infoMessage)

            OutlinedTextField(
                value = form.email,
                onValueChange = vm::updateEmail,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.auth_email_label)) },
                singleLine = true,
                enabled = !form.isBusy,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
            )

            OutlinedTextField(
                value = form.password,
                onValueChange = vm::updatePassword,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.auth_password_label)) },
                singleLine = true,
                enabled = !form.isBusy,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_password_toggle),
                        onClick = { showPassword = !showPassword },
                    ) {
                        Icon(
                            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = stringResource(
                                if (showPassword) R.string.auth_hide_password else R.string.auth_show_password,
                            ),
                            tint = c.inkSecondary,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        vm.signInWithPassword()
                    },
                ),
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                val forgotLabel = stringResource(R.string.auth_forgot_password)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = forgotLabel,
                    onClick = onOpenResetPassword,
                    enabled = !form.isBusy,
                ) {
                    Text(
                        text = forgotLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = c.inkSecondary,
                    )
                }
            }

            ForgePrimaryButton(
                text = stringResource(R.string.auth_login_title),
                modifier = Modifier.fillMaxWidth(),
                enabled = !form.isBusy,
                loading = form.busyMode == AuthBusyMode.PASSWORD,
                onClick = {
                    focusManager.clearFocus()
                    vm.signInWithPassword()
                },
            )

            AuthOrDivider()

            ForgeTonalButton(
                text = stringResource(R.string.auth_continue_google),
                enabled = !form.isBusy,
                loading = form.busyMode == AuthBusyMode.GOOGLE,
                leadingContent = { GoogleLogoIcon() },
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    focusManager.clearFocus()
                    vm.startGoogleSignIn { url -> launchAuthCustomTab(context, url) }
                },
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                val noAccLabel = stringResource(R.string.auth_no_account)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = noAccLabel,
                    onClick = onOpenSignUp,
                    enabled = !form.isBusy,
                ) {
                    Text(
                        text = noAccLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = c.accent,
                    )
                }
            }
        }
    }
}

@Composable
fun SignUpScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    onSignedIn: () -> Unit,
) {
    val vm: AuthViewModel = viewModel(factory = AuthViewModel.factory(container))
    val form by vm.form.collectAsStateWithLifecycle()
    val authState by vm.authState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val c = ForgeThemeTokens.colors
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(authState) {
        if (authState is AuthState.SignedIn) {
            onSignedIn()
        }
    }

    LaunchedEffect(form.errorMessage, form.infoMessage) {
        if (form.errorMessage != null || form.infoMessage != null) {
            scrollState.animateScrollTo(0)
        }
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(R.string.auth_signup_title),
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.auth_signup_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary,
            )

            AuthFeedbackBanner(error = form.errorMessage, info = form.infoMessage)

            OutlinedTextField(
                value = form.email,
                onValueChange = vm::updateEmail,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.auth_email_label)) },
                singleLine = true,
                enabled = !form.isBusy,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
            )

            OutlinedTextField(
                value = form.password,
                onValueChange = vm::updatePassword,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.auth_password_label)) },
                supportingText = { Text(stringResource(R.string.account_pw_min_length)) },
                singleLine = true,
                enabled = !form.isBusy,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    com.forge.workout.ui.components.ForgeTooltipIconButton(
                        tooltip = stringResource(R.string.tooltip_password_toggle),
                        onClick = { showPassword = !showPassword },
                    ) {
                        Icon(
                            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = stringResource(
                                if (showPassword) R.string.auth_hide_password else R.string.auth_show_password,
                            ),
                            tint = c.inkSecondary,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
            )

            OutlinedTextField(
                value = form.confirmPassword,
                onValueChange = vm::updateConfirmPassword,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.account_confirm_pw_label)) },
                singleLine = true,
                enabled = !form.isBusy,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        vm.signUpWithPassword()
                    },
                ),
                shape = RoundedCornerShape(14.dp),
                colors = forgeFieldColors(),
            )

            Spacer(Modifier.height(4.dp))

            ForgePrimaryButton(
                text = stringResource(R.string.auth_signup_title),
                modifier = Modifier.fillMaxWidth(),
                enabled = !form.isBusy,
                loading = form.busyMode == AuthBusyMode.PASSWORD,
                onClick = {
                    focusManager.clearFocus()
                    vm.signUpWithPassword()
                },
            )

            AuthOrDivider()

            ForgeTonalButton(
                text = stringResource(R.string.auth_continue_google),
                enabled = !form.isBusy,
                loading = form.busyMode == AuthBusyMode.GOOGLE,
                leadingContent = { GoogleLogoIcon() },
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    focusManager.clearFocus()
                    vm.startGoogleSignIn { url -> launchAuthCustomTab(context, url) }
                },
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                val hasAccLabel = stringResource(R.string.auth_has_account)
                com.forge.workout.ui.components.ForgeTooltipTextButton(
                    tooltip = hasAccLabel,
                    onClick = onOpenLogin,
                    enabled = !form.isBusy,
                ) {
                    Text(
                        text = hasAccLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = c.accent,
                    )
                }
            }
        }
    }
}

@Composable
fun ResetPasswordScreen(
    container: AppContainer,
    recoveryMode: Boolean,
    onBack: () -> Unit,
    onCompleted: () -> Unit,
) {
    val vm: AuthViewModel = viewModel(factory = AuthViewModel.factory(container))
    val form by vm.form.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val c = ForgeThemeTokens.colors
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(form.passwordUpdated) {
        if (form.passwordUpdated) {
            onCompleted()
        }
    }

    LaunchedEffect(form.errorMessage, form.infoMessage) {
        if (form.errorMessage != null || form.infoMessage != null) {
            scrollState.animateScrollTo(0)
        }
    }

    Scaffold(
        containerColor = c.canvas,
        topBar = {
            ForgeTopBar(
                title = stringResource(
                    if (recoveryMode) R.string.auth_recovery_title else R.string.auth_reset_title,
                ),
                onBack = onBack,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(
                    if (recoveryMode) R.string.auth_recovery_subtitle else R.string.auth_reset_subtitle,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary,
            )

            AuthFeedbackBanner(error = form.errorMessage, info = form.infoMessage)

            if (recoveryMode) {
                OutlinedTextField(
                    value = form.password,
                    onValueChange = vm::updatePassword,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.account_new_pw_label)) },
                    supportingText = { Text(stringResource(R.string.account_pw_min_length)) },
                    singleLine = true,
                    enabled = !form.isBusy,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        com.forge.workout.ui.components.ForgeTooltipIconButton(
                            tooltip = stringResource(R.string.tooltip_password_toggle),
                            onClick = { showPassword = !showPassword },
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(
                                    if (showPassword) R.string.auth_hide_password else R.string.auth_show_password,
                                ),
                                tint = c.inkSecondary,
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )

                OutlinedTextField(
                    value = form.confirmPassword,
                    onValueChange = vm::updateConfirmPassword,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.account_confirm_pw_label)) },
                    singleLine = true,
                    enabled = !form.isBusy,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            vm.updateRecoveryPassword()
                        },
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )

                ForgePrimaryButton(
                    text = stringResource(R.string.auth_update_password_cta),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !form.isBusy,
                    loading = form.busyMode == AuthBusyMode.RESET,
                    onClick = {
                        focusManager.clearFocus()
                        vm.updateRecoveryPassword()
                    },
                )
            } else {
                OutlinedTextField(
                    value = form.email,
                    onValueChange = vm::updateEmail,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.auth_email_label)) },
                    singleLine = true,
                    enabled = !form.isBusy,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            vm.sendPasswordReset()
                        },
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = forgeFieldColors(),
                )

                ForgePrimaryButton(
                    text = stringResource(R.string.auth_send_reset_cta),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !form.isBusy,
                    loading = form.busyMode == AuthBusyMode.RESET,
                    onClick = {
                        focusManager.clearFocus()
                        vm.sendPasswordReset()
                    },
                )
            }
        }
    }
}

@Composable
private fun GoogleLogoIcon() {
    Icon(
        painter = painterResource(R.drawable.ic_google_g),
        contentDescription = null,
        tint = Color.Unspecified,
        modifier = Modifier.size(18.dp),
    )
}

@Composable
private fun AuthOrDivider() {
    val c = ForgeThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ForgeHairline(modifier = Modifier.weight(1f), color = c.hairline)
        Text(
            text = stringResource(R.string.auth_or_divider),
            style = MaterialTheme.typography.labelMedium,
            color = c.inkMuted,
        )
        ForgeHairline(modifier = Modifier.weight(1f), color = c.hairline)
    }
}

@Composable
private fun AuthFeedbackBanner(
    error: UiText?,
    info: UiText?,
) {
    val c = ForgeThemeTokens.colors
    val errorText = error?.asString()
    val infoText = info?.asString()
    if (errorText != null) {
        ForgeSurface(
            modifier = Modifier.fillMaxWidth(),
            containerColor = c.destructiveTint,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
        ) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = c.destructive,
            )
        }
    } else if (infoText != null) {
        ForgeSurface(
            modifier = Modifier.fillMaxWidth(),
            containerColor = c.accentTint,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
        ) {
            Text(
                text = infoText,
                style = MaterialTheme.typography.bodyMedium,
                color = c.onAccentTint,
            )
        }
    }
}
