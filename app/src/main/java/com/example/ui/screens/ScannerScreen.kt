package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingFlat
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.SignalSide
import com.example.data.model.SortMode
import com.example.data.model.Timeframe
import com.example.data.model.TokenRowItem
import com.example.ui.components.RsiThreadSparkline
import com.example.ui.components.RsiValueLabel
import com.example.ui.components.SignalStrengthBadge
import com.example.ui.components.VolumeBarIndicator
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LongDeep
import com.example.ui.theme.LongMid
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ShortDeep
import com.example.ui.theme.ShortMid
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarnAmber
import com.example.ui.theme.longVerticalGradient
import com.example.ui.theme.shortVerticalGradient
import com.example.util.Formatters

@Composable
fun ScannerScreen(
    rows: List<TokenRowItem>,
    selectedTimeframe: Timeframe,
    searchQuery: String,
    sortMode: SortMode,
    onlyReady: Boolean,
    totalMarketCount: Int,
    analyzedCount: Int,
    readyLongCount: Int,
    readyShortCount: Int,
    isScanning: Boolean,
    marketError: String?,
    onSelectTimeframe: (Timeframe) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectSort: (SortMode) -> Unit,
    onToggleOnlyReady: () -> Unit,
    onTokenClick: (String) -> Unit,
    onRetryScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Timeframe selector buttons: 1m 5m 15m 1h 4h 1D
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceCard)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Timeframe.entries.forEach { tf ->
                val selected = tf == selectedTimeframe
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tf_${tf.label}")
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (selected) GoldPrimary else SurfaceElevated)
                        .border(
                            width = 0.6.dp,
                            color = if (selected) GoldPrimary else BorderHairline,
                            shape = RoundedCornerShape(4.dp)
                        )
                        .clickable { onSelectTimeframe(tf) }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tf.label,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                        lineHeight = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) ObsidianBg else TextSecondary
                    )
                }
            }
        }

        // Instant Search Box (1-2 letters immediately filters all Binance Futures tokens)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceCard)
                .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(ObsidianBg)
                    .border(0.7.dp, if (searchQuery.isNotEmpty()) GoldPrimary else BorderHairline, RoundedCornerShape(5.dp))
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search tokens",
                    tint = TextMuted,
                    modifier = Modifier.size(13.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(id = R.string.search_hint),
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 10.sp,
                            color = TextMuted
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        ),
                        cursorBrush = SolidColor(GoldPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(14.dp)
                            .clickable { onSearchChange("") }
                    )
                }
            }

            // Live match count + ready signals chip
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${rows.size}/${totalMarketCount}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "L$readyLongCount·S$readyShortCount (${analyzedCount})",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 7.5.sp,
                    lineHeight = 9.sp,
                    color = TextMuted
                )
            }
        }

        // Compact Sort & Filter Chips Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Ready-only quick filter chip
            Box(
                modifier = Modifier
                    .testTag("filter_ready_chip")
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (onlyReady) GoldContainer else SurfaceElevated)
                    .border(
                        width = 0.6.dp,
                        color = if (onlyReady) GoldPrimary else BorderHairline,
                        shape = RoundedCornerShape(4.dp)
                    )
                    .clickable { onToggleOnlyReady() }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "READY",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (onlyReady) GoldPrimary else TextSecondary
                )
            }

            SortMode.entries.forEach { mode ->
                val active = mode == sortMode
                Box(
                    modifier = Modifier
                        .testTag("sort_${mode.name.lowercase()}")
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (active) Color(0xFF1E293B) else SurfaceElevated)
                        .border(
                            width = 0.6.dp,
                            color = if (active) Color(0xFF60A5FA) else BorderHairline,
                            shape = RoundedCornerShape(4.dp)
                        )
                        .clickable { onSelectSort(mode) }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = mode.label,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) Color.White else TextMuted
                    )
                }
            }
        }

        // Table Column Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceCard)
                .border(0.5.dp, BorderSubtle)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PAIR / VOL",
                fontFamily = SpaceGroteskFamily,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                modifier = Modifier.weight(1.05f)
            )
            Text(
                text = "PRICE / 24h",
                fontFamily = SpaceGroteskFamily,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                modifier = Modifier.weight(0.95f)
            )
            Text(
                text = "RSI · MACD · EMA",
                fontFamily = SpaceGroteskFamily,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                modifier = Modifier.weight(1.35f)
            )
            Text(
                text = "SIGNAL",
                fontFamily = SpaceGroteskFamily,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                modifier = Modifier.width(58.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.End
            )
        }

        // Stable flicker-free LazyColumn of ALL Binance Futures tokens
        when {
            rows.isEmpty() && isScanning -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = GoldPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Loading Binance Futures pairs…",
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
            }
            rows.isEmpty() && marketError != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = marketError,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = WarnAmber
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(GoldPrimary)
                                .clickable { onRetryScan() }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "RETRY SCAN",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = ObsidianBg
                            )
                        }
                    }
                }
            }
            rows.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            searchQuery.isNotBlank() -> "No matching futures token for \"$searchQuery\""
                            onlyReady -> "No READY signals on ${selectedTimeframe.label} yet"
                            sortMode == SortMode.LONG_FIRST -> "No 4/5 LONG signals on ${selectedTimeframe.label} yet"
                            sortMode == SortMode.SHORT_FIRST -> "No 4/5 SHORT signals on ${selectedTimeframe.label} yet"
                            else -> "Scanning top 150 coins…"
                        },
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("tokens_lazy_list"),
                    contentPadding = PaddingValues(bottom = 52.dp)
                ) {
                    items(
                        items = rows,
                        key = { it.symbol },
                        contentType = { "token_row" }
                    ) { item ->
                        TokenCompactRow(
                            item = item,
                            onClick = { onTokenClick(item.symbol) }
                        )
                        HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TokenCompactRow(
    item: TokenRowItem,
    onClick: () -> Unit
) {
    val analysis = item.analysis
    val rowBrush: Brush = when {
        analysis?.signalSide == SignalSide.LONG -> longVerticalGradient(analysis.strength)
        analysis?.signalSide == SignalSide.SHORT -> shortVerticalGradient(analysis.strength)
        item.openPositionSide == SignalSide.LONG -> Brush.verticalGradient(
            listOf(LongDeep.copy(alpha = 0.35f), LongDeep.copy(alpha = 0.12f))
        )
        item.openPositionSide == SignalSide.SHORT -> Brush.verticalGradient(
            listOf(ShortDeep.copy(alpha = 0.35f), ShortDeep.copy(alpha = 0.12f))
        )
        else -> SolidColor(ObsidianBg)
    }
    val hasSignalBar = analysis?.signalSide == SignalSide.LONG ||
        analysis?.signalSide == SignalSide.SHORT ||
        item.openPositionSide == SignalSide.LONG ||
        item.openPositionSide == SignalSide.SHORT

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianBg)
            .background(rowBrush)
            .drawBehind {
                if (hasSignalBar) {
                    drawRect(
                        brush = rowBrush,
                        topLeft = Offset.Zero,
                        size = Size(3.5.dp.toPx(), size.height)
                    )
                }
            }
            .clickable { onClick() }
            .padding(start = 10.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Col 1: Pair + Vol + Volume Bar
        Column(
            modifier = Modifier.weight(1.05f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.baseAsset,
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 11.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.openPositionSide != null) {
                    val badgeColor = if (item.openPositionSide == SignalSide.LONG) LongMid else ShortMid
                    Text(
                        text = if (item.openPositionSide == SignalSide.LONG) "L" else "S",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(2.dp))
                            .background(badgeColor)
                            .padding(horizontal = 2.5.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = Formatters.formatCompactVolume(item.quoteVolume24h),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    color = TextMuted
                )
                if (analysis != null) {
                    Text(
                        text = "${"%.1f".format(analysis.volumeRatio)}x",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 7.5.sp,
                        lineHeight = 9.sp,
                        color = if (analysis.volumeRising) LongMid else if (analysis.volumeRatio < 1.0) WarnAmber else TextMuted
                    )
                }
            }
            VolumeBarIndicator(
                fraction = item.volumeBarFraction,
                volumeRatio = analysis?.volumeRatio,
                isRising = analysis?.volumeRising,
                modifier = Modifier.fillMaxWidth(0.92f)
            )
        }

        // Col 2: Live Price + 24h Percent
        Column(
            modifier = Modifier.weight(0.95f),
            verticalArrangement = Arrangement.spacedBy(1.5.dp)
        ) {
            Text(
                text = Formatters.formatPrice(item.price),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1
            )
            val pctColor = if (item.changePercent24h >= 0) LongMid else ShortMid
            Text(
                text = Formatters.formatPercent(item.changePercent24h),
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Medium,
                color = pctColor,
                maxLines = 1
            )
            if (item.openPositionPnl != null) {
                Text(
                    text = "PnL ${Formatters.formatSignedUsdt(item.openPositionPnl)}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 7.5.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (item.openPositionPnl >= 0) LongMid else ShortMid,
                    maxLines = 1
                )
            }
        }

        // Col 3: RSI value + tiny thread sparkline + MACD + EMA Trend
        Column(
            modifier = Modifier.weight(1.35f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (analysis != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RsiValueLabel(rsi = analysis.rsi, delta = analysis.rsiDelta)
                    RsiThreadSparkline(
                        values = analysis.rsiHistory,
                        rsiDelta = analysis.rsiDelta,
                        modifier = Modifier.weight(1f),
                        height = 17.dp
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // MACD + VWAP indicator
                    val macdColor = if (analysis.macdHistogram >= 0) LongMid else ShortMid
                    val vwapTag = when (analysis.vwapBias) {
                        SignalSide.LONG -> "V+"
                        SignalSide.SHORT -> "V-"
                        SignalSide.NEUTRAL -> "V~"
                    }
                    val vwapColor = when (analysis.vwapBias) {
                        SignalSide.LONG -> LongMid
                        SignalSide.SHORT -> ShortMid
                        SignalSide.NEUTRAL -> TextMuted
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "M:${Formatters.formatMacd(analysis.macdHistogram)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 7.4.sp,
                            lineHeight = 9.sp,
                            color = macdColor,
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                        Text(
                            text = vwapTag,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 7.4.sp,
                            lineHeight = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = vwapColor,
                            maxLines = 1
                        )
                    }
                    // EMA trend pill
                    val (emaIcon, emaLabel, emaColor) = when (analysis.emaTrend) {
                        SignalSide.LONG -> Triple(Icons.Filled.TrendingUp, "BULL", LongMid)
                        SignalSide.SHORT -> Triple(Icons.Filled.TrendingDown, "BEAR", ShortMid)
                        SignalSide.NEUTRAL -> Triple(Icons.Filled.TrendingFlat, "FLAT", TextMuted)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Icon(
                            imageVector = emaIcon,
                            contentDescription = "EMA trend $emaLabel",
                            tint = emaColor,
                            modifier = Modifier.size(9.dp)
                        )
                        Text(
                            text = emaLabel,
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 7.5.sp,
                            lineHeight = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = emaColor
                        )
                    }
                }
            } else {
                Text(
                    text = "Tap to scan RSI/MACD/EMA",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 7.8.sp,
                    color = TextMuted,
                    maxLines = 1
                )
            }
        }

        // Col 4: Signal Strength 0..100 (light->deep green/red)
        SignalStrengthBadge(
            side = analysis?.signalSide ?: SignalSide.NEUTRAL,
            strength = analysis?.strength ?: 0,
            statusCode = analysis?.statusCode ?: "SCAN",
            isEntryReady = analysis?.isEntryReady == true
        )
    }
}
