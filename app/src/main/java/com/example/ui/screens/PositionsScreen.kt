package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.BotLogEntry
import com.example.data.model.ClosedTrade
import com.example.data.model.FuturesPosition
import com.example.data.model.PendingOrder
import com.example.data.model.SignalSide
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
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
import com.example.util.Formatters

@Composable
fun PositionsScreen(
    positions: List<FuturesPosition>,
    pendingOrders: List<PendingOrder>,
    closedTrades: List<ClosedTrade>,
    logs: List<BotLogEntry>,
    onClosePosition: (FuturesPosition) -> Unit,
    onCloseAllPositions: () -> Unit,
    onCancelOrder: (PendingOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Section 1: Open Positions
        item(key = "sec_open_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "OPEN POSITIONS (${positions.size})",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldPrimary
                )
                if (positions.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .testTag("close_all_positions_btn")
                            .clip(RoundedCornerShape(4.dp))
                            .background(ShortDeep)
                            .border(0.8.dp, ShortMid, RoundedCornerShape(4.dp))
                            .clickable { onCloseAllPositions() }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.close_all_btn),
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        if (positions.isEmpty()) {
            item(key = "empty_positions") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceCard)
                        .border(0.6.dp, BorderHairline, RoundedCornerShape(6.dp))
                        .padding(vertical = 14.dp, horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No open futures positions. Tap a token in SCAN or turn AUTO ON.",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                }
            }
        } else {
            items(positions, key = { it.id }) { pos ->
                OpenPositionCard(
                    position = pos,
                    onClose = { onClosePosition(pos) }
                )
            }
        }

        // Section 2: Pending Orders (also canceled instantly by PANIC)
        if (pendingOrders.isNotEmpty()) {
            item(key = "sec_orders_header") {
                Text(
                    text = "PENDING ORDERS (${pendingOrders.size})",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = WarnAmber,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(pendingOrders, key = { it.orderId }) { order ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(SurfaceCard)
                        .border(0.6.dp, WarnAmber.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "${order.symbol} · ${order.side.name} ${order.type}",
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Price ${Formatters.formatPrice(order.price)} · Qty ${order.quantity}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 8.5.sp,
                            color = TextSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(SurfaceElevated)
                            .border(0.6.dp, ShortMid, RoundedCornerShape(4.dp))
                            .clickable { onCancelOrder(order) }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "CANCEL",
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = ShortMid
                        )
                    }
                }
            }
        }

        // Section 3: Closed Trades History
        item(key = "sec_history_header") {
            Text(
                text = "CLOSED HISTORY (${closedTrades.size})",
                fontFamily = SpaceGroteskFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = TextSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (closedTrades.isEmpty()) {
            item(key = "empty_history") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(SurfaceCard)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No closed trades recorded yet.",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 9.5.sp,
                        color = TextMuted
                    )
                }
            }
        } else {
            items(closedTrades.take(15), key = { it.id }) { trade ->
                ClosedTradeRow(trade)
            }
        }

        // Section 4: Compact Bot Activity Log
        item(key = "sec_log_header") {
            Text(
                text = "BOT ACTIVITY LOG",
                fontFamily = SpaceGroteskFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = TextSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        item(key = "log_box") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(SurfaceCard)
                    .border(0.6.dp, BorderHairline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (logs.isEmpty()) {
                    Text(
                        text = "Waiting for events…",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        color = TextMuted
                    )
                } else {
                    logs.take(16).forEach { entry ->
                        val tagColor = when (entry.level) {
                            "LONG" -> LongMid
                            "SHORT" -> ShortMid
                            "PANIC" -> Color(0xFFFF4D4D)
                            "WARN" -> WarnAmber
                            else -> Color(0xFF60A5FA)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = entry.timeLabel,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 8.sp,
                                color = TextMuted
                            )
                            Text(
                                text = "[${entry.tag}]",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = tagColor
                            )
                            Text(
                                text = entry.message,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 8.sp,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenPositionCard(
    position: FuturesPosition,
    onClose: () -> Unit
) {
    val isLong = position.side == SignalSide.LONG
    val sideColor = if (isLong) LongMid else ShortMid
    val sideBg = if (isLong) LongDeep else ShortDeep
    val pnlColor = when {
        position.unrealizedPnl > 0.001 -> LongMid
        position.unrealizedPnl < -0.001 -> ShortMid
        else -> TextSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(SurfaceCard)
            .border(0.8.dp, sideColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = position.side.name,
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(sideBg)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
                Text(
                    text = position.symbol,
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "${position.leverage}x",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldPrimary
                )
                Text(
                    text = if (position.isLiveApi) "LIVE" else "PAPER",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 7.5.sp,
                    color = TextMuted
                )
            }
            // Prominent Close Position button
            Box(
                modifier = Modifier
                    .testTag("close_pos_${position.symbol}")
                    .clip(RoundedCornerShape(4.dp))
                    .background(ShortDeep)
                    .border(0.8.dp, ShortMid, RoundedCornerShape(4.dp))
                    .clickable { onClose() }
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.close_btn),
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MiniStat("ENTRY", Formatters.formatPrice(position.entryPrice), TextPrimary)
            MiniStat("MARK", Formatters.formatPrice(position.markPrice), TextPrimary)
            MiniStat("MARGIN", Formatters.formatUsdt(position.marginUsdt), GoldPrimary)
            MiniStat(
                "LIVE PnL",
                "${Formatters.formatSignedUsdt(position.unrealizedPnl)} (${"%.0f".format(position.roePercent)}%)",
                pnlColor
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "TP +$${"%.2f".format(position.tpDollars)} · SL -$${"%.2f".format(position.slDollars)}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.sp,
                color = TextMuted
            )
            Text(
                text = position.entryReason,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.sp,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun ClosedTradeRow(trade: ClosedTrade) {
    val pnlColor = if (trade.realizedPnl >= 0) LongMid else ShortMid
    val sideColor = if (trade.side == SignalSide.LONG) LongMid else ShortMid
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(5.dp))
            .background(SurfaceCard)
            .border(0.5.dp, BorderHairline, RoundedCornerShape(5.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = trade.side.name,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = sideColor
                )
                Text(
                    text = "${trade.symbol} ${trade.leverage}x",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = trade.exitReason,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 7.5.sp,
                    color = if (trade.exitReason == "PANIC") ShortMid else TextMuted
                )
            }
            Text(
                text = "${Formatters.formatPrice(trade.entryPrice)} → ${Formatters.formatPrice(trade.exitPrice)} · ${Formatters.formatShortDateTime(trade.closedAtMs)}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.sp,
                color = TextMuted
            )
        }
        Text(
            text = Formatters.formatSignedUsdt(trade.realizedPnl),
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = pnlColor
        )
    }
}

@Composable
private fun MiniStat(label: String, value: String, valueColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            fontFamily = SpaceGroteskFamily,
            fontSize = 7.sp,
            color = TextMuted,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.sp,
            color = valueColor,
            fontWeight = FontWeight.Bold
        )
    }
}
