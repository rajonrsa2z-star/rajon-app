package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FeedSource
import com.example.data.model.TradingMode
import com.example.data.model.WalletSnapshot
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LongDeep
import com.example.ui.theme.LongMid
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ShortDeep
import com.example.ui.theme.ShortMid
import com.example.ui.theme.ShortNeon
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarnAmber
import com.example.util.Formatters

@Composable
fun TerminalHeader(
    clockText: String,
    countdownSec: Int,
    isScanning: Boolean,
    isPanicRunning: Boolean,
    autoTradeEnabled: Boolean,
    feedSource: FeedSource,
    isFeedOffline: Boolean,
    priceUpdateTick: Long = 0L,
    isPriceFeedLive: Boolean = false,
    tradingMode: TradingMode,
    wallet: WalletSnapshot,
    openPositionsCount: Int,
    pendingOrdersCount: Int,
    bannerMessage: String?,
    bannerIsAlert: Boolean,
    onToggleAutoTrade: (Boolean) -> Unit,
    onEmergencyPanic: () -> Unit,
    onManualRefresh: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasExposure = autoTradeEnabled || openPositionsCount > 0 || pendingOrdersCount > 0
    val pulseTransition = rememberInfiniteTransition(label = "panic_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = if (hasExposure) 0.72f else 0.90f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "panic_alpha"
    )

    // Blink brightly every time a fresh live price update arrives
    var blinkActive by remember { mutableStateOf(false) }
    LaunchedEffect(priceUpdateTick) {
        if (priceUpdateTick > 0L) {
            blinkActive = true
            delay(280L)
            blinkActive = false
        }
    }
    val liveDotColor by animateColorAsState(
        targetValue = when {
            !isPriceFeedLive && isFeedOffline -> ShortMid
            blinkActive -> Color(0xFF00E676)
            isPriceFeedLive -> LongMid.copy(alpha = 0.72f)
            else -> TextMuted
        },
        animationSpec = tween(durationMillis = 160),
        label = "live_blink_dot"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Row 1: Round Rajon RS Logo + Title/Clock + Single-Line PANIC + AUTO ON/OFF
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.rajon_rs_logo),
                contentDescription = stringResource(id = R.string.logo_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(listOf(GoldPrimary, ShortMid)),
                        shape = CircleShape
                    )
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.brand_title),
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = clockText,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        lineHeight = 10.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    val modeColor = when (tradingMode) {
                        TradingMode.LIVE -> LongMid
                        TradingMode.TESTNET -> WarnAmber
                        TradingMode.PAPER -> Color(0xFF60A5FA)
                    }
                    Text(
                        text = tradingMode.shortTag,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 7.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = modeColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(modeColor.copy(alpha = 0.14f))
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                    val isLiveFeed = feedSource != FeedSource.NONE && !isFeedOffline
                    val feedBadgeColor = if (isLiveFeed) LongMid else ShortMid
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .testTag("feed_status_badge")
                            .clip(RoundedCornerShape(3.dp))
                            .background(feedBadgeColor.copy(alpha = 0.16f))
                            .border(0.5.dp, feedBadgeColor.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 3.5.dp, vertical = 1.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(feedBadgeColor)
                        )
                        Text(
                            text = if (isLiveFeed) "LIVE" else "OFFLINE",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 6.8.sp,
                            lineHeight = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = feedBadgeColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (isLiveFeed) {
                        Text(
                            text = feedSource.shortTag,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 6.5.sp,
                            lineHeight = 8.5.sp,
                            color = TextMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Prominent Single-Line Emergency PANIC Button
            Row(
                modifier = Modifier
                    .wrapContentWidth()
                    .testTag("emergency_panic_button")
                    .clip(RoundedCornerShape(5.dp))
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFDC2626).copy(alpha = pulseAlpha),
                                Color(0xFF991B1B)
                            )
                        )
                    )
                    .border(
                        width = 1.1.dp,
                        color = if (hasExposure) ShortNeon else Color(0xFFF87171),
                        shape = RoundedCornerShape(5.dp)
                    )
                    .clickable(enabled = !isPanicRunning) { onEmergencyPanic() }
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (isPanicRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(10.dp),
                        color = Color.White,
                        strokeWidth = 1.5.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Emergency panic stop all",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Text(
                    text = "PANIC",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    letterSpacing = 0.4.sp
                )
            }

            // Compact Single-Line AUTO ON/OFF toggle pill
            Row(
                modifier = Modifier
                    .wrapContentWidth()
                    .testTag("auto_trade_toggle")
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (autoTradeEnabled) LongDeep else SurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (autoTradeEnabled) LongMid else BorderHairline,
                        shape = RoundedCornerShape(5.dp)
                    )
                    .clickable { onToggleAutoTrade(!autoTradeEnabled) }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (autoTradeEnabled) Color(0xFF00E676) else TextMuted)
                )
                Text(
                    text = if (autoTradeEnabled) "ON" else "OFF",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 8.5.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (autoTradeEnabled) Color.White else TextSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Row 2: Live 1-Second Futures Balance Strip (Available, Margin, Total, All PnL, 20s Scan)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceCard)
                .border(0.5.dp, BorderHairline)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BalanceCell(
                label = "AVAIL",
                value = Formatters.formatUsdt(wallet.availableUsdt),
                valueColor = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            BalanceCell(
                label = "MARGIN",
                value = Formatters.formatUsdt(wallet.marginUsedUsdt),
                valueColor = GoldPrimary,
                modifier = Modifier.weight(0.95f)
            )
            BalanceCell(
                label = "TOTAL",
                value = Formatters.formatUsdt(wallet.totalFuturesBalanceUsdt),
                valueColor = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            val pnlColor = when {
                wallet.totalUnrealizedPnl > 0.001 -> LongMid
                wallet.totalUnrealizedPnl < -0.001 -> ShortMid
                else -> TextSecondary
            }
            BalanceCell(
                label = "PnL($openPositionsCount)",
                value = Formatters.formatSignedUsdt(wallet.totalUnrealizedPnl),
                valueColor = pnlColor,
                modifier = Modifier.weight(0.95f)
            )

            val showLivePill = isPriceFeedLive || (feedSource != FeedSource.NONE && !isFeedOffline)
            val pillBorder = when {
                showLivePill && blinkActive -> Color(0xFF00E676)
                showLivePill -> LongMid.copy(alpha = 0.55f)
                else -> ShortMid.copy(alpha = 0.65f)
            }
            val pillBg = when {
                showLivePill && blinkActive -> LongDeep.copy(alpha = 0.65f)
                showLivePill -> LongDeep.copy(alpha = 0.25f)
                else -> ShortDeep.copy(alpha = 0.28f)
            }
            Row(
                modifier = Modifier
                    .wrapContentWidth()
                    .testTag("refresh_scanner_button")
                    .clip(RoundedCornerShape(4.dp))
                    .background(pillBg)
                    .border(0.7.dp, pillBorder, RoundedCornerShape(4.dp))
                    .clickable { onManualRefresh() }
                    .padding(horizontal = 6.dp, vertical = 3.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.5.dp)
                        .clip(CircleShape)
                        .background(liveDotColor)
                )
                Text(
                    text = if (showLivePill) "LIVE" else "OFF",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (showLivePill && blinkActive) Color.White else if (showLivePill) Color(0xFF4ADE80) else ShortMid,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        AnimatedVisibility(
            visible = bannerMessage != null,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            if (bannerMessage != null) {
                val bg = if (bannerIsAlert) ShortDeep else Color(0xFF142838)
                val border = if (bannerIsAlert) ShortMid else Color(0xFF38BDF8).copy(alpha = 0.6f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .border(0.5.dp, border)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = bannerMessage,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Dismiss banner",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onDismissBanner() }
                    )
                }
            }
        }
        HorizontalDivider(color = BorderHairline, thickness = 0.5.dp)
    }
}

@Composable
private fun BalanceCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            fontFamily = SpaceGroteskFamily,
            fontSize = 7.sp,
            lineHeight = 9.sp,
            color = TextMuted,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
