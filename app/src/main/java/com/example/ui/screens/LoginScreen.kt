package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.AuthUiState
import com.example.ui.components.BotMood
import com.example.ui.components.NeuralBotConstellationAvatar
import com.example.ui.components.PixelPanel
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingBorderBright
import com.example.ui.theme.NothingCharcoal
import com.example.ui.theme.NothingElevated
import com.example.ui.theme.NothingGreen
import com.example.ui.theme.NothingGrey
import com.example.ui.theme.NothingMuted
import com.example.ui.theme.NothingRed
import com.example.ui.theme.NothingSilver
import com.example.ui.theme.NothingSurface
import com.example.ui.theme.NothingWhite

/**
 * SCREEN 1: Jsonic Trader Welcome & Auth (Nothing OS Point-and-Line System)
 * Supports Email + Passcode/PIN persistent profiles and native Android Biometric Fingerprint quick unlock.
 */
@Composable
fun LoginScreen(
    authState: AuthUiState,
    canUseDeviceBiometric: Boolean,
    onLoginWithEmail: (email: String, passcode: String, enableBiometric: Boolean) -> Unit,
    onRequestBiometricPrompt: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var emailInput by remember(authState.savedEmailHint) { mutableStateOf(authState.savedEmailHint) }
    var passcodeInput by remember { mutableStateOf("") }
    var showPasscode by remember { mutableStateOf(false) }

    val biometricReady = canUseDeviceBiometric && !authState.biometricEnrolledEmail.isNullOrBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp)
            .testTag("login_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // Center Top: Large Generative Point-and-Line Neural Robot Logo
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NeuralBotConstellationAvatar(
                mood = if (authState.authError != null) BotMood.BEAR else BotMood.SCAN,
                modifier = Modifier.size(148.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))

            // Brand Title Block: "Jsonic Trader" + "DEV BY: ARSHIAAI" enclosed in green dot-line accents
            Text(
                text = "Jsonic Trader",
                style = MaterialTheme.typography.displayLarge,
                color = NothingWhite,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GreenNodeLineAccent(mirror = false)
                Text(
                    text = "DEV BY: ARSHIAAI",
                    style = MaterialTheme.typography.labelLarge,
                    color = NothingSilver
                )
                GreenNodeLineAccent(mirror = true)
            }

            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = "CONNECTING TO NEURAL TRADING NETWORK\n// JSONIC V3.0",
                style = MaterialTheme.typography.labelMedium,
                color = NothingGrey,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Input Cards + Biometric / Key Auth Pill
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 1: Email Address inside frosted squircle with 1px dotted border & + crosshairs
            PixelPanel(
                modifier = Modifier.fillMaxWidth(),
                borderColor = NothingBorderBright,
                accentCornerColor = NothingGrey,
                backgroundColor = NothingCharcoal,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "EMAIL ADDRESS / KEY",
                        style = MaterialTheme.typography.labelSmall,
                        color = NothingSilver
                    )
                    MicroDottedInputField(
                        value = emailInput,
                        onValueChange = {
                            emailInput = it
                            if (authState.authError != null) onClearError()
                        },
                        placeholder = "trader@jsonic.ai",
                        keyboardType = KeyboardType.Email,
                        isPassword = false,
                        testTagName = "login_email_input"
                    )
                }
            }

            // Card 2: Secure Passcode / PIN
            PixelPanel(
                modifier = Modifier.fillMaxWidth(),
                borderColor = NothingBorderBright,
                accentCornerColor = NothingGrey,
                backgroundColor = NothingCharcoal,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SECURE PASSCODE / PIN",
                            style = MaterialTheme.typography.labelSmall,
                            color = NothingSilver
                        )
                        IconButton(
                            onClick = { showPasscode = !showPasscode },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (showPasscode) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Toggle passcode visibility",
                                tint = NothingGrey,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    MicroDottedInputField(
                        value = passcodeInput,
                        onValueChange = {
                            passcodeInput = it
                            if (authState.authError != null) onClearError()
                        },
                        placeholder = "••••••••",
                        keyboardType = KeyboardType.Password,
                        isPassword = !showPasscode,
                        testTagName = "login_passcode_input"
                    )
                }
            }

            if (authState.authError != null) {
                Text(
                    text = authState.authError,
                    style = MaterialTheme.typography.bodySmall,
                    color = NothingRed,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Primary Action Pill: "AUTHENTICATE VIA BIOMETRIC / KEY"
            BiometricConstellationPillButton(
                text = if (authState.isAuthenticating) "AUTHENTICATING..." else "AUTHENTICATE VIA BIOMETRIC / KEY",
                isLoading = authState.isAuthenticating,
                onClick = {
                    if (passcodeInput.isNotBlank() && emailInput.isNotBlank()) {
                        onLoginWithEmail(emailInput, passcodeInput, true)
                    } else if (biometricReady) {
                        onRequestBiometricPrompt()
                    } else {
                        onLoginWithEmail(emailInput, passcodeInput, true)
                    }
                },
                tag = "login_primary_auth_button"
            )

            // Quick 1-Tap Fingerprint Banner whenever an account is already biometric-enrolled
            if (biometricReady) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(NothingSurface)
                        .clickable(onClick = onRequestBiometricPrompt)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("login_quick_biometric_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fingerprint,
                        contentDescription = "Fingerprint quick unlock",
                        tint = NothingGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "FINGERPRINT UNLOCK • ${authState.biometricEnrolledEmail}",
                        style = MaterialTheme.typography.labelMedium,
                        color = NothingGreen
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // Footer Telemetry
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "DEV BY: ARSHIAAI  •  SECURED BY JSONIC PROTOCOL",
                style = MaterialTheme.typography.labelSmall,
                color = NothingGrey,
                textAlign = TextAlign.Center
            )
            Text(
                text = "BUILD V3.02.56",
                style = MaterialTheme.typography.labelSmall,
                color = NothingMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun GreenNodeLineAccent(mirror: Boolean) {
    Canvas(modifier = Modifier.size(width = 28.dp, height = 8.dp)) {
        val cy = size.height / 2f
        val leftX = 3.dp.toPx()
        val rightX = size.width - 3.dp.toPx()
        drawLine(NothingGreen.copy(alpha = 0.65f), Offset(leftX, cy), Offset(rightX, cy), strokeWidth = 1.dp.toPx())
        drawCircle(NothingGreen, radius = 2.dp.toPx(), center = Offset(if (mirror) leftX else rightX, cy))
        drawCircle(NothingGreen.copy(alpha = 0.45f), radius = 1.4.dp.toPx(), center = Offset(if (mirror) rightX else leftX, cy))
    }
}

@Composable
private fun MicroDottedInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    isPassword: Boolean,
    testTagName: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(NothingBlack)
            .drawWithCache {
                val step = 6.dp.toPx()
                val dotCol = NothingWhite.copy(alpha = 0.08f)
                val borderCol = NothingBorder
                val r = 8.dp.toPx()
                val stroke = Stroke(1.dp.toPx())
                onDrawBehind {
                    var y = step
                    while (y < size.height - 2f) {
                        var x = step
                        while (x < size.width - 2f) {
                            drawRect(dotCol, Offset(x, y), Size(1.3f, 1.3f))
                            x += step
                        }
                        y += step
                    }
                    drawRoundRect(borderCol, cornerRadius = CornerRadius(r, r), style = stroke)
                }
            }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.titleSmall,
                color = NothingMuted
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.titleSmall.copy(color = NothingWhite),
            cursorBrush = SolidColor(NothingGreen),
            visualTransformation = if (isPassword) PasswordVisualTransformation('•') else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTagName)
        )
    }
}

