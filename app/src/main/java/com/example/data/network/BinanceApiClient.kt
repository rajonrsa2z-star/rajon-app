package com.example.data.network

import com.example.data.model.Candle
import com.example.data.model.FeedSource
import com.example.data.model.FuturesPosition
import com.example.data.model.PendingOrder
import com.example.data.model.SignalSide
import com.example.data.model.SymbolMeta
import com.example.data.model.Timeframe
import com.example.data.model.TokenTicker
import com.example.data.model.WalletSnapshot
import com.example.data.security.BinanceCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import android.util.Log
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max

data class MarketSnapshotResult(
    val tickers: List<TokenTicker>,
    val symbolMeta: Map<String, SymbolMeta>,
    val source: FeedSource
)

data class AccountSyncResult(
    val wallet: WalletSnapshot,
    val positions: List<FuturesPosition>,
    val openOrders: List<PendingOrder>
)

data class OrderExecutionResult(
    val success: Boolean,
    val orderId: String = "",
    val avgPrice: Double = 0.0,
    val executedQty: Double = 0.0,
    val errorMessage: String? = null,
    val skipped: Boolean = false
)

data class LivePricesResult(
    val targetPrices: Map<String, Double>,
    val allPrices: Map<String, Double>,
    val source: FeedSource,
    val missingSymbols: List<String>
)

/**
 * Handles all public market data (with automatic VPN-free fallback chain)
 * and HMAC-SHA256 signed Binance USDT-M Futures private API requests.
 */
class BinanceApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .writeTimeout(9, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // Fast client for 1-second live price polling so blocked mirrors fail over quickly
    private val priceClient: OkHttpClient = client.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    @Volatile
    private var activeSource: FeedSource = FeedSource.NONE

    @Volatile
    private var cachedMeta: Map<String, SymbolMeta> = emptyMap()

    // Dedicated cache for real Binance Futures exchangeInfo filters (never overwritten by Bybit/Vision fallbacks)
    private val exchangeInfoLock = Any()
    @Volatile
    private var futuresFiltersLive: Map<String, SymbolMeta> = emptyMap()
    @Volatile
    private var futuresFiltersLiveAtMs: Long = 0L
    @Volatile
    private var futuresFiltersTestnet: Map<String, SymbolMeta> = emptyMap()
    @Volatile
    private var futuresFiltersTestnetAtMs: Long = 0L

    @Volatile
    private var binanceTimeOffsetMs: Long = 0L

    @Volatile
    private var lastTimeSyncMs: Long = 0L

    fun currentFeedSource(): FeedSource = activeSource

    /**
     * Fetches ALL active USDT-M Perpetual Futures symbols + live 24h tickers.
     * Automatic fallback chain ensures tokens load even where fapi.binance.com is geo-blocked:
     *   1) Binance Futures Public (fapi.binance.com)
     *   2) Bybit USDT Linear Perps Public (api.bybit.com)
     *   3) Binance Vision Public Mirror (data-api.binance.vision)
     */
    suspend fun fetchAllMarketTickers(): MarketSnapshotResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()

        // 1. Try official Binance Futures public endpoint first
        try {
            val meta = getOrFetchFuturesFilters(useTestnet = false)

            val tickerJson = getString("$BINANCE_FAPI_URL/fapi/v1/ticker/24hr")
            val arr = JSONArray(tickerJson)
            val result = ArrayList<TokenTicker>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val symbol = obj.optString("symbol")
                if (!symbol.endsWith("USDT")) continue
                if (meta.isNotEmpty() && !meta.containsKey(symbol)) continue
                val last = obj.optString("lastPrice").toDoubleOrNull() ?: continue
                if (last <= 0.0) continue
                val base = meta[symbol]?.baseAsset ?: symbol.removeSuffix("USDT")
                result.add(
                    TokenTicker(
                        symbol = symbol,
                        baseAsset = base,
                        lastPrice = last,
                        priceChangePercent = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0,
                        quoteVolume24h = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0,
                        high24h = obj.optString("highPrice").toDoubleOrNull() ?: last,
                        low24h = obj.optString("lowPrice").toDoubleOrNull() ?: last,
                        updatedAtMs = now
                    )
                )
            }
            if (result.isNotEmpty()) {
                activeSource = FeedSource.BINANCE_FUTURES
                cachedMeta = meta
                return@withContext MarketSnapshotResult(result, meta, FeedSource.BINANCE_FUTURES)
            }
        } catch (_: Exception) {
            // Fall through to next public mirror
        }

        // 2. Fallback: Bybit Linear USDT Perpetuals (widely accessible without VPN)
        try {
            val body = getString("$BYBIT_PUBLIC_URL/v5/market/tickers?category=linear")
            val root = JSONObject(body)
            val list = root.getJSONObject("result").getJSONArray("list")
            val result = ArrayList<TokenTicker>(list.length())
            val metaMap = HashMap<String, SymbolMeta>(list.length())
            for (i in 0 until list.length()) {
                val obj = list.getJSONObject(i)
                val symbol = obj.optString("symbol")
                if (!symbol.endsWith("USDT")) continue
                val last = obj.optString("lastPrice").toDoubleOrNull() ?: continue
                if (last <= 0.0) continue
                val base = symbol.removeSuffix("USDT")
                val pct24 = (obj.optString("price24hPcnt").toDoubleOrNull() ?: 0.0) * 100.0
                val turnover = obj.optString("turnover24h").toDoubleOrNull() ?: 0.0
                result.add(
                    TokenTicker(
                        symbol = symbol,
                        baseAsset = base,
                        lastPrice = last,
                        priceChangePercent = pct24,
                        quoteVolume24h = turnover,
                        high24h = obj.optString("highPrice24h").toDoubleOrNull() ?: last,
                        low24h = obj.optString("lowPrice24h").toDoubleOrNull() ?: last,
                        updatedAtMs = now
                    )
                )
                metaMap[symbol] = SymbolMeta(symbol, base, "USDT")
            }
            if (result.isNotEmpty()) {
                activeSource = FeedSource.BYBIT_PERP
                cachedMeta = metaMap
                return@withContext MarketSnapshotResult(result, metaMap, FeedSource.BYBIT_PERP)
            }
        } catch (_: Exception) {
            // Fall through to Binance Vision public mirror
        }

        // 3. Fallback: Binance official un-geoblocked public market data mirror
        try {
            val body = getString("$BINANCE_VISION_URL/api/v3/ticker/24hr")
            val arr = JSONArray(body)
            val result = ArrayList<TokenTicker>(arr.length())
            val metaMap = HashMap<String, SymbolMeta>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val symbol = obj.optString("symbol")
                if (!symbol.endsWith("USDT")) continue
                // Skip leveraged spot tokens to keep list clean like futures
                if (symbol.endsWith("UPUSDT") || symbol.endsWith("DOWNUSDT") ||
                    symbol.endsWith("BULLUSDT") || symbol.endsWith("BEARUSDT")
                ) continue
                val last = obj.optString("lastPrice").toDoubleOrNull() ?: continue
                if (last <= 0.0) continue
                val vol = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0
                if (vol <= 0.0) continue
                val base = symbol.removeSuffix("USDT")
                result.add(
                    TokenTicker(
                        symbol = symbol,
                        baseAsset = base,
                        lastPrice = last,
                        priceChangePercent = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0,
                        quoteVolume24h = vol,
                        high24h = obj.optString("highPrice").toDoubleOrNull() ?: last,
                        low24h = obj.optString("lowPrice").toDoubleOrNull() ?: last,
                        updatedAtMs = now
                    )
                )
                metaMap[symbol] = SymbolMeta(symbol, base, "USDT")
            }
            if (result.isNotEmpty()) {
                activeSource = FeedSource.BINANCE_VISION
                cachedMeta = metaMap
                return@withContext MarketSnapshotResult(result, metaMap, FeedSource.BINANCE_VISION)
            }
            activeSource = FeedSource.NONE
            throw IllegalStateException("Empty market response")
        } catch (e: Exception) {
            activeSource = FeedSource.NONE
            throw e
        }
    }

    /**
     * Lightweight 1-second live price fetch for ALL open-position symbols (no API key needed).
     * 1) Binance Futures public /fapi/v1/ticker/price (tiny JSON, returns all futures pairs)
     * 2) Binance Vision public /api/v3/ticker/price (fallback for missing symbols or if FAPI blocked)
     * 3) Bybit public linear ticker (per-symbol fallback for any still-missing futures pair)
     * Throws a descriptive Exception only if no live prices could be retrieved at all.
     */
    suspend fun fetchLiveTickerPrices(targetSymbols: Collection<String>): LivePricesResult =
        withContext(Dispatchers.IO) {
            val targets = targetSymbols
                .map { it.uppercase().filter { ch -> ch.isLetterOrDigit() } }
                .filter { it.isNotEmpty() }
                .toSet()

            val allPrices = HashMap<String, Double>()
            val targetPrices = HashMap<String, Double>()
            val errors = ArrayList<String>(3)
            var usedSource = FeedSource.NONE

            // 1. Official Binance Futures lightweight public ticker price endpoint (no API key needed)
            try {
                val body = getPriceString("$BINANCE_FAPI_URL/fapi/v1/ticker/price")
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val sym = obj.optString("symbol")
                    if (!sym.endsWith("USDT")) continue
                    val price = obj.optString("price").toDoubleOrNull() ?: continue
                    if (price <= 0.0) continue
                    allPrices[sym] = price
                    if (sym in targets) {
                        targetPrices[sym] = price
                    }
                }
                if (allPrices.isNotEmpty()) {
                    usedSource = FeedSource.BINANCE_FUTURES
                    activeSource = FeedSource.BINANCE_FUTURES
                }
            } catch (e: Exception) {
                errors.add("FAPI:${e.message?.take(36) ?: "err"}")
            }

            // 2. Fallback: Binance Vision public ticker price endpoint (for missing targets or if FAPI failed)
            val missingAfterFapi = targets.filterNot { targetPrices.containsKey(it) }
            if (allPrices.isEmpty() || missingAfterFapi.isNotEmpty()) {
                try {
                    if (allPrices.isNotEmpty() && missingAfterFapi.size <= 3) {
                        for (sym in missingAfterFapi) {
                            try {
                                val body = getPriceString("$BINANCE_VISION_URL/api/v3/ticker/price?symbol=$sym")
                                val obj = JSONObject(body)
                                val price = obj.optString("price").toDoubleOrNull() ?: continue
                                if (price > 0.0) {
                                    allPrices.putIfAbsent(sym, price)
                                    targetPrices[sym] = price
                                    if (usedSource == FeedSource.NONE) usedSource = FeedSource.BINANCE_VISION
                                }
                            } catch (_: Exception) {
                                // Try Bybit below for this symbol
                            }
                        }
                    } else {
                        val body = getPriceString("$BINANCE_VISION_URL/api/v3/ticker/price")
                        val arr = JSONArray(body)
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val sym = obj.optString("symbol")
                            if (!sym.endsWith("USDT")) continue
                            val price = obj.optString("price").toDoubleOrNull() ?: continue
                            if (price <= 0.0) continue
                            if (!allPrices.containsKey(sym)) {
                                allPrices[sym] = price
                            }
                            if (sym in targets && !targetPrices.containsKey(sym)) {
                                targetPrices[sym] = price
                            }
                        }
                        if (usedSource == FeedSource.NONE && allPrices.isNotEmpty()) {
                            usedSource = FeedSource.BINANCE_VISION
                            activeSource = FeedSource.BINANCE_VISION
                        }
                    }
                } catch (e: Exception) {
                    errors.add("Vision:${e.message?.take(36) ?: "err"}")
                }
            }

            // 3. Fallback: Bybit public linear ticker for any still-missing open-position symbols
            val missingAfterVision = targets.filterNot { targetPrices.containsKey(it) }
            if (missingAfterVision.isNotEmpty()) {
                var bybitErr: String? = null
                for (sym in missingAfterVision) {
                    try {
                        val body = getPriceString("$BYBIT_PUBLIC_URL/v5/market/tickers?category=linear&symbol=$sym")
                        val list = JSONObject(body).getJSONObject("result").getJSONArray("list")
                        if (list.length() > 0) {
                            val price = list.getJSONObject(0).optString("lastPrice").toDoubleOrNull()
                            if (price != null && price > 0.0) {
                                allPrices.putIfAbsent(sym, price)
                                targetPrices[sym] = price
                                if (usedSource == FeedSource.NONE) usedSource = FeedSource.BYBIT_PERP
                            }
                        }
                    } catch (e: Exception) {
                        bybitErr = e.message?.take(36) ?: "err"
                    }
                }
                if (bybitErr != null) {
                    errors.add("Bybit:$bybitErr")
                }
            }

            // If we have NO open positions and no prices, or if open positions exist and NONE updated -> fail loudly
            val finalMissing = targets.filterNot { targetPrices.containsKey(it) }
            if (allPrices.isEmpty() || (targets.isNotEmpty() && targetPrices.isEmpty())) {
                activeSource = FeedSource.NONE
                val reason = if (errors.isNotEmpty()) errors.joinToString(" | ") else "No live prices returned"
                throw IllegalStateException(reason)
            }

            LivePricesResult(
                targetPrices = targetPrices,
                allPrices = allPrices,
                source = usedSource,
                missingSymbols = finalMissing
            )
        }

    /**
     * Fetches OHLCV klines matching the active public market data feed.
     */
    suspend fun fetchKlines(
        symbol: String,
        timeframe: Timeframe,
        limit: Int = 65
    ): List<Candle> = withContext(Dispatchers.IO) {
        val safeSymbol = symbol.uppercase().filter { it.isLetterOrDigit() }
        if (safeSymbol.isEmpty()) return@withContext emptyList()

        val source = activeSource
        return@withContext when (source) {
            FeedSource.BINANCE_FUTURES -> fetchBinanceKlines(
                "$BINANCE_FAPI_URL/fapi/v1/klines?symbol=$safeSymbol&interval=${timeframe.binanceInterval}&limit=$limit"
            )
            FeedSource.BYBIT_PERP -> fetchBybitKlines(safeSymbol, timeframe, limit)
            FeedSource.BINANCE_VISION -> fetchBinanceKlines(
                "$BINANCE_VISION_URL/api/v3/klines?symbol=$safeSymbol&interval=${timeframe.binanceInterval}&limit=$limit"
            )
            FeedSource.NONE -> emptyList()
        }
    }

    private fun getOrFetchFuturesFilters(useTestnet: Boolean, requiredSymbol: String? = null): Map<String, SymbolMeta> {
        val now = System.currentTimeMillis()
        val existing = if (useTestnet) futuresFiltersTestnet else futuresFiltersLive
        val lastAt = if (useTestnet) futuresFiltersTestnetAtMs else futuresFiltersLiveAtMs
        val isFresh = existing.isNotEmpty() && (now - lastAt) < EXCHANGE_INFO_CACHE_MS
        if (isFresh && (requiredSymbol == null || existing.containsKey(requiredSymbol))) {
            return existing
        }
        return synchronized(exchangeInfoLock) {
            val recheckNow = System.currentTimeMillis()
            val cur = if (useTestnet) futuresFiltersTestnet else futuresFiltersLive
            val curAt = if (useTestnet) futuresFiltersTestnetAtMs else futuresFiltersLiveAtMs
            val curFresh = cur.isNotEmpty() && (recheckNow - curAt) < EXCHANGE_INFO_CACHE_MS
            if (curFresh && (requiredSymbol == null || cur.containsKey(requiredSymbol))) {
                return@synchronized cur
            }
            val url = if (useTestnet) BINANCE_TESTNET_URL else BINANCE_FAPI_URL
            val fetched = fetchBinanceFuturesExchangeInfo(url)
            if (fetched.isNotEmpty()) {
                if (useTestnet) {
                    futuresFiltersTestnet = fetched
                    futuresFiltersTestnetAtMs = recheckNow
                } else {
                    futuresFiltersLive = fetched
                    futuresFiltersLiveAtMs = recheckNow
                    cachedMeta = fetched
                }
                fetched
            } else {
                cur
            }
        }
    }

    private fun fetchBinanceFuturesExchangeInfo(baseUrl: String = BINANCE_FAPI_URL): Map<String, SymbolMeta> {
        val json = getString("$baseUrl/fapi/v1/exchangeInfo")
        val symbols = JSONObject(json).getJSONArray("symbols")
        val map = HashMap<String, SymbolMeta>(symbols.length())
        for (i in 0 until symbols.length()) {
            val s = symbols.getJSONObject(i)
            val status = s.optString("status")
            val contractType = s.optString("contractType")
            val quote = s.optString("quoteAsset")
            if (status != "TRADING" || quote != "USDT") continue
            if (contractType.isNotEmpty() && contractType != "PERPETUAL") continue

            val sym = s.optString("symbol")
            val base = s.optString("baseAsset", sym.removeSuffix("USDT"))
            val qtyPrec = s.optInt("quantityPrecision", 0)
            val pricePrec = s.optInt("pricePrecision", 4)
            var stepSizeStr = "1"
            var marketStepSizeStr = ""
            var tickSizeStr = "0.0001"
            var minQty = 0.0
            var marketMinQty = 0.0
            var minNotional = 0.0
            val filters = s.optJSONArray("filters")
            if (filters != null) {
                for (f in 0 until filters.length()) {
                    val fo = filters.getJSONObject(f)
                    when (fo.optString("filterType")) {
                        "LOT_SIZE" -> {
                            fo.optString("stepSize").takeIf { it.isNotBlank() }?.let { stepSizeStr = it }
                            minQty = fo.optString("minQty").toDoubleOrNull() ?: minQty
                        }
                        "MARKET_LOT_SIZE" -> {
                            fo.optString("stepSize").takeIf { it.isNotBlank() }?.let { marketStepSizeStr = it }
                            marketMinQty = fo.optString("minQty").toDoubleOrNull() ?: marketMinQty
                        }
                        "PRICE_FILTER" -> {
                            fo.optString("tickSize").takeIf { it.isNotBlank() }?.let { tickSizeStr = it }
                        }
                        "MIN_NOTIONAL" -> {
                            minNotional = fo.optString("notional").toDoubleOrNull()
                                ?: fo.optString("minNotional").toDoubleOrNull()
                                ?: minNotional
                        }
                    }
                }
            }
            val stepSize = stepSizeStr.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
            val tickSize = tickSizeStr.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0001
            map[sym] = SymbolMeta(
                symbol = sym,
                baseAsset = base,
                quoteAsset = quote,
                stepSize = stepSize,
                tickSize = tickSize,
                quantityPrecision = qtyPrec,
                pricePrecision = pricePrec,
                minQty = minQty,
                minNotional = minNotional,
                stepSizeStr = stepSizeStr,
                tickSizeStr = tickSizeStr,
                hasExchangeFilters = true,
                marketStepSizeStr = marketStepSizeStr,
                marketMinQty = marketMinQty
            )
        }
        return map
    }

    private fun fetchBinanceKlines(url: String): List<Candle> {
        val body = getString(url)
        val arr = JSONArray(body)
        val candles = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val row = arr.getJSONArray(i)
            candles.add(
                Candle(
                    openTime = row.getLong(0),
                    open = row.getString(1).toDoubleOrNull() ?: 0.0,
                    high = row.getString(2).toDoubleOrNull() ?: 0.0,
                    low = row.getString(3).toDoubleOrNull() ?: 0.0,
                    close = row.getString(4).toDoubleOrNull() ?: 0.0,
                    volume = row.getString(5).toDoubleOrNull() ?: 0.0,
                    closeTime = row.optLong(6, 0L)
                )
            )
        }
        return candles
    }

    private fun fetchBybitKlines(symbol: String, timeframe: Timeframe, limit: Int): List<Candle> {
        val url = "$BYBIT_PUBLIC_URL/v5/market/kline?category=linear&symbol=$symbol&interval=${timeframe.bybitInterval}&limit=$limit"
        val body = getString(url)
        val list = JSONObject(body).getJSONObject("result").getJSONArray("list")
        val candles = ArrayList<Candle>(list.length())
        // Bybit returns newest-first -> reverse to oldest-first
        for (i in list.length() - 1 downTo 0) {
            val row = list.getJSONArray(i)
            val openTime = row.getString(0).toLongOrNull() ?: 0L
            candles.add(
                Candle(
                    openTime = openTime,
                    open = row.getString(1).toDoubleOrNull() ?: 0.0,
                    high = row.getString(2).toDoubleOrNull() ?: 0.0,
                    low = row.getString(3).toDoubleOrNull() ?: 0.0,
                    close = row.getString(4).toDoubleOrNull() ?: 0.0,
                    volume = row.getString(5).toDoubleOrNull() ?: 0.0,
                    closeTime = openTime
                )
            )
        }
        return candles
    }

    // ==================== SIGNED BINANCE FUTURES PRIVATE API ====================

    private fun baseUrl(creds: BinanceCredentials): String =
        if (creds.useTestnet) BINANCE_TESTNET_URL else BINANCE_FAPI_URL

    private fun syncServerTimeIfNeeded(creds: BinanceCredentials) {
        val now = System.currentTimeMillis()
        if (now - lastTimeSyncMs < 60_000L && lastTimeSyncMs != 0L) return
        try {
            val json = getString("${baseUrl(creds)}/fapi/v1/time")
            val serverTime = JSONObject(json).getLong("serverTime")
            binanceTimeOffsetMs = serverTime - System.currentTimeMillis()
            lastTimeSyncMs = now
        } catch (_: Exception) {
            // Keep existing offset
        }
    }

    private fun signedTimestamp(): Long = System.currentTimeMillis() + binanceTimeOffsetMs

    suspend fun fetchLiveAccount(
        creds: BinanceCredentials,
        tpDollarsDefault: Double,
        slDollarsDefault: Double
    ): AccountSyncResult = withContext(Dispatchers.IO) {
        syncServerTimeIfNeeded(creds)
        val base = baseUrl(creds)

        val accountBody = signedRequest(creds, "GET", "$base/fapi/v2/account", emptyList())
        val acct = JSONObject(accountBody)
        val avail = acct.optString("availableBalance").toDoubleOrNull() ?: 0.0
        val totalMargin = acct.optString("totalMarginBalance").toDoubleOrNull() ?: 0.0
        val initialMargin = acct.optString("totalInitialMargin").toDoubleOrNull() ?: 0.0
        val unrealPnl = acct.optString("totalUnrealizedProfit").toDoubleOrNull() ?: 0.0

        val posBody = signedRequest(creds, "GET", "$base/fapi/v2/positionRisk", emptyList())
        val posArr = JSONArray(posBody)
        val positions = ArrayList<FuturesPosition>()
        for (i in 0 until posArr.length()) {
            val p = posArr.getJSONObject(i)
            val amt = p.optString("positionAmt").toDoubleOrNull() ?: 0.0
            if (amt == 0.0) continue
            val symbol = p.optString("symbol")
            val entry = p.optString("entryPrice").toDoubleOrNull() ?: 0.0
            val mark = p.optString("markPrice").toDoubleOrNull() ?: entry
            val lev = p.optString("leverage").toIntOrNull() ?: 10
            val pnl = p.optString("unRealizedProfit").toDoubleOrNull() ?: 0.0
            val isolatedMargin = p.optString("isolatedMargin").toDoubleOrNull() ?: 0.0
            val computedMargin = if (isolatedMargin > 0.0) isolatedMargin
            else kotlin.math.abs(amt * entry) / max(1, lev)
            val side = if (amt > 0) SignalSide.LONG else SignalSide.SHORT
            positions.add(
                FuturesPosition(
                    id = "LIVE_${symbol}_${side.name}",
                    symbol = symbol,
                    side = side,
                    entryPrice = entry,
                    markPrice = mark,
                    quantity = kotlin.math.abs(amt),
                    marginUsdt = computedMargin,
                    leverage = lev,
                    tpDollars = tpDollarsDefault,
                    slDollars = slDollarsDefault,
                    unrealizedPnl = pnl,
                    openedAtMs = p.optLong("updateTime", System.currentTimeMillis()),
                    isLiveApi = true,
                    entryReason = "BINANCE"
                )
            )
        }

        val ordersBody = signedRequest(creds, "GET", "$base/fapi/v1/openOrders", emptyList())
        val ordArr = JSONArray(ordersBody)
        val orders = ArrayList<PendingOrder>(ordArr.length())
        for (i in 0 until ordArr.length()) {
            val o = ordArr.getJSONObject(i)
            val sideStr = o.optString("side")
            orders.add(
                PendingOrder(
                    orderId = o.optLong("orderId").toString(),
                    symbol = o.optString("symbol"),
                    side = if (sideStr == "BUY") SignalSide.LONG else SignalSide.SHORT,
                    type = o.optString("type", "LIMIT"),
                    price = o.optString("price").toDoubleOrNull() ?: 0.0,
                    quantity = o.optString("origQty").toDoubleOrNull() ?: 0.0,
                    status = o.optString("status", "NEW"),
                    createdAtMs = o.optLong("time", System.currentTimeMillis()),
                    isLiveApi = true
                )
            )
        }

        AccountSyncResult(
            wallet = WalletSnapshot(
                availableUsdt = avail,
                marginUsedUsdt = initialMargin,
                totalFuturesBalanceUsdt = totalMargin,
                totalUnrealizedPnl = unrealPnl
            ),
            positions = positions,
            openOrders = orders
        )
    }

    suspend fun setLeverage(creds: BinanceCredentials, symbol: String, leverage: Int) =
        withContext(Dispatchers.IO) {
            syncServerTimeIfNeeded(creds)
            signedRequest(
                creds = creds,
                method = "POST",
                url = "${baseUrl(creds)}/fapi/v1/leverage",
                params = listOf("symbol" to symbol, "leverage" to leverage.toString())
            )
        }

    suspend fun placeMarketOrder(
        creds: BinanceCredentials,
        symbol: String,
        side: SignalSide,
        marginUsdt: Double,
        leverage: Int,
        markPrice: Double
    ): OrderExecutionResult = withContext(Dispatchers.IO) {
        var diag = ""
        try {
            syncServerTimeIfNeeded(creds)
            if (markPrice <= 0.0) {
                return@withContext OrderExecutionResult(false, errorMessage = "Invalid mark price", skipped = true)
            }
            // 1. Always load/read cached real Binance Futures exchangeInfo filters first
            val filtersMap = try {
                getOrFetchFuturesFilters(creds.useTestnet, requiredSymbol = symbol)
            } catch (e: Exception) {
                return@withContext OrderExecutionResult(
                    success = false,
                    errorMessage = "Could not load $symbol rules from Binance: ${e.message ?: "network error"}"
                )
            }
            val meta = filtersMap[symbol]
                ?: return@withContext OrderExecutionResult(
                    success = false,
                    skipped = true,
                    errorMessage = "Skipped $symbol: not listed on Binance Futures exchangeInfo"
                )

            // 2. Round price to tickSize & compute quantity via exact BigDecimal rounded DOWN to effective stepSize & quantityPrecision
            val roundedPriceStr = formatPriceToTick(markPrice, meta)
            val roundedPriceBd = roundedPriceStr.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val roundedPrice = roundedPriceBd.toDouble()
            if (roundedPriceBd.compareTo(BigDecimal.ZERO) <= 0) {
                return@withContext OrderExecutionResult(false, errorMessage = "Skipped $symbol: invalid tick price", skipped = true)
            }

            val rawQtyBd = BigDecimal.valueOf(marginUsdt)
                .multiply(BigDecimal.valueOf(leverage.toLong()))
                .divide(roundedPriceBd, 12, RoundingMode.DOWN)
            val formattedQty = formatQuantityToStepBdStatic(rawQtyBd, meta)
            val roundedQtyBd = formattedQty.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val roundedQty = roundedQtyBd.toDouble()
            val effectiveMinQty = meta.effectiveMinQty

            diag = buildFilterDiag(
                sentQty = formattedQty,
                rawQty = rawQtyBd.stripTrailingZeros().toPlainString(),
                sentPrice = roundedPriceStr,
                meta = meta
            )

            // 3. Enforce LOT_SIZE / MARKET_LOT_SIZE minQty and MIN_NOTIONAL before sending any order
            if (roundedQty <= 0.0 || (effectiveMinQty > 0.0 && roundedQty < effectiveMinQty)) {
                val msg = "Skipped $symbol: qty $formattedQty < minQty ${formatPlain(effectiveMinQty)} | $diag"
                safeLogWarn(msg)
                return@withContext OrderExecutionResult(
                    success = false,
                    skipped = true,
                    errorMessage = msg
                )
            }
            val notional = roundedQty * roundedPrice
            if (meta.minNotional > 0.0 && notional < meta.minNotional) {
                val msg = String.format(
                    Locale.US,
                    "Skipped %s: value $%.2f < min $%.2f | %s",
                    symbol, notional, meta.minNotional, diag
                )
                safeLogWarn(msg)
                return@withContext OrderExecutionResult(
                    success = false,
                    skipped = true,
                    errorMessage = msg
                )
            }

            setLeverage(creds, symbol, leverage)
            val apiSide = if (side == SignalSide.LONG) "BUY" else "SELL"
            val resp = signedRequest(
                creds = creds,
                method = "POST",
                url = "${baseUrl(creds)}/fapi/v1/order",
                params = listOf(
                    "symbol" to symbol,
                    "side" to apiSide,
                    "type" to "MARKET",
                    "quantity" to formattedQty,
                    "newOrderRespType" to "RESULT"
                )
            )
            val obj = JSONObject(resp)
            OrderExecutionResult(
                success = true,
                orderId = obj.optLong("orderId").toString(),
                avgPrice = obj.optString("avgPrice").toDoubleOrNull()?.takeIf { it > 0 } ?: roundedPrice,
                executedQty = obj.optString("executedQty").toDoubleOrNull() ?: roundedQty
            )
        } catch (e: Exception) {
            val baseMsg = e.message ?: "Order failed"
            val fullMsg = if (diag.isNotEmpty()) "$baseMsg | $diag" else baseMsg
            safeLogWarn("Order failed $symbol: $fullMsg")
            OrderExecutionResult(false, errorMessage = fullMsg)
        }
    }

    suspend fun closePositionMarket(
        creds: BinanceCredentials,
        position: FuturesPosition
    ): OrderExecutionResult = withContext(Dispatchers.IO) {
        var diag = ""
        try {
            syncServerTimeIfNeeded(creds)
            val closeSide = if (position.side == SignalSide.LONG) "SELL" else "BUY"
            val meta = try {
                getOrFetchFuturesFilters(creds.useTestnet, requiredSymbol = position.symbol)[position.symbol]
            } catch (_: Exception) {
                cachedMeta[position.symbol]
            }
            val rawQtyBd = BigDecimal.valueOf(position.quantity)
            val formattedQty = formatQuantityToStepBdStatic(rawQtyBd, meta)
            val roundedQty = formattedQty.toDoubleOrNull() ?: 0.0
            if (meta != null) {
                diag = buildFilterDiag(
                    sentQty = formattedQty,
                    rawQty = rawQtyBd.stripTrailingZeros().toPlainString(),
                    sentPrice = formatPriceToTick(position.markPrice, meta),
                    meta = meta
                )
            }
            if (roundedQty <= 0.0) {
                return@withContext OrderExecutionResult(
                    success = false,
                    skipped = true,
                    errorMessage = "Skipped close ${position.symbol}: rounded qty is 0" +
                        if (diag.isNotEmpty()) " | $diag" else ""
                )
            }
            val resp = signedRequest(
                creds = creds,
                method = "POST",
                url = "${baseUrl(creds)}/fapi/v1/order",
                params = listOf(
                    "symbol" to position.symbol,
                    "side" to closeSide,
                    "type" to "MARKET",
                    "quantity" to formattedQty,
                    "reduceOnly" to "true",
                    "newOrderRespType" to "RESULT"
                )
            )
            val obj = JSONObject(resp)
            OrderExecutionResult(
                success = true,
                orderId = obj.optLong("orderId").toString(),
                avgPrice = obj.optString("avgPrice").toDoubleOrNull()?.takeIf { it > 0 } ?: position.markPrice,
                executedQty = obj.optString("executedQty").toDoubleOrNull() ?: roundedQty
            )
        } catch (e: Exception) {
            val baseMsg = e.message ?: "Close failed"
            val fullMsg = if (diag.isNotEmpty()) "$baseMsg | $diag" else baseMsg
            safeLogWarn("Close failed ${position.symbol}: $fullMsg")
            OrderExecutionResult(false, errorMessage = fullMsg)
        }
    }

    suspend fun cancelAllOpenOrdersForSymbol(
        creds: BinanceCredentials,
        symbol: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            syncServerTimeIfNeeded(creds)
            signedRequest(
                creds = creds,
                method = "DELETE",
                url = "${baseUrl(creds)}/fapi/v1/allOpenOrders",
                params = listOf("symbol" to symbol)
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun cancelSingleOrder(
        creds: BinanceCredentials,
        symbol: String,
        orderId: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            syncServerTimeIfNeeded(creds)
            signedRequest(
                creds = creds,
                method = "DELETE",
                url = "${baseUrl(creds)}/fapi/v1/order",
                params = listOf("symbol" to symbol, "orderId" to orderId)
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun signedRequest(
        creds: BinanceCredentials,
        method: String,
        url: String,
        params: List<Pair<String, String>>
    ): String {
        val allParams = params + listOf(
            "recvWindow" to "5000",
            "timestamp" to signedTimestamp().toString()
        )
        val query = allParams.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val signature = hmacSha256Hex(query, creds.apiSecret)
        val fullQuery = "$query&signature=$signature"

        val builder = Request.Builder()
            .header("X-MBX-APIKEY", creds.apiKey)
            .header("Accept", "application/json")

        when (method) {
            "GET" -> builder.url("$url?$fullQuery").get()
            "DELETE" -> builder.url("$url?$fullQuery").delete()
            "POST" -> builder.url("$url?$fullQuery").post("".toRequestBody(null))
            else -> builder.url("$url?$fullQuery").method(method, FormBody.Builder().build())
        }

        client.newCall(builder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = try {
                    val errObj = JSONObject(body)
                    val code = errObj.optInt("code", 0)
                    val errText = errObj.optString("msg", "HTTP ${resp.code}")
                    if (code != 0) "[$code] $errText" else errText
                } catch (_: Exception) {
                    "HTTP ${resp.code}"
                }
                throw IllegalStateException(msg)
            }
            return body
        }
    }

    private fun getString(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "RajonRSBot/1.0")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            return body
        }
    }

    private fun getPriceString(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "RajonRSBot/1.0")
            .get()
            .build()
        priceClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            return body
        }
    }

    private fun hmacSha256Hex(data: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val bytes = mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }

    private fun formatQuantityToStep(rawQty: Double, meta: SymbolMeta?): String {
        return formatQuantityToStepStatic(rawQty, meta)
    }

    private fun formatPriceToTick(rawPrice: Double, meta: SymbolMeta?): String {
        return formatPriceToTickStatic(rawPrice, meta)
    }

    private fun formatPlain(value: Double): String {
        if (value <= 0.0 || value.isNaN() || value.isInfinite()) return "0"
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    }

    private fun buildFilterDiag(
        sentQty: String,
        rawQty: String,
        sentPrice: String,
        meta: SymbolMeta
    ): String {
        val mktStepPart = if (meta.marketStepSizeStr.isNotBlank() && meta.marketStepSizeStr != meta.stepSizeStr) {
            " mktStep=${meta.marketStepSizeStr}"
        } else ""
        return "qty=$sentQty (raw=$rawQty) price=$sentPrice | step=${meta.stepSizeStr}$mktStepPart minQty=${formatPlain(meta.effectiveMinQty)} qPrec=${meta.quantityPrecision} tick=${meta.tickSizeStr} pPrec=${meta.pricePrecision}"
    }

    private fun safeLogWarn(message: String) {
        try {
            Log.w("BinanceOrder", message)
        } catch (_: Exception) {
            // Ignored in JVM unit tests where android.util.Log is stubbed
        }
    }

    companion object {
        private const val BINANCE_FAPI_URL = "https://fapi.binance.com"
        private const val BINANCE_TESTNET_URL = "https://testnet.binancefuture.com"
        private const val BYBIT_PUBLIC_URL = "https://api.bybit.com"
        private const val BINANCE_VISION_URL = "https://data-api.binance.vision"
        private const val EXCHANGE_INFO_CACHE_MS = 30 * 60_000L

        /**
         * Rounds order quantity strictly DOWN to the coarser of LOT_SIZE / MARKET_LOT_SIZE stepSize
         * and trims decimal places to never exceed quantityPrecision (no raw floating-point or scientific notation).
         */
        fun formatQuantityToStepStatic(rawQty: Double, meta: SymbolMeta?): String {
            if (rawQty <= 0.0 || rawQty.isNaN() || rawQty.isInfinite()) return "0"
            return formatQuantityToStepBdStatic(BigDecimal.valueOf(rawQty), meta)
        }

        fun formatQuantityToStepBdStatic(qtyBd: BigDecimal, meta: SymbolMeta?): String {
            if (qtyBd.compareTo(BigDecimal.ZERO) <= 0) return "0"
            val stepBd = try {
                val raw = meta?.effectiveStepSizeStr?.takeIf { it.isNotBlank() } ?: "1"
                BigDecimal(raw).stripTrailingZeros().let {
                    if (it.compareTo(BigDecimal.ZERO) <= 0) BigDecimal.ONE else it
                }
            } catch (_: Exception) {
                BigDecimal.ONE
            }
            val stepScale = stepBd.scale().coerceAtLeast(0)
            val allowedScale = if (meta != null && meta.hasExchangeFilters) {
                minOf(stepScale, meta.quantityPrecision.coerceAtLeast(0))
            } else {
                stepScale
            }
            val steps = qtyBd.divideToIntegralValue(stepBd)
            val stepped = steps.multiply(stepBd)
            val trimmed = stepped.setScale(allowedScale, RoundingMode.DOWN)
            if (trimmed.compareTo(BigDecimal.ZERO) <= 0) return "0"
            return trimmed.stripTrailingZeros().toPlainString()
        }

        /**
         * Rounds price (including any TP/SL price levels) to Binance PRICE_FILTER tickSize
         * and never exceeds pricePrecision.
         */
        fun formatPriceToTickStatic(rawPrice: Double, meta: SymbolMeta?): String {
            if (rawPrice <= 0.0 || rawPrice.isNaN() || rawPrice.isInfinite()) return "0"
            val tickBd = try {
                val raw = meta?.tickSizeStr?.takeIf { it.isNotBlank() } ?: "0.0001"
                BigDecimal(raw).stripTrailingZeros().let {
                    if (it.compareTo(BigDecimal.ZERO) <= 0) BigDecimal("0.0001") else it
                }
            } catch (_: Exception) {
                BigDecimal("0.0001")
            }
            val tickScale = tickBd.scale().coerceAtLeast(0)
            val allowedScale = if (meta != null && meta.hasExchangeFilters) {
                minOf(tickScale, meta.pricePrecision.coerceAtLeast(0))
            } else {
                tickScale
            }
            val priceBd = BigDecimal.valueOf(rawPrice)
            val ticks = priceBd.divide(tickBd, 0, RoundingMode.HALF_UP)
            val rounded = ticks.multiply(tickBd).setScale(allowedScale, RoundingMode.HALF_UP)
            if (rounded.compareTo(BigDecimal.ZERO) <= 0) return "0"
            return rounded.stripTrailingZeros().toPlainString()
        }
    }
}
