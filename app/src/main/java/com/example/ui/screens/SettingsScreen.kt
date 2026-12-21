package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ApiConnectionState
import com.example.data.model.BotSettings
import com.example.ui.theme.BorderHairline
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
import com.example.viewmodel.TradingBotViewModel

@Composable
fun SettingsScreen(
    settings: BotSettings,
    apiState: ApiConnectionState,
    onUpdateSettings: (BotSettings, Boolean) -> Unit,
    onToggleAutoTrade: (Boolean) -> Unit,
    onSaveApiKeys: (String, String, Boolean) -> Unit,
    onTestApiConnection: () -> Unit,
    onClearApiKeys: () -> Unit,
    onResetPaperWallet: () -> Unit,
    modifier: Modifier = Modifier
) {
    var amountText by remember(settings.tradeAmountUsd) {
        mutableStateOf(settings.tradeAmountUsd.toString().removeSuffix(".0"))
    }
    var maxPosText by remember(settings.maxPositions) {
        mutableStateOf(settings.maxPositions.toString())
    }
    var selectedLeverage by remember(settings.leverage) {
        mutableStateOf(settings.leverage)
    }
    var tpText by remember(settings.tpDollars) {
        mutableStateOf("%.2f".format(settings.tpDollars))
    }
    var slText by remember(settings.slDollars) {
        mutableStateOf("%.2f".format(settings.slDollars))
    }

    var apiKeyInput by remember { mutableStateOf("") }
    var apiSecretInput by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }
    var useTestnet by remember(settings.useTestnet) { mutableStateOf(settings.useTestnet) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Card 1: Auto Trade Master Control (Default OFF)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(if (settings.autoTradeEnabled) LongDeep.copy(alpha = 0.35f) else SurfaceCard)
                .border(
                    width = 0.8.dp,
                    color = if (settings.autoTradeEnabled) LongMid else BorderHairline,
                    shape = RoundedCornerShape(6.dp)
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AUTO TRADE BOT",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (settings.autoTradeEnabled) LongMid else TextPrimary
                )
                Text(
                    text = "Enters only after pullback + close when RSI+EMA+MACD+VWAP+Vol agree (RSI ≤70 L / ≥30 S)",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 8.5.sp,
                    lineHeight = 11.sp,
                    color = TextSecondary
                )
            }
            Switch(
                checked = settings.autoTradeEnabled,
                onCheckedChange = onToggleAutoTrade,
                modifier = Modifier.testTag("settings_auto_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = LongMid,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = SurfaceElevated
                )
            )
        }

        // Card 2: Trade Controls (Typing Input Boxes + Preset Leverage Buttons + Save All)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(SurfaceCard)
                .border(0.6.dp, BorderHairline, RoundedCornerShape(6.dp))
                .padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "TRADE CONTROLS",
                fontFamily = SpaceGroteskFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = GoldPrimary
            )

            // Trade Amount ($) and Max Open Positions (typing input boxes)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "TRADE AMOUNT ($)",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 8.5.sp,
                        color = TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                    CompactField(
                        value = amountText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            amountText = filtered
                            filtered.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { parsed ->
                                onUpdateSettings(settings.copy(tradeAmountUsd = parsed), false)
                            }
                        },
                        placeholder = "e.g. 10",
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_trade_amount")
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "MAX OPEN POSITIONS",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 8.5.sp,
                        color = TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                    CompactField(
                        value = maxPosText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() }
                            maxPosText = filtered
                            filtered.toIntOrNull()?.takeIf { it >= 1 }?.let { parsed ->
                                onUpdateSettings(settings.copy(maxPositions = parsed), false)
                            }
                        },
                        placeholder = "e.g. 3",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_max_positions")
                    )
                }
            }

            // Leverage Preset Buttons: 10x 15x 20x 30x 50x 75x
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "LEVERAGE (CROSS)",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 8.5.sp,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TradingBotViewModel.LEVERAGE_OPTIONS.forEach { lev ->
                        val active = selectedLeverage == lev
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lev_${lev}x")
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) GoldPrimary else SurfaceElevated)
                                .border(
                                    width = 0.7.dp,
                                    color = if (active) GoldPrimary else BorderHairline,
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .clickable {
                                    selectedLeverage = lev
                                    onUpdateSettings(settings.copy(leverage = lev), false)
                                }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${lev}x",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) ObsidianBg else TextPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Take Profit ($) and Stop Loss ($) typing input boxes (defaults: 0.50 / 1.00)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "TAKE PROFIT ($)",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 8.5.sp,
                        color = LongMid,
                        fontWeight = FontWeight.SemiBold
                    )
                    CompactField(
                        value = tpText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            tpText = filtered
                            filtered.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { parsed ->
                                onUpdateSettings(settings.copy(tpDollars = parsed), false)
                            }
                        },
                        placeholder = "0.50",
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_tp_dollars")
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "STOP LOSS ($)",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 8.5.sp,
                        color = ShortMid,
                        fontWeight = FontWeight.SemiBold
                    )
                    CompactField(
                        value = slText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            slText = filtered
                            filtered.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { parsed ->
                                onUpdateSettings(settings.copy(slDollars = parsed), false)
                            }
                        },
                        placeholder = "1.00",
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_sl_dollars")
                    )
                }
            }

            // Explicit Save All button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_settings_btn")
                    .clip(RoundedCornerShape(5.dp))
                    .background(GoldPrimary)
                    .clickable {
                        val finalAmount = amountText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: settings.tradeAmountUsd
                        val finalMaxPos = maxPosText.toIntOrNull()?.takeIf { it >= 1 } ?: settings.maxPositions
                        val finalTp = tpText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: settings.tpDollars
                        val finalSl = slText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: settings.slDollars
                        onUpdateSettings(
                            settings.copy(
                                tradeAmountUsd = finalAmount,
                                maxPositions = finalMaxPos,
                                leverage = selectedLeverage,
                                tpDollars = finalTp,
                                slDollars = finalSl
                            ),
                            true
                        )
                    }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "SAVE ALL SETTINGS",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ObsidianBg
                )
            }
        }

        // Card 3: Local Encrypted Binance Futures API Credentials
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(SurfaceCard)
                .border(0.6.dp, BorderHairline, RoundedCornerShape(6.dp))
                .padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Local encrypted storage",
                        tint = GoldPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "BINANCE API (LOCAL ONLY)",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldPrimary
                    )
                }

                // Testnet / Live mode switch pills
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    MiniChoiceChip(
                        text = "LIVE",
                        active = !useTestnet,
                        onClick = { useTestnet = false }
                    )
                    MiniChoiceChip(
                        text = "TESTNET",
                        active = useTestnet,
                        onClick = { useTestnet = true }
                    )
                }
            }

            Text(
                text = stringResource(id = R.string.api_security_note),
                fontFamily = SpaceGroteskFamily,
                fontSize = 8.sp,
                lineHeight = 10.5.sp,
                color = TextMuted
            )

            // API Key status line
            val statusColor = when {
                apiState.isConnected -> LongMid
                apiState.hasKeysSaved -> WarnAmber
                else -> TextSecondary
            }
            Text(
                text = if (apiState.hasKeysSaved) "Saved: ${apiState.maskedKey} • ${apiState.statusMessage}"
                else apiState.statusMessage,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.5.sp,
                color = statusColor
            )

            // API Key field
            CompactSecretField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                placeholder = "Paste Binance Futures API Key",
                hidden = false,
                trailing = null,
                modifier = Modifier.testTag("input_api_key")
            )

            // API Secret field
            CompactSecretField(
                value = apiSecretInput,
                onValueChange = { apiSecretInput = it },
                placeholder = "Paste Binance Futures API Secret",
                hidden = !showSecret,
                trailing = {
                    Icon(
                        imageVector = if (showSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = "Toggle secret visibility",
                        tint = TextMuted,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { showSecret = !showSecret }
                    )
                },
                modifier = Modifier.testTag("input_api_secret")
            )

            // Save / Test / Clear buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("save_api_keys_btn")
                        .clip(RoundedCornerShape(5.dp))
                        .background(GoldPrimary)
                        .clickable {
                            onSaveApiKeys(apiKeyInput, apiSecretInput, useTestnet)
                            apiKeyInput = ""
                            apiSecretInput = ""
                        }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(id = R.string.save_keys),
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ObsidianBg
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("test_api_btn")
                        .clip(RoundedCornerShape(5.dp))
                        .background(SurfaceElevated)
                        .border(0.7.dp, Color(0xFF60A5FA), RoundedCornerShape(5.dp))
                        .clickable(enabled = !apiState.isTesting) { onTestApiConnection() }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (apiState.isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(11.dp),
                            color = Color(0xFF60A5FA),
                            strokeWidth = 1.4.dp
                        )
                    } else {
                        Text(
                            text = stringResource(id = R.string.test_conn),
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF60A5FA)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(0.8f)
                        .testTag("clear_api_keys_btn")
                        .clip(RoundedCornerShape(5.dp))
                        .background(ShortDeep.copy(alpha = 0.6f))
                        .border(0.7.dp, ShortMid, RoundedCornerShape(5.dp))
                        .clickable { onClearApiKeys() }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(id = R.string.clear_keys),
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // Card 4: Paper Wallet Utility
        if (!apiState.hasKeysSaved) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(SurfaceCard)
                    .border(0.6.dp, BorderHairline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PAPER DEMO WALLET",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Practice with real live Binance prices without risking funds.",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 8.sp,
                        color = TextMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .testTag("reset_paper_wallet_btn")
                        .clip(RoundedCornerShape(4.dp))
                        .background(SurfaceElevated)
                        .border(0.7.dp, GoldPrimary, RoundedCornerShape(4.dp))
                        .clickable { onResetPaperWallet() }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "RESET $1K",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldPrimary
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun CompactField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Decimal
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(ObsidianBg)
            .border(0.7.dp, BorderHairline, RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                color = TextMuted
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = TextStyle(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            ),
            cursorBrush = SolidColor(GoldPrimary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CompactSecretField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    hidden: Boolean,
    trailing: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(ObsidianBg)
            .border(0.7.dp, BorderHairline, RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 9.sp,
                    color = TextMuted
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.5.sp,
                    color = TextPrimary
                ),
                cursorBrush = SolidColor(GoldPrimary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun MiniChoiceChip(
    text: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) GoldContainer else SurfaceElevated)
            .border(
                width = 0.6.dp,
                color = if (active) GoldPrimary else BorderHairline,
                shape = RoundedCornerShape(4.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) GoldPrimary else TextSecondary
        )
    }
}
