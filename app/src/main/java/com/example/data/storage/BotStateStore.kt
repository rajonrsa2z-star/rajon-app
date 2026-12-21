package com.example.data.storage

import android.content.Context
import com.example.data.model.BotSettings
import com.example.data.model.ClosedTrade
import com.example.data.model.FuturesPosition
import com.example.data.model.PendingOrder
import com.example.data.model.SignalSide
import com.example.data.model.Timeframe
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-only SharedPreferences store for bot settings, timeframe preference,
 * paper wallet balance, open paper positions, pending orders, and trade history.
 * Note: API credentials are NEVER stored here — they use SecureCredentialStore.
 */
class BotStateStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): BotSettings {
        return BotSettings(
            tradeAmountUsd = prefs.getFloat(KEY_TRADE_AMOUNT, 10f).toDouble(),
            maxPositions = prefs.getInt(KEY_MAX_POS, 3).coerceAtLeast(1),
            leverage = prefs.getInt(KEY_LEVERAGE, 20),
            tpDollars = prefs.getFloat(KEY_TP_USD, 0.50f).toDouble(),
            slDollars = prefs.getFloat(KEY_SL_USD, 1.00f).toDouble(),
            // Auto Trade ALWAYS defaults to OFF on fresh install per user requirement
            autoTradeEnabled = prefs.getBoolean(KEY_AUTO_TRADE, false),
            minStrengthToTrade = prefs.getInt(KEY_MIN_STRENGTH, 80),
            useTestnet = prefs.getBoolean(KEY_TESTNET, false)
        )
    }

    fun saveSettings(settings: BotSettings) {
        prefs.edit()
            .putFloat(KEY_TRADE_AMOUNT, settings.tradeAmountUsd.toFloat())
            .putInt(KEY_MAX_POS, settings.maxPositions.coerceAtLeast(1))
            .putInt(KEY_LEVERAGE, settings.leverage)
            .putFloat(KEY_TP_USD, settings.tpDollars.toFloat())
            .putFloat(KEY_SL_USD, settings.slDollars.toFloat())
            .putBoolean(KEY_AUTO_TRADE, settings.autoTradeEnabled)
            .putInt(KEY_MIN_STRENGTH, settings.minStrengthToTrade)
            .putBoolean(KEY_TESTNET, settings.useTestnet)
            .apply()
    }

    fun loadTimeframe(): Timeframe {
        val name = prefs.getString(KEY_TIMEFRAME, Timeframe.M5.name)
        return Timeframe.entries.firstOrNull { it.name == name } ?: Timeframe.M5
    }

    fun saveTimeframe(tf: Timeframe) {
        prefs.edit().putString(KEY_TIMEFRAME, tf.name).apply()
    }

    fun loadPaperWalletBalance(): Double =
        prefs.getString(KEY_PAPER_WALLET, "1000.0")?.toDoubleOrNull() ?: 1000.0

    fun savePaperWalletBalance(balance: Double) {
        prefs.edit().putString(KEY_PAPER_WALLET, balance.toString()).apply()
    }

    fun loadPaperPositions(): List<FuturesPosition> {
        val raw = prefs.getString(KEY_PAPER_POSITIONS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                FuturesPosition(
                    id = o.getString("id"),
                    symbol = o.getString("symbol"),
                    side = SignalSide.valueOf(o.getString("side")),
                    entryPrice = o.getDouble("entryPrice"),
                    markPrice = o.getDouble("markPrice"),
                    quantity = o.getDouble("quantity"),
                    marginUsdt = o.getDouble("marginUsdt"),
                    leverage = o.getInt("leverage"),
                    tpDollars = o.optDouble("tpDollars", 0.50),
                    slDollars = o.optDouble("slDollars", 1.00),
                    unrealizedPnl = o.optDouble("unrealizedPnl", 0.0),
                    openedAtMs = o.getLong("openedAtMs"),
                    isLiveApi = false,
                    entryReason = o.optString("entryReason", "AUTO")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePaperPositions(positions: List<FuturesPosition>) {
        val arr = JSONArray()
        positions.filter { !it.isLiveApi }.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("symbol", p.symbol)
                    put("side", p.side.name)
                    put("entryPrice", p.entryPrice)
                    put("markPrice", p.markPrice)
                    put("quantity", p.quantity)
                    put("marginUsdt", p.marginUsdt)
                    put("leverage", p.leverage)
                    put("tpDollars", p.tpDollars)
                    put("slDollars", p.slDollars)
                    put("unrealizedPnl", p.unrealizedPnl)
                    put("openedAtMs", p.openedAtMs)
                    put("entryReason", p.entryReason)
                }
            )
        }
        prefs.edit().putString(KEY_PAPER_POSITIONS, arr.toString()).apply()
    }

    fun loadPaperOrders(): List<PendingOrder> {
        val raw = prefs.getString(KEY_PAPER_ORDERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                PendingOrder(
                    orderId = o.getString("orderId"),
                    symbol = o.getString("symbol"),
                    side = SignalSide.valueOf(o.getString("side")),
                    type = o.optString("type", "LIMIT"),
                    price = o.getDouble("price"),
                    quantity = o.getDouble("quantity"),
                    status = o.optString("status", "NEW"),
                    createdAtMs = o.getLong("createdAtMs"),
                    isLiveApi = false
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePaperOrders(orders: List<PendingOrder>) {
        val arr = JSONArray()
        orders.filter { !it.isLiveApi }.forEach { o ->
            arr.put(
                JSONObject().apply {
                    put("orderId", o.orderId)
                    put("symbol", o.symbol)
                    put("side", o.side.name)
                    put("type", o.type)
                    put("price", o.price)
                    put("quantity", o.quantity)
                    put("status", o.status)
                    put("createdAtMs", o.createdAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_PAPER_ORDERS, arr.toString()).apply()
    }

    fun loadClosedTrades(): List<ClosedTrade> {
        val raw = prefs.getString(KEY_CLOSED_TRADES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ClosedTrade(
                    id = o.getString("id"),
                    symbol = o.getString("symbol"),
                    side = SignalSide.valueOf(o.getString("side")),
                    entryPrice = o.getDouble("entryPrice"),
                    exitPrice = o.getDouble("exitPrice"),
                    marginUsdt = o.getDouble("marginUsdt"),
                    leverage = o.getInt("leverage"),
                    realizedPnl = o.getDouble("realizedPnl"),
                    exitReason = o.optString("exitReason", "MANUAL"),
                    closedAtMs = o.getLong("closedAtMs"),
                    isLiveApi = o.optBoolean("isLiveApi", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveClosedTrades(trades: List<ClosedTrade>) {
        val arr = JSONArray()
        trades.take(50).forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("symbol", t.symbol)
                    put("side", t.side.name)
                    put("entryPrice", t.entryPrice)
                    put("exitPrice", t.exitPrice)
                    put("marginUsdt", t.marginUsdt)
                    put("leverage", t.leverage)
                    put("realizedPnl", t.realizedPnl)
                    put("exitReason", t.exitReason)
                    put("closedAtMs", t.closedAtMs)
                    put("isLiveApi", t.isLiveApi)
                }
            )
        }
        prefs.edit().putString(KEY_CLOSED_TRADES, arr.toString()).apply()
    }

    fun loadBlockedSymbols(nowMs: Long = System.currentTimeMillis()): Map<String, Long> {
        val raw = prefs.getString(KEY_BLOCKED_SYMBOLS, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val result = HashMap<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val sym = keys.next()
                val until = obj.optLong(sym, 0L)
                if (until > nowMs) {
                    result[sym] = until
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveBlockedSymbols(map: Map<String, Long>, nowMs: Long = System.currentTimeMillis()) {
        val obj = JSONObject()
        for ((sym, until) in map) {
            if (until > nowMs) {
                obj.put(sym, until)
            }
        }
        prefs.edit().putString(KEY_BLOCKED_SYMBOLS, obj.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "rajon_bot_state"
        private const val KEY_TRADE_AMOUNT = "trade_amount_usd"
        private const val KEY_MAX_POS = "max_positions"
        private const val KEY_LEVERAGE = "leverage"
        private const val KEY_TP_USD = "tp_dollars_v2"
        private const val KEY_SL_USD = "sl_dollars_v2"
        private const val KEY_AUTO_TRADE = "auto_trade_enabled"
        private const val KEY_MIN_STRENGTH = "min_strength"
        private const val KEY_TESTNET = "use_testnet"
        private const val KEY_TIMEFRAME = "timeframe"
        private const val KEY_PAPER_WALLET = "paper_wallet_balance"
        private const val KEY_PAPER_POSITIONS = "paper_positions_json"
        private const val KEY_PAPER_ORDERS = "paper_orders_json"
        private const val KEY_CLOSED_TRADES = "closed_trades_json"
        private const val KEY_BLOCKED_SYMBOLS = "blocked_symbols_json"
    }
}
