package com.example

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppTab
import com.example.ui.EfpMainViewModel
import com.example.ui.components.PixelAtmosphereBackground
import com.example.ui.screens.ActiveLabScreen
import com.example.ui.screens.CoinInspectorScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PositionsScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EfpQuantTheme
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingBorderBright
import com.example.ui.theme.NothingCharcoal
import com.example.ui.theme.NothingGreen
import com.example.ui.theme.NothingGrey
import com.example.ui.theme.NothingSurface
import com.example.ui.theme.NothingWhite
import java.util.Locale

/**
 * FragmentActivity is required by AndroidX BiometricPrompt for fingerprint quick-login.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            EfpQuantTheme {
                EfpQuantRoot()
            }
        }
    }
}

private data class NavDest(
    val tab: AppTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NAV_DESTS = listOf(
    NavDest(AppTab.SCANNER, Icons.Filled.Radar, Icons.Outlined.Radar),
    NavDest(AppTab.POSITIONS, Icons.Filled.AutoGraph, Icons.Outlined.AutoGraph),
    NavDest(AppTab.ACTIVE_LAB, Icons.Filled.Star, Icons.Outlined.StarOutline),
    NavDest(AppTab.SETTINGS, Icons.Filled.Tune, Icons.Outlined.Tune)
)

@Composable
fun EfpQuantRoot(vm: EfpMainViewModel = viewModel()) {
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val fragmentActivity = context as? FragmentActivity

    val canUseDeviceBiometric = remember(context) {
        val bm = BiometricManager.from(context)
        val status = bm.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        status == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun triggerFingerprintPrompt() {
        val act = fragmentActivity
        if (act == null || !canUseDeviceBiometric) {
            vm.showMessage("Biometric fingerprint sensor not available on this device.")
            return
        }
        val emailHint = uiState.auth.biometricEnrolledEmail ?: "your profile"
        val executor = ContextCompat.getMainExecutor(act)
        val prompt = BiometricPrompt(
            act,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    vm.authenticateViaBiometricSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        vm.showMessage("Biometric auth: $errString")
                    }
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Jsonic Trader")
            .setSubtitle("Fingerprint quick-login for $emailHint")
            .setNegativeButtonText("Use Email & PIN")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build()
        prompt.authenticate(promptInfo)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarEvent) {
        val msg = uiState.snackbarEvent
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.consumeSnackbar()
        }
    }

    PixelAtmosphereBackground {
        if (!uiState.auth.isAuthenticated) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = NothingSurface,
                            contentColor = NothingWhite,
                            actionColor = NothingGreen,
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
            ) { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(inner)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                    contentAlignment = Alignment.Center
                ) {
                    LoginScreen(
                        authState = uiState.auth,
                        canUseDeviceBiometric = canUseDeviceBiometric,
                        onLoginWithEmail = { email, pin, bio -> vm.authenticateWithEmail(email, pin, bio) },
                        onRequestBiometricPrompt = { triggerFingerprintPrompt() },
                        onClearError = { vm.clearAuthError() },
                        modifier = Modifier.widthIn(max = 520.dp)
                    )
                }
            }
            return@PixelAtmosphereBackground
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 700.dp
            val showingInspector = uiState.selectedAnalysis != null

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = NothingSurface,
                            contentColor = NothingWhite,
                            actionColor = NothingGreen,
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                },
                bottomBar = {
                    if (!isExpanded && !showingInspector) {
                        NothingPointLineBottomBar(
                            currentTab = uiState.currentTab,
                            onSelectTab = { vm.selectTab(it) }
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .let { if (showingInspector) it.windowInsetsPadding(WindowInsets.navigationBars) else it }
                ) {
                    if (isExpanded && !showingInspector) {
                        NavigationRail(
                            containerColor = NothingCharcoal,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            NAV_DESTS.forEach { dest ->
                                val selected = uiState.currentTab == dest.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { vm.selectTab(dest.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.tab.label,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = NothingGreen,
                                        selectedTextColor = NothingGreen,
                                        indicatorColor = NothingGreen.copy(alpha = 0.14f),
                                        unselectedIconColor = NothingGrey,
                                        unselectedTextColor = NothingGrey
                                    )
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val contentMod = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 860.dp)

                        val selectedAnalysis = uiState.selectedAnalysis
                        if (selectedAnalysis != null) {
                            val coinOpenPositions = uiState.openPositions.filter { it.symbol == selectedAnalysis.pair.symbol }
                            val activeBeStop = coinOpenPositions.firstOrNull { it.breakevenArmed }?.effectiveStopPrice
                            val coinAudits = uiState.predictionAudits.filter { it.symbol == selectedAnalysis.pair.symbol }
                            CoinInspectorScreen(
                                analysis = selectedAnalysis,
                                isActivated = uiState.activatedSymbols.contains(selectedAnalysis.pair.symbol),
                                openPositionCountForCoin = coinOpenPositions.size,
                                activeBreakevenStop = activeBeStop,
                                autoBreakevenOnTp1 = uiState.config.autoBreakevenOnTp1,
                                countdownFlow = vm.countdownState,
                                coinAudits = coinAudits,
                                isSendingWebhook = uiState.isSendingWebhook,
                                onBack = { vm.closeCoinInspector() },
                                onToggleActivate = { vm.toggleCoinActivation(selectedAnalysis.pair.symbol) },
                                onConfirmPosition = { vm.confirmTradePosition(it) },
                                onSendWebhook = { vm.sendTestWebhook(it) },
                                onNotify = { vm.showMessage(it) },
                                modifier = contentMod
                            )
                        } else {
                            when (uiState.currentTab) {
                                AppTab.SCANNER -> ScannerScreen(
                                    uiState = uiState,
                                    countdownFlow = vm.countdownState,
                                    onSelectCoin = { vm.openCoinInspector(it) },
                                    onToggleActivation = { vm.toggleCoinActivation(it) },
                                    onRescan = { vm.forceRescan("Manual 4H rescan triggered") },
                                    onDirectionFilter = { vm.setDirectionFilter(it) },
                                    onGradeFilter = { vm.setGradeFilter(it) },
                                    onToggleRsiDiv = { vm.toggleRsiDivFilter() },
                                    onToggleActivatedOnly = { vm.toggleActivatedOnlyFilter() },
                                    onCycleSort = { vm.setSortOption(it) },
                                    modifier = contentMod
                                )
                                AppTab.POSITIONS -> PositionsScreen(
                                    uiState = uiState,
                                    onOpenCoin = { vm.openCoinInspector(it) },
                                    onClosePosition = { pos, forced -> vm.closeTradeManually(pos, forced) },
                                    onDeleteTrade = { vm.deleteTradeRecord(it) },
                                    onClearHistory = { vm.clearClosedTradeHistory() },
                                    modifier = contentMod
                                )
                                AppTab.ACTIVE_LAB -> ActiveLabScreen(
                                    uiState = uiState,
                                    onToggleActivate = { vm.toggleCoinActivation(it) },
                                    onOpenCoin = { vm.openCoinInspector(it) },
                                    modifier = contentMod
                                )
                                AppTab.SETTINGS -> SettingsScreen(
                                    uiState = uiState,
                                    onUpdateConfig = { vm.updateEfpConfig(it) },
                                    onAddCustomSymbol = { vm.addCustomWatchlistSymbol(it) },
                                    onToggleBiometric = { vm.toggleBiometricForCurrentUser(it) },
                                    onSignOut = { vm.signOut() },
                                    modifier = contentMod
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Nothing OS Point-and-Line Bottom Navigation Bar with 1px dotted top rule
 * and glowing green constellation dot on the active tab.
 */
@Composable
private fun NothingPointLineBottomBar(
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NothingBlack)
            .drawBehind {
                drawLine(
                    color = NothingBorderBright,
                    start = Offset(0f, 0.5f),
                    end = Offset(size.width, 0.5f),
                    strokeWidth = 1f,
                    pathEffect = dash
                )
            }
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            NAV_DESTS.forEach { dest ->
                val selected = currentTab == dest.tab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 58.dp)
                        .testTag("nav_${dest.tab.name.lowercase(Locale.US)}")
                        .clickable { onSelectTab(dest.tab) }
                        .padding(top = 7.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Canvas(modifier = Modifier.size(width = 16.dp, height = 5.dp)) {
                        if (selected) {
                            val c = Offset(size.width / 2f, size.height / 2f)
                            drawCircle(NothingGreen.copy(alpha = 0.28f), radius = 4.5.dp.toPx(), center = c)
                            drawCircle(NothingGreen, radius = 2.dp.toPx(), center = c)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.tab.label,
                        tint = if (selected) NothingGreen else NothingGrey,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = dest.tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) NothingGreen else NothingGrey,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
