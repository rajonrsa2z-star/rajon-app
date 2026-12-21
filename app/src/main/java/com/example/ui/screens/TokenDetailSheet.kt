package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BotSettings
import com.example.data.model.SignalSide
import com.example.data.model.Timeframe
import com.example.data.model.TokenAnalysis
import com.example.data.model.TokenRowItem
import com.example.ui.components.PriceSparkline
import com.example.ui.components.RsiThreadSparkline
import com.example.ui.components.SignalStrengthBadge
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
import kotlin.math.abs

private data class TradePlan(
    val side: SignalSide,
    val entryPrice: Double,
    val stopLossPrice: Double,
    val tp1Price: Double,
    val tp2Price: Double,
    val tp3Price: Double,
    val riskPct: Double,
    val riskRewardLabel: String,
    val suggestedLeverage: Int,
    val leverageReason: String
)

@Composable
fun TokenDetailSheet(
    item: TokenRowItem,
    timeframe: Timeframe,
    settings: BotSettings,
    onDismiss: () -> Unit,
    onManualTrade: (String, SignalSide) -> Unit
) {
    BackHandler(onBack = onDismiss)

    val analysis = item.analysis
    val plan = if (analysis != null && item.price > 0.0) {
        buildTradePlan(item.price, analysis)
    } else null

    val headerTintBrush = when {
        analysis?.signalSide == SignalSide.LONG -> longVerticalGradient(analysis.strength)
        analysis?.signalSide == SignalSide.SHORT -> shortVerticalGradient(analysis.strength)
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("token_detail_page")
    ) {
        // Top Bar with Back Button + Pair + Live Price + Signal Badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceCard)
                .let { mod -> if (headerTintBrush != null) mod.background(headerTintBrush) else mod }
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("detail_back_button")
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = item.symbol,
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = timeframe.label,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(GoldPrimary.copy(alpha = 0.16f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = Formatters.formatPrice(item.price),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = Formatters.formatPercent(item.changePercent24h),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (item.changePercent24h >= 0) LongMid else ShortMid
                    )
                    Text(
                        text = "Vol ${Formatters.formatCompactVolume(item.quoteVolume24h)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        color = TextSecondary
                    )
                }
            }

            SignalStrengthBadge(
                side = analysis?.signalSide ?: SignalSide.NEUTRAL,
                strength = analysis?.strength ?: 0,
                statusCode = analysis?.statusCode ?: "SCAN",
                isEntryReady = analysis?.isEntryReady == true,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        HorizontalDivider(color = BorderHairline, thickness = 0.6.dp)

        // Scrollable Detail Body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (analysis == null || plan == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = GoldPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Fetching live klines for RSI / EMA / MACD / VWAP…",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.5.sp,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                // 1. Simple-Words Explanation: Why READY or WAIT
                val reasonColor = when {
                    analysis.isEntryReady && analysis.signalSide == SignalSide.LONG -> LongMid
                    analysis.isEntryReady && analysis.signalSide == SignalSide.SHORT -> ShortMid
                    else -> WarnAmber
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(reasonColor.copy(alpha = 0.12f))
                        .border(0.8.dp, reasonColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = "Signal reason",
                        tint = reasonColor,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(14.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (analysis.isEntryReady) {
                                "WHY READY — ${analysis.signalSide.name} (${analysis.strength}%)"
                            } else {
                                "WHY WAIT — ${analysis.statusCode}"
                            },
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = reasonColor
                        )
                        Text(
                            text = buildSimpleReason(analysis),
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 10.sp,
                            lineHeight = 13.5.sp,
                            color = TextPrimary
                        )
                    }
                }

                // 2. Mini Chart (Price + RSI Sparkline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "PRICE CHART (${timeframe.label})",
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted
                        )
                        PriceSparkline(
                            values = analysis.priceHistory,
                            isBullish = plan.side != SignalSide.SHORT,
                            modifier = Modifier.fillMaxWidth(),
                            height = 60.dp
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "RSI(14) ${"%.1f".format(analysis.rsi)} (${if (analysis.rsiDelta >= 0) "+" else ""}${"%.1f".format(analysis.rsiDelta)})",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (analysis.rsiDelta >= 0) LongMid else ShortMid
                        )
                        RsiThreadSparkline(
                            values = analysis.rsiHistory,
                            rsiDelta = analysis.rsiDelta,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(0.5.dp, BorderHairline, RoundedCornerShape(4.dp)),
                            height = 60.dp
                        )
                    }
                }

                // 3. Trade Plan Card: Entry, Stop Loss, TP1, TP2, TP3, Risk:Reward, Leverage Suggestion
                val sideColor = if (plan.side == SignalSide.LONG) LongMid else ShortMid
                val planHeading = if (analysis.signalSide != SignalSide.NEUTRAL) {
                    "${plan.side.name} TRADE PLAN"
                } else {
                    "REFERENCE ${plan.side.name} LEVELS (WAIT)"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceCard)
                        .border(0.7.dp, BorderHairline, RoundedCornerShape(6.dp))
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = planHeading,
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = sideColor
                        )
                        Text(
                            text = "R:R ${plan.riskRewardLabel}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(GoldContainer)
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlanMetricBox(
                            label = "ENTRY",
                            value = Formatters.formatPrice(plan.entryPrice),
                            sub = "Live mark",
                            valueColor = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        PlanMetricBox(
                            label = "STOP LOSS",
                            value = Formatters.formatPrice(plan.stopLossPrice),
                            sub = "-${"%.2f".format(plan.riskPct * 100.0)}%",
                            valueColor = ShortMid,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlanMetricBox(
                            label = "TP1 (1R)",
                            value = Formatters.formatPrice(plan.tp1Price),
                            sub = "+${"%.2f".format(plan.riskPct * 100.0)}%",
                            valueColor = LongMid,
                            modifier = Modifier.weight(1f)
                        )
                        PlanMetricBox(
                            label = "TP2 (2R)",
                            value = Formatters.formatPrice(plan.tp2Price),
                            sub = "+${"%.2f".format(plan.riskPct * 200.0)}%",
                            valueColor = LongMid,
                            modifier = Modifier.weight(1f)
                        )
                        PlanMetricBox(
                            label = "TP3 (3R)",
                            value = Formatters.formatPrice(plan.tp3Price),
                            sub = "+${"%.2f".format(plan.riskPct * 300.0)}%",
                            valueColor = LongMid,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(SurfaceElevated)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "LEVERAGE SUGGESTION",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextMuted
                            )
                            Text(
                                text = "${plan.suggestedLeverage}x  (${plan.leverageReason})",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = GoldPrimary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "YOUR BOT TP/SL",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextMuted
                            )
                            Text(
                                text = "+$${"%.2f".format(settings.tpDollars)} / -$${"%.2f".format(settings.slDollars)}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                    }
                }

                // 4. All 5 Indicators with Exact Live Values + LONG / SHORT Badges
                val vwapDistPct = if (analysis.vwap > 0.0) {
                    ((item.price - analysis.vwap) / analysis.vwap) * 100.0
                } else 0.0
                val volumeSide = when {
                    !analysis.volumeRising -> SignalSide.NEUTRAL
                    analysis.lastCandleBullish -> SignalSide.LONG
                    else -> SignalSide.SHORT
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceCard)
                        .border(0.7.dp, BorderHairline, RoundedCornerShape(6.dp))
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "INDICATORS (${analysis.votesCount}/5 AGREE)",
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldPrimary
                        )
                        Text(
                            text = if (analysis.has15mResolution) {
                                "15m: ${if (analysis.move15mPct >= 0) "+" else ""}${"%.2f".format(analysis.move15mPct)}%"
                            } else {
                                "TF: ${timeframe.label}"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 8.sp,
                            color = TextSecondary
                        )
                    }
                    HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)

                    IndicatorStatusRow(
                        name = "RSI (14)",
                        value = "${"%.1f".format(analysis.rsi)} (${if (analysis.rsiDelta >= 0) "+" else ""}${"%.1f".format(analysis.rsiDelta)})",
                        side = analysis.rsiBias,
                        overrideTag = when {
                            analysis.rsi > 70.0 -> "WAIT >70"
                            analysis.rsi < 30.0 -> "WAIT <30"
                            else -> null
                        }
                    )
                    HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)

                    IndicatorStatusRow(
                        name = "EMA 9 / 21 / 50",
                        value = "${Formatters.formatPrice(analysis.ema9)} / ${Formatters.formatPrice(analysis.ema21)} / ${Formatters.formatPrice(analysis.ema50)}",
                        side = analysis.emaTrend
                    )
                    HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)

                    IndicatorStatusRow(
                        name = "MACD (12,26,9)",
                        value = "H:${Formatters.formatMacd(analysis.macdHistogram)} L:${Formatters.formatMacd(analysis.macdLine)}",
                        side = analysis.macdBias
                    )
                    HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)

                    IndicatorStatusRow(
                        name = "VWAP",
                        value = "${Formatters.formatPrice(analysis.vwap)} (${if (vwapDistPct >= 0) "+" else ""}${"%.2f".format(vwapDistPct)}%)",
                        side = analysis.vwapBias
                    )
                    HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)

                    IndicatorStatusRow(
                        name = "Volume",
                        value = "${"%.2f".format(analysis.volumeRatio)}x avg ${if (analysis.volumeRising) "↑ rising" else "↓ low"}",
                        side = volumeSide
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        // Fixed Bottom Manual Order Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceCard)
                .border(0.5.dp, BorderHairline)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "ORDER ${Formatters.formatUsdt(settings.tradeAmountUsd)} · ${settings.leverage}x",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    color = TextSecondary
                )
                Text(
                    text = "TP +$${"%.2f".format(settings.tpDollars)} / SL -$${"%.2f".format(settings.slDollars)}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldPrimary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_open_long")
                        .clip(RoundedCornerShape(6.dp))
                        .background(LongDeep)
                        .border(1.dp, LongMid, RoundedCornerShape(6.dp))
                        .clickable {
                            onManualTrade(item.symbol, SignalSide.LONG)
                            onDismiss()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "OPEN LONG",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_open_short")
                        .clip(RoundedCornerShape(6.dp))
                        .background(ShortDeep)
                        .border(1.dp, ShortMid, RoundedCornerShape(6.dp))
                        .clickable {
                            onManualTrade(item.symbol, SignalSide.SHORT)
                            onDismiss()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "OPEN SHORT",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanMetricBox(
    label: String,
    value: String,
    sub: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(ObsidianBg)
            .border(0.5.dp, BorderSubtle, RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            fontFamily = SpaceGroteskFamily,
            fontSize = 7.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextMuted,
            maxLines = 1
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = sub,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 7.5.sp,
            color = TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun IndicatorStatusRow(
    name: String,
    value: String,
    side: SignalSide,
    overrideTag: String? = null
) {
    val badgeText = overrideTag ?: when (side) {
        SignalSide.LONG -> "LONG"
        SignalSide.SHORT -> "SHORT"
        SignalSide.NEUTRAL -> "WAIT"
    }
    val badgeColor = when {
        overrideTag != null -> WarnAmber
        side == SignalSide.LONG -> LongMid
        side == SignalSide.SHORT -> ShortMid
        else -> TextMuted
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = name,
                fontFamily = SpaceGroteskFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.2.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = badgeText,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = if (badgeText == "LONG" || badgeText == "SHORT") Color.White else badgeColor,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(
                    when {
                        overrideTag != null -> WarnAmber.copy(alpha = 0.22f)
                        side == SignalSide.LONG -> LongDeep
                        side == SignalSide.SHORT -> ShortDeep
                        else -> SurfaceElevated
                    }
                )
                .border(0.6.dp, badgeColor.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private fun buildTradePlan(entry: Double, analysis: TokenAnalysis): TradePlan {
    val side = when {
        analysis.signalSide == SignalSide.LONG -> SignalSide.LONG
        analysis.signalSide == SignalSide.SHORT -> SignalSide.SHORT
        analysis.emaTrend == SignalSide.SHORT -> SignalSide.SHORT
        else -> SignalSide.LONG
    }

    val recentHigh = analysis.priceHistory.maxOrNull()?.toDouble() ?: entry
    val recentLow = analysis.priceHistory.minOrNull()?.toDouble() ?: entry
    val rangePct = if (entry > 0.0 && recentHigh > recentLow) {
        (recentHigh - recentLow) / entry
    } else {
        0.015
    }
    val riskPct = (rangePct * 0.45).coerceIn(0.0045, 0.03)
    val riskDist = entry * riskPct

    val sl: Double
    val tp1: Double
    val tp2: Double
    val tp3: Double
    if (side == SignalSide.LONG) {
        sl = (entry - riskDist).coerceAtLeast(entry * 0.01)
        tp1 = entry + riskDist * 1.0
        tp2 = entry + riskDist * 2.0
        tp3 = entry + riskDist * 3.0
    } else {
        sl = entry + riskDist
        tp1 = (entry - riskDist * 1.0).coerceAtLeast(entry * 0.01)
        tp2 = (entry - riskDist * 2.0).coerceAtLeast(entry * 0.01)
        tp3 = (entry - riskDist * 3.0).coerceAtLeast(entry * 0.01)
    }

    val (suggestedLev, levReason) = when {
        riskPct >= 0.022 -> 10 to "high volatility"
        riskPct >= 0.015 -> 15 to "moderate risk"
        riskPct >= 0.010 -> 20 to "balanced"
        analysis.strength >= 85 -> 50 to "tight range"
        analysis.strength >= 80 -> 30 to "low vol trend"
        else -> 15 to "conservative"
    }

    return TradePlan(
        side = side,
        entryPrice = entry,
        stopLossPrice = sl,
        tp1Price = tp1,
        tp2Price = tp2,
        tp3Price = tp3,
        riskPct = riskPct,
        riskRewardLabel = "1:2.0",
        suggestedLeverage = suggestedLev,
        leverageReason = levReason
    )
}

private fun buildSimpleReason(analysis: TokenAnalysis): String {
    return when {
        analysis.isEntryReady -> {
            val sideWord = if (analysis.signalSide == SignalSide.LONG) "LONG (buy)" else "SHORT (sell)"
            "${analysis.votesCount} of 5 indicators agree on $sideWord with ${analysis.strength}% confidence" +
                if (analysis.has15mResolution) {
                    " and the 15m move (${if (analysis.move15mPct >= 0) "+" else ""}${"%.2f".format(analysis.move15mPct)}%) is safe."
                } else {
                    " on closed candle confirmation."
                }
        }
        analysis.signalSide == SignalSide.LONG && analysis.rsi > 70.0 ->
            "RSI is ${"%.1f".format(analysis.rsi)} (above 70 overbought). Don't chase a LONG near the top — wait for a pullback."
        analysis.signalSide == SignalSide.SHORT && analysis.rsi < 30.0 ->
            "RSI is ${"%.1f".format(analysis.rsi)} (below 30 oversold). Don't chase a SHORT near the bottom — wait for a bounce."
        analysis.statusCode == "PUMPED" ->
            "Price jumped ${"%.2f".format(analysis.move15mPct)}% in the last 15 minutes (over +3%). Wait for a pullback so you don't buy the top."
        analysis.statusCode == "DUMPED" ->
            "Price dropped ${"%.2f".format(abs(analysis.move15mPct))}% in the last 15 minutes (over -3%). Wait for a bounce so you don't sell the bottom."
        analysis.statusCode == "LOW VOL" ->
            "Trading volume is low (${"%.2f".format(analysis.volumeRatio)}x average). Wait for stronger rising volume before entering."
        analysis.votesCount < 4 ->
            "Only ${analysis.votesCount} of 5 indicators agree right now (need at least 4 of 5 plus 80%+ confidence). Market is mixed."
        analysis.strength < 80 ->
            "${analysis.votesCount} of 5 indicators agree, but confidence is ${analysis.strength}% (need 80%+ for READY)."
        else ->
            "Waiting for a cleaner closed pullback candle and stronger agreement across indicators."
    }
}
