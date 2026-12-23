package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.quant.EfpConfig
import com.example.quant.PivotMode
import com.example.quant.Top20Pairs
import com.example.ui.EfpUiState
import com.example.ui.components.PixelBadge
import com.example.ui.components.PixelButton
import com.example.ui.components.PixelChip
import com.example.ui.components.PixelPanel
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingBorderBright
import com.example.ui.theme.NothingCharcoal
import com.example.ui.theme.NothingGreen
import com.example.ui.theme.NothingGrey
import com.example.ui.theme.NothingRed
import com.example.ui.theme.NothingSilver
import com.example.ui.theme.NothingSurface
import com.example.ui.theme.NothingWhite
import java.util.Locale
import kotlin.math.roundToInt

/**
 * CONFIG SCREEN: Account & Fingerprint Biometrics + 4H-Exclusive Elliott Engine Calibration.
 */
@Composable
fun SettingsScreen(
    uiState: EfpUiState,
    onUpdateConfig: (EfpConfig) -> Unit,
    onAddCustomSymbol: (String) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cfg = uiState.config
    val context = LocalContext.current

    var webhookInput by remember(cfg.webhookUrl) { mutableStateOf(cfg.webhookUrl) }
    var customCoinInput by remember { mutableStateOf("") }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onUpdateConfig(cfg.copy(backgroundClassAAlertsEnabled = granted))
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Account Profile & Biometric Fingerprint Security
        item(key = "account_security") {
            PixelPanel(
                borderColor = NothingBorderBright,
                accentCornerColor = NothingGreen,
                backgroundColor = NothingCharcoal,
                glowEnabled = true
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TRADER PROFILE & BIOMETRICS",
                            style = MaterialTheme.typography.titleLarge,
                            color = NothingWhite
                        )
                        PixelBadge(text = "SYNCED", color = NothingGreen)
                    }
                    Text(
                        text = uiState.auth.currentUserEmail ?: "trader@jsonic.ai",
                        style = MaterialTheme.typography.titleSmall,
                        color = NothingGreen
                    )
                    Text(
                        text = "All confirmed positions, pip journal history, active lab pins, and 4H calibrations are persistently bound to this email profile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NothingSilver
                    )
                    ConfigSwitchRow(
                        title = "Fingerprint Biometric Quick-Login",
                        subtitle = "Unlock this email profile instantly using your phone's fingerprint sensor on next launch.",
                        checked = uiState.auth.biometricEnabledForUser,
                        tag = "switch_biometric_login",
                        onCheckedChange = onToggleBiometric
                    )
                    PixelButton(
                        text = "SIGN OUT / SWITCH ACCOUNT",
                        onClick = onSignOut,
                        accentColor = NothingRed,
                        textColor = NothingWhite,
                        filled = false,
                        modifier = Modifier.fillMaxWidth(),
                        tag = "sign_out_button"
                    )
                }
            }
        }

        // Header: 4H Exclusive Calibration Summary
        item(key = "calib_header") {
            PixelPanel(
                borderColor = NothingBorderBright,
                accentCornerColor = NothingWhite,
                backgroundColor = NothingCharcoal
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "4H ELLIOTT ENGINE CALIBRATION",
                        style = MaterialTheme.typography.titleLarge,
                        color = NothingWhite
                    )
                    Text(
                        text = "Exclusive 4H Elliott Wave + Fibo PRZ + Leg Power (X=D×S) calibration with automatic 1D macro filter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NothingSilver
                    )
                }
            }
        }

        // 1. Execution & Background Sync
        item(key = "trade_risk_switches") {
            PixelPanel(borderColor = NothingBorderBright, accentCornerColor = NothingGreen) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "1. EXECUTION & BACKGROUND SYNC",
                        style = MaterialTheme.typography.labelLarge,
                        color = NothingWhite
                    )
                    ConfigSwitchRow(
                        title = "Auto-Breakeven on TP1",
                        subtitle = "Tracks TP1/TP2 milestones and moves stop from SL1 to Entry automatically once TP1 hits.",
                        checked = cfg.autoBreakevenOnTp1,
                        tag = "switch_auto_breakeven",
                        onCheckedChange = { onUpdateConfig(cfg.copy(autoBreakevenOnTp1 = it)) }
                    )
                    ConfigSwitchRow(
                        title = "Background 4H Class A Alerts",
                        subtitle = "Periodically scans your active 4H pairs & settles open positions automatically.",
                        checked = cfg.backgroundClassAAlertsEnabled,
                        tag = "switch_workmanager_alerts",
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    onUpdateConfig(cfg.copy(backgroundClassAAlertsEnabled = true))
                                } else {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                onUpdateConfig(cfg.copy(backgroundClassAAlertsEnabled = enable))
                            }
                        }
                    )
                }
            }
        }

        // 2. Pivot Detection Mode (Swing L/R vs ATR ZigZag)
        item(key = "pivot_params") {
            PixelPanel(borderColor = NothingBorderBright, accentCornerColor = NothingSilver) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "2. PIVOT ENGINE & LOW-LAG FORMING W5",
                        style = MaterialTheme.typography.labelLarge,
                        color = NothingWhite
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PivotMode.entries.forEach { mode ->
                            PixelChip(
                                label = mode.label,
                                selected = cfg.pivotMode == mode,
                                onClick = { onUpdateConfig(cfg.copy(pivotMode = mode)) },
                                activeColor = NothingWhite,
                                solidWhenSelected = true,
                                modifier = Modifier.weight(1f),
                                tag = "pivot_mode_${mode.name.lowercase(Locale.US)}"
                            )
                        }
                    }
                    if (cfg.pivotMode == PivotMode.SWING_BARS) {
                        ConfigSliderRow(
                            label = "Pivot Left Bars",
                            valueText = "${cfg.pivotLeft}",
                            value = cfg.pivotLeft.toFloat(),
                            range = 2f..15f,
                            onValueChange = { onUpdateConfig(cfg.copy(pivotLeft = it.roundToInt())) }
                        )
                        ConfigSliderRow(
                            label = "Confirmed Pivot Right Bars",
                            valueText = "${cfg.pivotRight}",
                            value = cfg.pivotRight.toFloat(),
                            range = 2f..15f,
                            onValueChange = { onUpdateConfig(cfg.copy(pivotRight = it.roundToInt())) }
                        )
                        ConfigSliderRow(
                            label = "Forming W5 Min Right Bars",
                            valueText = "${cfg.formingW5MinRight} bars",
                            value = cfg.formingW5MinRight.toFloat(),
                            range = 2f..4f,
                            onValueChange = { onUpdateConfig(cfg.copy(formingW5MinRight = it.roundToInt())) }
                        )
                    } else {
                        ConfigSliderRow(
                            label = "ATR ZigZag Reversal Multiplier",
                            valueText = "${String.format(Locale.US, "%.1f", cfg.atrZigZagMultiplier)}×ATR",
                            value = cfg.atrZigZagMultiplier.toFloat(),
                            range = 1.0f..4.5f,
                            onValueChange = {
                                val rounded = (it * 10f).roundToInt() / 10.0
                                onUpdateConfig(cfg.copy(atrZigZagMultiplier = rounded))
                            }
                        )
                    }
                }
            }
        }

        // 3. 4H-Exclusive Leg Power (X = D * S) & Dual-Scale Fib PRZ
        item(key = "power_params") {
            PixelPanel(borderColor = NothingBorderBright, accentCornerColor = NothingGreen) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "3. 4H LEG POWER (X = D × S) & FIB PRZ",
                        style = MaterialTheme.typography.labelLarge,
                        color = NothingWhite
                    )
                    ConfigSliderRow(
                        label = "4H Slope Scale (default 2.20)",
                        valueText = String.format(Locale.US, "%.2f", cfg.slopeScale4h),
                        value = cfg.slopeScale4h.toFloat(),
                        range = 0.80f..3.50f,
                        onValueChange = {
                            val rounded = (it * 20f).roundToInt() / 20.0
                            onUpdateConfig(cfg.copy(slopeScale4h = rounded))
                        }
                    )
                    ConfigSliderRow(
                        label = "Min Power Delta % (Full Power Score)",
                        valueText = "${cfg.minPowerDiffPct.roundToInt()}%",
                        value = cfg.minPowerDiffPct.toFloat(),
                        range = 5f..40f,
                        onValueChange = { onUpdateConfig(cfg.copy(minPowerDiffPct = it.roundToInt().toDouble())) }
                    )
                    ConfigSliderRow(
                        label = "PRZ Confluence Tolerance %",
                        valueText = "${String.format(Locale.US, "%.1f", cfg.przTolPct)}%",
                        value = cfg.przTolPct.toFloat(),
                        range = 0.5f..5.0f,
                        onValueChange = {
                            val rounded = (it * 2f).roundToInt() / 2.0
                            onUpdateConfig(cfg.copy(przTolPct = rounded))
                        }
                    )
                    ConfigSliderRow(
                        label = "RSI(14) & ATR(14) Period",
                        valueText = "${cfg.rsiLen}",
                        value = cfg.rsiLen.toFloat(),
                        range = 7f..21f,
                        onValueChange = {
                            val v = it.roundToInt()
                            onUpdateConfig(cfg.copy(rsiLen = v, rsiSigLen = v, atrLen = v))
                        }
                    )
                }
            }
        }

        // 4. Configurable Scoring Weights (Normalized to 100)
        item(key = "weight_params") {
            val w = cfg.normalizedWeights()
            PixelPanel(borderColor = NothingBorderBright, accentCornerColor = NothingSilver) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "4. SCORING WEIGHTS (NORMALIZED TO 100)",
                        style = MaterialTheme.typography.labelLarge,
                        color = NothingWhite
                    )
                    ConfigSliderRow(
                        label = "Elliott Structure Weight",
                        valueText = "${w.elliott.roundToInt()} pts",
                        value = cfg.weightElliott.toFloat(),
                        range = 10f..50f,
                        onValueChange = { onUpdateConfig(cfg.copy(weightElliott = it.roundToInt().toDouble())) }
                    )
                    ConfigSliderRow(
                        label = "Dual-Scale Fib PRZ Weight",
                        valueText = "${w.fibPrz.roundToInt()} pts",
                        value = cfg.weightFibPrz.toFloat(),
                        range = 10f..50f,
                        onValueChange = { onUpdateConfig(cfg.copy(weightFibPrz = it.roundToInt().toDouble())) }
                    )
                    ConfigSliderRow(
                        label = "Leg Power (X=D×S) Weight",
                        valueText = "${w.legPower.roundToInt()} pts",
                        value = cfg.weightLegPower.toFloat(),
                        range = 10f..50f,
                        onValueChange = { onUpdateConfig(cfg.copy(weightLegPower = it.roundToInt().toDouble())) }
                    )
                    ConfigSliderRow(
                        label = "RSI Momentum & Breakout Weight",
                        valueText = "${w.momentum.roundToInt()} pts",
                        value = cfg.weightMomentum.toFloat(),
                        range = 10f..40f,
                        onValueChange = { onUpdateConfig(cfg.copy(weightMomentum = it.roundToInt().toDouble())) }
                    )
                }
            }
        }

        // 5. Watchlist Editor & Webhook
        item(key = "watchlist_and_webhook") {
            val activeWatchlist = Top20Pairs.resolveWatchlist(cfg.customWatchlistCsv, cfg.disabledWatchlistCsv)
            PixelPanel(borderColor = NothingBorderBright, accentCornerColor = NothingWhite) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "5. 4H WATCHLIST (${activeWatchlist.size} PAIRS) & WEBHOOK",
                        style = MaterialTheme.typography.labelLarge,
                        color = NothingWhite
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customCoinInput,
                            onValueChange = { customCoinInput = it },
                            placeholder = { Text("Add pair e.g. DOGE/USDT", style = MaterialTheme.typography.bodySmall, color = NothingGrey) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = NothingWhite),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NothingGreen,
                                unfocusedBorderColor = NothingBorderBright,
                                focusedContainerColor = NothingBlack,
                                unfocusedContainerColor = NothingBlack
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        PixelButton(
                            text = "ADD",
                            onClick = {
                                if (customCoinInput.isNotBlank()) {
                                    onAddCustomSymbol(customCoinInput)
                                    customCoinInput = ""
                                }
                            },
                            accentColor = NothingGreen,
                            textColor = NothingWhite,
                            tag = "add_watchlist_button"
                        )
                    }

                    OutlinedTextField(
                        value = webhookInput,
                        onValueChange = { webhookInput = it },
                        label = { Text("Telegram / Discord Webhook URL", style = MaterialTheme.typography.bodySmall, color = NothingGrey) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = NothingWhite),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NothingWhite,
                            unfocusedBorderColor = NothingBorderBright,
                            focusedContainerColor = NothingBlack,
                            unfocusedContainerColor = NothingBlack
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    PixelButton(
                        text = "SAVE WEBHOOK URL",
                        onClick = { onUpdateConfig(cfg.copy(webhookUrl = webhookInput.trim())) },
                        accentColor = NothingWhite,
                        textColor = NothingWhite,
                        filled = false,
                        modifier = Modifier.fillMaxWidth(),
                        tag = "save_webhook_button"
                    )
                }
            }
        }

        // 6. Reset & Jsonic Protocol Metadata
        item(key = "reset_and_info") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PixelButton(
                    text = "RESET 4H CALIBRATION TO DEFAULTS",
                    onClick = { onUpdateConfig(EfpConfig()) },
                    accentColor = NothingWhite,
                    textColor = NothingBlack,
                    modifier = Modifier.fillMaxWidth(),
                    tag = "reset_config_button"
                )
                PixelPanel(
                    borderColor = NothingBorder,
                    backgroundColor = NothingCharcoal,
                    showCrosshairs = false
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "JSONIC TRADER V3.02.56 // DEV BY: ARSHIAAI",
                            style = MaterialTheme.typography.labelMedium,
                            color = NothingWhite
                        )
                        Text(
                            text = "• Canonical 4H Elliott Wave Engine: ATR prominence pivot filtering, multi-hypothesis 6-pivot impulse/diagonal selector, W2/W4 alternation, W3 extension, W5 = 0.618×(0→3) PRZ cluster, and corrective Triangle/Flat rejection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NothingSilver
                        )
                        Text(
                            text = "• Mid-Wave Self-Verifying Tracker: tracks active mid-wave setups & ranks empirically verified high-confidence pairs at the top.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NothingSilver
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun ConfigSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(NothingBlack)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = NothingWhite)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = NothingGrey)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = NothingBlack,
                checkedTrackColor = NothingGreen,
                uncheckedThumbColor = NothingGrey,
                uncheckedTrackColor = NothingSurface
            )
        )
    }
}

@Composable
private fun ConfigSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = NothingWhite)
            Text(text = valueText, style = MaterialTheme.typography.titleSmall, color = NothingGreen)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = NothingWhite,
                activeTrackColor = NothingGreen,
                inactiveTrackColor = NothingBorder
            )
        )
    }
}