@Composable
private fun BiometricConstellationPillButton(
    text: String,
    isLoading: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val shape = remember { RoundedCornerShape(999.dp) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .testTag(tag)
            .clip(shape)
            .drawWithCache {
                val r = size.height / 2f
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f)
                val stroke = Stroke(width = 1.1.dp.toPx(), pathEffect = dash)
                val leftPts = listOf(
                    Offset(10.dp.toPx(), size.height * 0.50f),
                    Offset(22.dp.toPx(), size.height * 0.24f),
                    Offset(24.dp.toPx(), size.height * 0.76f),
                    Offset(36.dp.toPx(), size.height * 0.50f)
                )
                val rightPts = listOf(
                    Offset(size.width - 10.dp.toPx(), size.height * 0.50f),
                    Offset(size.width - 22.dp.toPx(), size.height * 0.24f),
                    Offset(size.width - 24.dp.toPx(), size.height * 0.76f),
                    Offset(size.width - 36.dp.toPx(), size.height * 0.50f)
                )
                onDrawBehind {
                    drawRoundRect(NothingElevated, cornerRadius = CornerRadius(r, r))
                    // Glowing green constellation clusters at left & right edges
                    val edgeCol = NothingGreen.copy(alpha = 0.45f)
                    for (pts in listOf(leftPts, rightPts)) {
                        drawLine(edgeCol, pts[0], pts[1], 1f)
                        drawLine(edgeCol, pts[0], pts[2], 1f)
                        drawLine(edgeCol, pts[1], pts[3], 1f)
                        drawLine(edgeCol, pts[2], pts[3], 1f)
                        drawLine(edgeCol, pts[1], pts[2], 1f)
                        for (pt in pts) {
                            drawCircle(NothingGreen.copy(alpha = 0.22f), 5.dp.toPx(), pt)
                            drawCircle(NothingGreen, 2.dp.toPx(), pt)
                        }
                    }
                    drawRoundRect(
                        color = NothingGreen.copy(alpha = 0.72f),
                        topLeft = Offset(0.5f, 0.5f),
                        size = Size(size.width - 1f, size.height - 1f),
                        cornerRadius = CornerRadius(r, r),
                        style = stroke
                    )
                }
            }
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = NothingGreen
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Fingerprint,
                    contentDescription = null,
                    tint = NothingGreen,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = NothingWhite
            )
        }
    }
}
