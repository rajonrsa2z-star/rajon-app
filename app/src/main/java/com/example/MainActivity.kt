package com.example

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppTab
import com.example.ui.components.TerminalHeader
import com.example.ui.screens.PositionsScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TokenDetailSheet
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarnAmber
import com.example.viewmodel.TradingBotViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val darkBar = android.graphics.Color.parseColor("#080A0E")
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(darkBar),
            navigationBarStyle = SystemBarStyle.dark(darkBar)
        )
        setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                RajonRsBotApp()
            }
        }
    }
}

@Composable
private fun RajonRsBotApp() {
    val context = LocalContext.current
    val app = context.applicationContext as android.app.Application
    val whatsappUrl = "https://wa.me/8801714959432"
    val viewModel: TradingBotViewModel = viewModel(
        factory = ViewModelProvider.AndroidViewModelFactory.getInstance(app)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Return to SCAN tab on system Back press from secondary tabs
    BackHandler(enabled = state.activeTab != AppTab.SCAN) {
        viewModel.selectTab(AppTab.SCAN)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Persistent Top Terminal Header with Round Logo, Live 1s Balance/PnL, Emergency PANIC, and AUTO toggle
        TerminalHeader(
            clockText = state.currentTimeText,
            countdownSec = state.scannerCountdownSec,
            isScanning = state.isScanning,
            isPanicRunning = state.isPanicRunning,
            autoTradeEnabled = state.settings.autoTradeEnabled,
            feedSource = state.feedSource,
            isFeedOffline = state.marketError != null || state.feedSource == com.example.data.model.FeedSource.NONE,
            priceUpdateTick = state.priceUpdateTick,
            isPriceFeedLive = state.isPriceFeedLive,
            tradingMode = state.tradingMode,
            wallet = state.wallet,
            openPositionsCount = state.positions.size,
            pendingOrdersCount = state.pendingOrders.size,
            bannerMessage = state.bannerMessage,
            bannerIsAlert = state.bannerIsAlert,
            onToggleAutoTrade = viewModel::toggleAutoTrade,
            onEmergencyPanic = viewModel::triggerEmergencyPanic,
            onManualRefresh = { viewModel.triggerImmediateScan(fullRefresh = true) },
            onDismissBanner = viewModel::dismissBanner
        )

        // Main Screen Content
        Box(modifier = Modifier.weight(1f)) {
            when (state.activeTab) {
                AppTab.SCAN -> ScannerScreen(
                    rows = state.tokenRows,
                    selectedTimeframe = state.selectedTimeframe,
                    searchQuery = state.searchQuery,
                    sortMode = state.sortMode,
                    onlyReady = state.onlyReadySignals,
                    totalMarketCount = state.totalMarketCount,
                    analyzedCount = state.analyzedCount,
                    readyLongCount = state.readyLongCount,
                    readyShortCount = state.readyShortCount,
                    isScanning = state.isScanning,
                    marketError = state.marketError,
                    onSelectTimeframe = viewModel::selectTimeframe,
                    onSearchChange = viewModel::updateSearchQuery,
                    onSelectSort = viewModel::selectSortMode,
                    onToggleOnlyReady = viewModel::toggleOnlyReady,
                    onTokenClick = viewModel::selectTokenForDetail,
                    onRetryScan = { viewModel.triggerImmediateScan(fullRefresh = true) }
                )
                AppTab.POS -> PositionsScreen(
                    positions = state.positions,
                    pendingOrders = state.pendingOrders,
                    closedTrades = state.closedTrades,
                    logs = state.logs,
                    onClosePosition = { viewModel.closePosition(it, "MANUAL") },
                    onCloseAllPositions = viewModel::closeAllPositions,
                    onCancelOrder = viewModel::cancelPendingOrder
                )
                AppTab.SET -> SettingsScreen(
                    settings = state.settings,
                    apiState = state.apiState,
                    onUpdateSettings = { newSettings, showBanner ->
                        viewModel.updateSettings(newSettings, showBanner)
                    },
                    onToggleAutoTrade = viewModel::toggleAutoTrade,
                    onSaveApiKeys = viewModel::saveApiKeys,
                    onTestApiConnection = viewModel::testApiConnection,
                    onClearApiKeys = viewModel::clearApiKeys,
                    onResetPaperWallet = viewModel::resetPaperWallet
                )
            }

            // Small floating WhatsApp icon button in bottom-right corner above bottom menu (no phone number shown)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 2.dp)
                    .size(48.dp)
                    .testTag("whatsapp_button")
                    .clickable(
                        interactionSource = null,
                        indication = null
                    ) {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(whatsappUrl))
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(
                                context,
                                "No app available to open WhatsApp chat",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .shadow(4.dp, CircleShape)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF16A34A))
                        .border(1.dp, Color(0xFF25D366), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = stringResource(id = R.string.whatsapp_cd),
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // Compact 3-Tab Bottom Navigation Bar with WindowInsets.navigationBars
        CompactBottomNav(
            activeTab = state.activeTab,
            openPositionsCount = state.positions.size,
            pendingOrdersCount = state.pendingOrders.size,
            onSelectTab = viewModel::selectTab
        )
    }

    // Full-screen Token Detail Page & Manual Trade Controls
    val selectedSym = state.selectedTokenSymbol
    val liveMatch = if (selectedSym != null) {
        state.tokenRows.firstOrNull { it.symbol == selectedSym }
    } else null
    var cachedDetailItem by remember(selectedSym) { mutableStateOf(liveMatch) }
    SideEffect {
        if (liveMatch != null && liveMatch != cachedDetailItem) {
            cachedDetailItem = liveMatch
        }
    }
    val itemToShow = liveMatch ?: cachedDetailItem
    if (selectedSym != null && itemToShow != null) {
        TokenDetailSheet(
            item = itemToShow,
            timeframe = state.selectedTimeframe,
            settings = state.settings,
            onDismiss = {
                viewModel.selectTokenForDetail(null)
            },
            onManualTrade = viewModel::manualTrade
        )
    }
    }
}

@Composable
private fun CompactBottomNav(
    activeTab: AppTab,
    openPositionsCount: Int,
    pendingOrdersCount: Int,
    onSelectTab: (AppTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceCard)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        HorizontalDivider(color = BorderHairline, thickness = 0.6.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(
                label = stringResource(id = R.string.tab_scan),
                selected = activeTab == AppTab.SCAN,
                badgeCount = 0,
                badgeColor = GoldPrimary,
                icon = if (activeTab == AppTab.SCAN) Icons.Filled.CandlestickChart else Icons.Outlined.CandlestickChart,
                testTag = "nav_scan",
                onClick = { onSelectTab(AppTab.SCAN) },
                modifier = Modifier.weight(1f)
            )
            NavItem(
                label = stringResource(id = R.string.tab_positions),
                selected = activeTab == AppTab.POS,
                badgeCount = openPositionsCount + pendingOrdersCount,
                badgeColor = if (pendingOrdersCount > 0) WarnAmber else GoldPrimary,
                icon = if (activeTab == AppTab.POS) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet,
                testTag = "nav_pos",
                onClick = { onSelectTab(AppTab.POS) },
                modifier = Modifier.weight(1f)
            )
            NavItem(
                label = stringResource(id = R.string.tab_settings),
                selected = activeTab == AppTab.SET,
                badgeCount = 0,
                badgeColor = GoldPrimary,
                icon = if (activeTab == AppTab.SET) Icons.Filled.Settings else Icons.Outlined.Settings,
                testTag = "nav_set",
                onClick = { onSelectTab(AppTab.SET) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    selected: Boolean,
    badgeCount: Int,
    badgeColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) GoldContainer else Color.Transparent)
            .border(
                width = if (selected) 0.7.dp else 0.dp,
                color = if (selected) GoldPrimary.copy(alpha = 0.65f) else Color.Transparent,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) GoldPrimary else TextMuted,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "  $label",
            fontFamily = SpaceGroteskFamily,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) GoldPrimary else TextMuted
        )
        if (badgeCount > 0) {
            Text(
                text = " $badgeCount",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = badgeColor
            )
        }
    }
}
