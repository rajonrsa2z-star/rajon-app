package com.example.data.model

import androidx.compose.runtime.Immutable

enum class AppTab {
    SCAN, POS, SET
}

enum class Timeframe(val label: String, val binanceInterval: String, val bybitInterval: String) {
    M1("1m", "1m", "1"),
    M5("5m", "5m", "5"),
    M15("15m", "15m", "15"),
    H1("1h", "1h", "60"),
    H4("4h", "4h", "240"),
    D1("1D", "1d", "D")
}

enum class SignalSide {
    LONG, SHORT, NEUTRAL
}

enum class SortMode(val label: String) {
    ALL("ALL"),
    LONG_FIRST("LONG"),
    SHORT_FIRST("SHORT"),
    VOLUME("VOL"),
    STRENGTH("STR"),
    CHANGE("CHG%")
}

enum class FeedSource(val shortTag: String, val description: String) {
    BINANCE_FUTURES("BN-F", "Binance Futures Public"),
    BYBIT_PERP("BYB", "Bybit USDT Perp Fallback"),
    BINANCE_VISION("BN-V", "Binance Vision Mirror"),
    NONE("OFFLINE", "Market feed offline")
}

enum class TradingMode(val shortTag: String) {
    PAPER("PAPER"),
    LIVE("LIVE"),
    TESTNET("TEST")
}

@Immutable
data class Candle(
    val openTime: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val closeTime: Long = 0L
)

@Immutable
data class SymbolMeta(
    val symbol: String,
    val baseAsset: String,
    val quoteAsset: String,
    val stepSize: Double = 0.001,
    val tickSize: Double = 0.01,
    val quantityPrecision: Int = 3,
    val pricePrecision: Int = 4,
    val minQty: Double = 0.0,
    val minNotional: Double = 0.0,
    val stepSizeStr: String = "0.001",
    val tickSizeStr: String = "0.01",
    val hasExchangeFilters: Boolean = false,
    val marketStepSizeStr: String = "",
    val marketMinQty: Double = 0.0
) {
    /**
     * Stricter (larger) step size between LOT_SIZE and MARKET_LOT_SIZE so MARKET orders never exceed asset precision.
     */
    val effectiveStepSizeStr: String
        get() {
            val lot = stepSizeStr.toBigDecimalOrNull()?.takeIf { it > java.math.BigDecimal.ZERO }
            val mkt = marketStepSizeStr.toBigDecimalOrNull()?.takeIf { it > java.math.BigDecimal.ZERO }
            return when {
                lot != null && mkt != null -> if (mkt > lot) marketStepSizeStr else stepSizeStr
                mkt != null -> marketStepSizeStr
                else -> stepSizeStr
            }
        }

    val effectiveMinQty: Double
        get() = maxOf(minQty, marketMinQty)
}

@Immutable
data class TokenTicker(
    val symbol: String,
    val baseAsset: String,
    val lastPrice: Double,
    val priceChangePercent: Double,
    val quoteVolume24h: Double,
    val high24h: Double,
    val low24h: Double,
    val updatedAtMs: Long
)

@Immutable
data class GateCheck(
    val name: String,
    val passed: Boolean,
    val detail: String
)

@Immutable
data class TokenAnalysis(
    val symbol: String,
    val timeframe: Timeframe,
    val rsi: Double,
    val rsiDelta: Double,
    val rsiHistory: List<Float>,
    val priceHistory: List<Float>,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val macdPrevHistogram: Double,
    val ema9: Double,
    val ema21: Double,
    val ema50: Double,
    val emaTrend: SignalSide,
    val vwap: Double = 0.0,
    val vwapBias: SignalSide = SignalSide.NEUTRAL,
    val volumeRatio: Double,
    val volumeRising: Boolean,
    val rangePositionPct: Double,
    val hasPullback: Boolean,
    val candleConfirmed: Boolean,
    val signalSide: SignalSide,
    val strength: Int,
    val isEntryReady: Boolean,
    val statusCode: String,
    val gates: List<GateCheck>,
    val analyzedAtMs: Long,
    val rsiBias: SignalSide = SignalSide.NEUTRAL,
    val macdBias: SignalSide = SignalSide.NEUTRAL,
    val lastCandleBullish: Boolean = true,
    val move15mPct: Double = 0.0,
    val has15mResolution: Boolean = false,
    val votesCount: Int = 0
)

@Immutable
data class TokenRowItem(
    val symbol: String,
    val baseAsset: String,
    val price: Double,
    val changePercent24h: Double,
    val quoteVolume24h: Double,
    val volumeBarFraction: Float,
    val analysis: TokenAnalysis?,
    val openPositionSide: SignalSide? = null,
    val openPositionPnl: Double? = null
)

@Immutable
data class FuturesPosition(
    val id: String,
    val symbol: String,
    val side: SignalSide,
    val entryPrice: Double,
    val markPrice: Double,
    val quantity: Double,
    val marginUsdt: Double,
    val leverage: Int,
    val tpDollars: Double,
    val slDollars: Double,
    val unrealizedPnl: Double,
    val openedAtMs: Long,
    val isLiveApi: Boolean,
    val entryReason: String = "AUTO"
) {
    val notionalUsdt: Double get() = marginUsdt * leverage
    val roePercent: Double get() = if (marginUsdt > 0.0) (unrealizedPnl / marginUsdt) * 100.0 else 0.0
}

@Immutable
data class PendingOrder(
    val orderId: String,
    val symbol: String,
    val side: SignalSide,
    val type: String,
    val price: Double,
    val quantity: Double,
    val status: String,
    val createdAtMs: Long,
    val isLiveApi: Boolean
)

@Immutable
data class ClosedTrade(
    val id: String,
    val symbol: String,
    val side: SignalSide,
    val entryPrice: Double,
    val exitPrice: Double,
    val marginUsdt: Double,
    val leverage: Int,
    val realizedPnl: Double,
    val exitReason: String,
    val closedAtMs: Long,
    val isLiveApi: Boolean
)

@Immutable
data class BotSettings(
    val tradeAmountUsd: Double = 10.0,
    val maxPositions: Int = 3,
    val leverage: Int = 20,
    val tpDollars: Double = 0.50,
    val slDollars: Double = 1.00,
    val autoTradeEnabled: Boolean = false,
    val minStrengthToTrade: Int = 80,
    val useTestnet: Boolean = false
)

@Immutable
data class WalletSnapshot(
    val availableUsdt: Double = 1000.0,
    val marginUsedUsdt: Double = 0.0,
    val totalFuturesBalanceUsdt: Double = 1000.0,
    val totalUnrealizedPnl: Double = 0.0,
    val realizedPnlSession: Double = 0.0
)

@Immutable
data class BotLogEntry(
    val id: Long,
    val timeLabel: String,
    val tag: String,
    val message: String,
    val level: String = "INFO" // INFO, LONG, SHORT, WARN, PANIC
)

@Immutable
data class PanicResult(
    val ordersCanceled: Int,
    val positionsClosed: Int,
    val errors: List<String>,
    val timestampMs: Long
)

@Immutable
data class ApiConnectionState(
    val hasKeysSaved: Boolean = false,
    val maskedKey: String = "",
    val isTesting: Boolean = false,
    val isConnected: Boolean = false,
    val statusMessage: String = "Local Paper Mode (public live prices)"
)
