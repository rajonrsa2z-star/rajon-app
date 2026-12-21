package com.example.viewmodel

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.engine.IndicatorEngine
import com.example.data.model.ApiConnectionState
import com.example.data.model.AppTab
import com.example.data.model.BotLogEntry
import com.example.data.model.BotSettings
import com.example.data.model.ClosedTrade
import com.example.data.model.FeedSource
import com.example.data.model.FuturesPosition
import com.example.data.model.PanicResult
import com.example.data.model.PendingOrder
import com.example.data.model.SignalSide
import com.example.data.model.SortMode
import com.example.data.model.Timeframe
import com.example.data.model.TokenAnalysis
import com.example.data.model.TokenRowItem
import com.example.data.model.TokenTicker
import com.example.data.model.TradingMode
import com.example.data.model.WalletSnapshot
import com.example.data.network.BinanceApiClient
import com.example.data.security.SecureCredentialStore
import com.example.data.storage.BotStateStore
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

@Immutable
data class BotUiState(
    val activeTab: AppTab = AppTab.SCAN,
    val selectedTimeframe: Timeframe = Timeframe.M5,
    val searchQuery: String = "",
    val sortMode: SortMode = SortMode.ALL,
    val onlyReadySignals: Boolean = false,
    val currentTimeText: String = "--:--:--",
    val scannerCountdownSec: Int = 20,
    val isScanning: Boolean = false,
    val isPanicRunning: Boolean = false,
    val feedSource: FeedSource = FeedSource.NONE,
    val isPriceFeedLive: Boolean = false,
    val priceUpdateTick: Long = 0L,
    val tradingMode: TradingMode = TradingMode.PAPER,
    val totalMarketCount: Int = 0,
    val analyzedCount: Int = 0,
    val readyLongCount: Int = 0,
    val readyShortCount: Int = 0,
    val marketError: String? = null,
    val bannerMessage: String? = null,
    val bannerIsAlert: Boolean = false,
    val lastPanicResult: PanicResult? = null,
    val wallet: WalletSnapshot = WalletSnapshot(),
    val settings: BotSettings = BotSettings(),
    val apiState: ApiConnectionState = ApiConnectionState(),
    val tokenRows: List<TokenRowItem> = emptyList(),
    val positions: List<FuturesPosition> = emptyList(),
    val pendingOrders: List<PendingOrder> = emptyList(),
    val closedTrades: List<ClosedTrade> = emptyList(),
    val logs: List<BotLogEntry> = emptyList(),
    val selectedTokenSymbol: String? = null
)

class TradingBotViewModel(application: Application) : AndroidViewModel(application) {

    private val api = BinanceApiClient()
    private val credsStore = SecureCredentialStore(application)
    private val stateStore = BotStateStore(application)

    private val _uiState = MutableStateFlow(BotUiState())
    val uiState: StateFlow<BotUiState> = _uiState.asStateFlow()

    // Stable thread-safe in-memory maps merged in-place to eliminate flicker and races
    private val tickerMap = ConcurrentHashMap<String, TokenTicker>()
    private val analysisMap = ConcurrentHashMap<String, TokenAnalysis>()
    @Volatile
    private var maxQuoteVolume = 1.0
    @Volatile
    private var paperWalletBalance = 1000.0
    private var paperPositions = java.util.concurrent.CopyOnWriteArrayList<FuturesPosition>()
    private var paperOrders = java.util.concurrent.CopyOnWriteArrayList<PendingOrder>()
    private var closedTrades = java.util.concurrent.CopyOnWriteArrayList<ClosedTrade>()
    private var logs = java.util.concurrent.CopyOnWriteArrayList<BotLogEntry>()
    @Volatile
    private var livePositions = emptyList<FuturesPosition>()
    @Volatile
    private var liveOrders = emptyList<PendingOrder>()
    @Volatile
    private var liveWallet: WalletSnapshot? = null
    private val logIdGen = AtomicLong(1L)
    private val closingInFlightIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private var scanJob: Job? = null
    private var klineSweepJob: Job? = null
    private var klineJob: Job? = null
    private var liveSyncTick = 0
    private val scanSemaphore = Semaphore(12)
    @Volatile
    private var batchJobToken = 0L
    @Volatile
    private var isFetchingPrices = false
    @Volatile
    private var lastPriceErrorLogMs = 0L
    @Volatile
    private var lastMissingPriceLogMs = 0L
    @Volatile
    private var wasPriceFeedFailing = false
    private val positionLock = Any()
    private val failedOrderCooldownUntil = ConcurrentHashMap<String, Long>()
    private val inFlightOrderSymbols = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    init {
        val savedSettings = try { stateStore.loadSettings() } catch (_: Exception) { BotSettings() }
        val savedTf = try { stateStore.loadTimeframe() } catch (_: Exception) { Timeframe.M5 }
        paperWalletBalance = try { stateStore.loadPaperWalletBalance() } catch (_: Exception) { 1000.0 }
        paperPositions = java.util.concurrent.CopyOnWriteArrayList(try { stateStore.loadPaperPositions() } catch (_: Exception) { emptyList() })
        paperOrders = java.util.concurrent.CopyOnWriteArrayList(try { stateStore.loadPaperOrders() } catch (_: Exception) { emptyList() })
        closedTrades = java.util.concurrent.CopyOnWriteArrayList(try { stateStore.loadClosedTrades() } catch (_: Exception) { emptyList() })
        try {
            failedOrderCooldownUntil.putAll(stateStore.loadBlockedSymbols())
        } catch (_: Exception) {
        }

        val savedCreds = try { credsStore.load() } catch (_: Exception) { null }
        val mode = when {
            savedCreds?.isValid == true && savedCreds.useTestnet -> TradingMode.TESTNET
            savedCreds?.isValid == true -> TradingMode.LIVE
            else -> TradingMode.PAPER
        }

        _uiState.update {
            it.copy(
                selectedTimeframe = savedTf,
                settings = savedSettings.copy(useTestnet = savedCreds?.useTestnet ?: savedSettings.useTestnet),
                tradingMode = mode,
                apiState = ApiConnectionState(
                    hasKeysSaved = savedCreds?.isValid == true,
                    maskedKey = savedCreds?.maskedKey.orEmpty(),
                    isConnected = false,
                    statusMessage = if (savedCreds?.isValid == true) {
                        "Keys saved locally (${if (savedCreds.useTestnet) "Testnet" else "Live"}). Syncing…"
                    } else {
                        "Paper Mode active (live public prices, $1,000 demo)"
                    }
                ),
                positions = paperPositions.toList(),
                pendingOrders = paperOrders.toList(),
                closedTrades = closedTrades.toList(),
                wallet = computePaperWallet()
            )
        }

        addLog("INIT", "Rajon RS AI Auto Bot ready • Auto Trade OFF", "INFO")
        startOneSecondLoop()
        startLivePriceLoop()
        triggerImmediateScan(fullRefresh = true)
    }

    private fun startOneSecondLoop() {
        viewModelScope.launch {
            var countdown = SCAN_INTERVAL_SECONDS
            while (isActive) {
                try {
                    val nowMs = System.currentTimeMillis()
                    val clockText = Formatters.formatClock(nowMs)

                    // Update live 1-second PnL & Available / Margin / Total Balance
                    refreshLiveMetricsPerSecond(nowMs)

                    // Periodically sync real Binance Futures account every 3s when keys are configured
                    liveSyncTick++
                    if (liveSyncTick % 3 == 0 && credsStore.hasKeys()) {
                        syncLiveAccountSilently()
                    }

                    // 20-second scanner refresh countdown
                    countdown--
                    if (countdown <= 0) {
                        countdown = SCAN_INTERVAL_SECONDS
                        triggerImmediateScan(fullRefresh = false)
                    }

                    _uiState.update {
                        it.copy(
                            currentTimeText = clockText,
                            scannerCountdownSec = countdown
                        )
                    }
                } catch (_: Exception) {
                    // Never allow transient tick errors to kill the 1-second loop
                }
                delay(1000L)
            }
        }
    }

    private fun startLivePriceLoop() {
        viewModelScope.launch {
            while (isActive) {
                if (!isFetchingPrices) {
                    isFetchingPrices = true
                    try {
                        val openSymbols = collectAllOpenPositionSymbols()
                        val res = api.fetchLiveTickerPrices(openSymbols)
                        val nowMs = System.currentTimeMillis()

                        // Merge every returned price into tickerMap in-place (preserves 24h change & volume)
                        synchronized(tickerMap) {
                            for ((sym, price) in res.allPrices) {
                                val existing = tickerMap[sym]
                                if (existing != null) {
                                    tickerMap[sym] = existing.copy(lastPrice = price, updatedAtMs = nowMs)
                                } else if (sym in res.targetPrices) {
                                    tickerMap[sym] = TokenTicker(
                                        symbol = sym,
                                        baseAsset = sym.removeSuffix("USDT"),
                                        lastPrice = price,
                                        priceChangePercent = 0.0,
                                        quoteVolume24h = 0.0,
                                        high24h = price,
                                        low24h = price,
                                        updatedAtMs = nowMs
                                    )
                                }
                            }
                        }

                        // Directly update MARK price & PnL for ALL open positions from this fresh 1s fetch
                        applyPricesToOpenPositions(res.targetPrices)

                        if (wasPriceFeedFailing) {
                            wasPriceFeedFailing = false
                            addLog("PRICE", "Live price feed reconnected (${res.source.shortTag})", "LONG")
                        }

                        // If any open position symbol was missing from the live price response, log it loudly
                        if (res.missingSymbols.isNotEmpty() && nowMs - lastMissingPriceLogMs >= 6_000L) {
                            lastMissingPriceLogMs = nowMs
                            addLog(
                                "PRICE",
                                "Missing live price for: ${res.missingSymbols.joinToString(", ")}",
                                "WARN"
                            )
                        }

                        _uiState.update {
                            it.copy(
                                feedSource = res.source,
                                isPriceFeedLive = true,
                                priceUpdateTick = it.priceUpdateTick + 1L,
                                marketError = null
                            )
                        }
                        refreshLiveMetricsPerSecond(nowMs)
                    } catch (e: Exception) {
                        val nowMs = System.currentTimeMillis()
                        val errMsg = e.message ?: "network error"
                        _uiState.update {
                            it.copy(
                                feedSource = FeedSource.NONE,
                                isPriceFeedLive = false,
                                marketError = "Price feed error: $errMsg"
                            )
                        }
                        if (!wasPriceFeedFailing || nowMs - lastPriceErrorLogMs >= 5_000L) {
                            wasPriceFeedFailing = true
                            lastPriceErrorLogMs = nowMs
                            addLog("PRICE", "Price fetch failed: $errMsg", "WARN")
                        }
                    } finally {
                        isFetchingPrices = false
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun collectAllOpenPositionSymbols(): Set<String> {
        val set = LinkedHashSet<String>()
        synchronized(positionLock) {
            paperPositions.forEach { set.add(it.symbol) }
            livePositions.forEach { set.add(it.symbol) }
        }
        _uiState.value.positions.forEach { set.add(it.symbol) }
        return set
    }

    private fun applyPricesToOpenPositions(latestPrices: Map<String, Double>) {
        if (latestPrices.isEmpty()) return
        synchronized(positionLock) {
            if (livePositions.isNotEmpty()) {
                livePositions = livePositions.map { pos ->
                    val fresh = latestPrices[pos.symbol]
                    if (fresh != null && fresh > 0.0) {
                        pos.copy(markPrice = fresh, unrealizedPnl = computePositionPnl(pos, fresh))
                    } else pos
                }
            }
            if (paperPositions.isNotEmpty()) {
                val updated = paperPositions.map { pos ->
                    val fresh = latestPrices[pos.symbol]
                    if (fresh != null && fresh > 0.0) {
                        pos.copy(markPrice = fresh, unrealizedPnl = computePositionPnl(pos, fresh))
                    } else pos
                }
                paperPositions = java.util.concurrent.CopyOnWriteArrayList(updated)
            }
        }
    }

    private fun refreshLiveMetricsPerSecond(nowMs: Long) {
        val creds = credsStore.load()
        if (creds?.isValid == true && liveWallet != null) {
            val updatedLivePos = synchronized(positionLock) {
                val mapped = livePositions.map { pos ->
                    val livePrice = tickerMap[pos.symbol]?.lastPrice?.takeIf { it > 0.0 } ?: pos.markPrice
                    val pnl = computePositionPnl(pos, livePrice)
                    pos.copy(markPrice = livePrice, unrealizedPnl = pnl)
                }
                livePositions = mapped
                mapped
            }
            val totalUnreal = updatedLivePos.sumOf { it.unrealizedPnl }
            val w = liveWallet!!
            val adjustedTotal = (w.totalFuturesBalanceUsdt - w.totalUnrealizedPnl) + totalUnreal
            _uiState.update {
                it.copy(
                    wallet = w.copy(
                        totalUnrealizedPnl = totalUnreal,
                        totalFuturesBalanceUsdt = adjustedTotal
                    ),
                    positions = updatedLivePos,
                    pendingOrders = liveOrders,
                    tokenRows = buildDisplayedRows()
                )
            }
            // Check TP/SL dollar auto-close for Live positions if auto-manage active
            checkTpSlAutoClose(updatedLivePos, isLive = true)
            return
        }

        // Paper mode 1s tick
        val updatedPaper = synchronized(positionLock) {
            if (paperPositions.isNotEmpty()) {
                val mapped = paperPositions.map { pos ->
                    val livePrice = tickerMap[pos.symbol]?.lastPrice?.takeIf { it > 0.0 } ?: pos.markPrice
                    val pnl = computePositionPnl(pos, livePrice)
                    pos.copy(markPrice = livePrice, unrealizedPnl = pnl)
                }
                paperPositions = java.util.concurrent.CopyOnWriteArrayList(mapped)
                mapped
            } else {
                emptyList()
            }
        }
        if (updatedPaper.isNotEmpty()) {
            checkTpSlAutoClose(updatedPaper, isLive = false)
        }

        val paperWallet = computePaperWallet()
        _uiState.update {
            it.copy(
                wallet = paperWallet,
                positions = paperPositions.toList(),
                pendingOrders = paperOrders.toList(),
                tokenRows = buildDisplayedRows()
            )
        }
    }

    private fun checkTpSlAutoClose(currentPositions: List<FuturesPosition>, isLive: Boolean) {
        for (pos in currentPositions) {
            val tpHit = pos.tpDollars > 0.0 && pos.unrealizedPnl >= pos.tpDollars
            val slHit = pos.slDollars > 0.0 && pos.unrealizedPnl <= -pos.slDollars
            if (tpHit) {
                closePosition(pos, reason = "TP HIT")
            } else if (slHit) {
                closePosition(pos, reason = "SL HIT")
            }
        }
    }

    fun triggerImmediateScan(fullRefresh: Boolean = true) {
        if (scanJob?.isActive == true && !fullRefresh) return
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, marketError = null) }
            try {
                // 1) Load ALL tickers in a single public HTTP request and merge in-place
                val snapshot = api.fetchAllMarketTickers()
                synchronized(tickerMap) {
                    var maxVol = 1.0
                    for (t in snapshot.tickers) {
                        tickerMap[t.symbol] = t
                        if (t.quoteVolume24h > maxVol) maxVol = t.quoteVolume24h
                    }
                    maxQuoteVolume = maxVol
                }

                _uiState.update {
                    it.copy(
                        feedSource = snapshot.source,
                        totalMarketCount = tickerMap.size,
                        scannerCountdownSec = SCAN_INTERVAL_SECONDS,
                        tokenRows = buildDisplayedRows()
                    )
                }

                // 2) Continue/launch background kline scan WITHOUT resetting existing analysisMap or restarting from 0
                val currentTf = _uiState.value.selectedTimeframe
                if (fullRefresh || klineSweepJob?.isActive != true) {
                    if (klineSweepJob?.isActive != true) {
                        klineSweepJob = viewModelScope.launch {
                            analyzePriorityBatch(currentTf)
                            if (_uiState.value.settings.autoTradeEnabled && !_uiState.value.isPanicRunning) {
                                evaluateAutoTrades()
                            }
                        }
                    }
                }

                // Execute auto-trade sweep immediately if signals already ready
                if (_uiState.value.settings.autoTradeEnabled && !_uiState.value.isPanicRunning) {
                    evaluateAutoTrades()
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        feedSource = FeedSource.NONE,
                        marketError = "Market feed error: ${e.message ?: "check connection"}"
                    )
                }
                addLog("FEED", "Scan failed: ${e.message}", "WARN")
            } finally {
                _uiState.update { it.copy(isScanning = false) }
            }
        }
    }

    private suspend fun analyzePriorityBatch(timeframe: Timeframe) = coroutineScope {
        val currentToken = ++batchJobToken
        val query = _uiState.value.searchQuery.trim().uppercase()
        val openSymbols = _uiState.value.positions.map { it.symbol }.toSet()
        val selected = _uiState.value.selectedTokenSymbol

        val allTickers = tickerMap.values.toList()
        val tradableByVol = allTickers
            .filterNot { isExcludedStablecoin(it.symbol, it.baseAsset) }
            .sortedByDescending { it.quoteVolume24h }

        val targets = LinkedHashSet<String>()
        if (selected != null && tickerMap.containsKey(selected)) {
            val selTicker = tickerMap[selected]
            if (selTicker != null && !isExcludedStablecoin(selTicker.symbol, selTicker.baseAsset)) {
                targets.add(selected)
            }
        }
        openSymbols.filterNot { isExcludedStablecoin(it) }.forEach { targets.add(it) }
        if (query.isNotEmpty()) {
            allTickers.filter {
                !isExcludedStablecoin(it.symbol, it.baseAsset) &&
                    (it.symbol.contains(query) || it.baseAsset.contains(query))
            }.take(20).forEach { targets.add(it.symbol) }
        }
        // Scan TOP 150 liquid non-stablecoin coins by 24h volume first
        tradableByVol.take(TOP_SCAN_COUNT).forEach { targets.add(it.symbol) }

        // Put unscanned symbols first, then oldest-analyzed symbols (never restarts/wipes progress from 0!)
        val targetList = targets.toList().sortedBy { sym ->
            val existing = analysisMap[sym]
            if (existing == null || existing.timeframe != timeframe) 0L else existing.analyzedAtMs
        }

        // Process in chunks of 20 with concurrency 12 for fast progressive updates without flicker
        for (chunk in targetList.chunked(20)) {
            if (currentToken != batchJobToken || _uiState.value.selectedTimeframe != timeframe) {
                break
            }
            val results = chunk.map { sym ->
                async(Dispatchers.IO) {
                    scanSemaphore.withPermit {
                        try {
                            val candles = api.fetchKlines(sym, timeframe, limit = 65)
                            IndicatorEngine.analyze(sym, timeframe, candles)
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }.awaitAll()

            var updatedAny = false
            for (res in results) {
                if (res != null && res.timeframe == _uiState.value.selectedTimeframe && !isExcludedStablecoin(res.symbol)) {
                    analysisMap[res.symbol] = res
                    updatedAny = true
                }
            }

            if (updatedAny && currentToken == batchJobToken) {
                val analyzedSnap = analysisMap.values.filterNot { isExcludedStablecoin(it.symbol) }
                val readyLong = analyzedSnap.count { it.isEntryReady && it.signalSide == SignalSide.LONG }
                val readyShort = analyzedSnap.count { it.isEntryReady && it.signalSide == SignalSide.SHORT }
                _uiState.update {
                    it.copy(
                        analyzedCount = analyzedSnap.size,
                        readyLongCount = readyLong,
                        readyShortCount = readyShort,
                        tokenRows = buildDisplayedRows()
                    )
                }
            }
        }
    }

    private fun evaluateAutoTrades() {
        val settings = _uiState.value.settings
        if (!settings.autoTradeEnabled) return
        val currentPositions = _uiState.value.positions
        if (currentPositions.size >= settings.maxPositions) return

        val nowMs = System.currentTimeMillis()
        val openSymbols = currentPositions.map { it.symbol }.toSet()
        val candidates = analysisMap.values
            .filter {
                !isExcludedStablecoin(it.symbol) &&
                    it.timeframe == _uiState.value.selectedTimeframe &&
                    it.signalSide != SignalSide.NEUTRAL &&
                    it.isEntryReady &&
                    it.strength >= settings.minStrengthToTrade &&
                    !openSymbols.contains(it.symbol) &&
                    !inFlightOrderSymbols.contains(it.symbol) &&
                    !isSymbolBlocked(it.symbol, nowMs)
            }
            .sortedByDescending { it.strength }

        val slotsLeft = settings.maxPositions - currentPositions.size
        for (cand in candidates.take(slotsLeft)) {
            // Double-check strict RSI 70/30 guard right before order entry
            if (cand.signalSide == SignalSide.LONG && cand.rsi > 70.0) continue
            if (cand.signalSide == SignalSide.SHORT && cand.rsi < 30.0) continue
            openPositionInternal(
                symbol = cand.symbol,
                side = cand.signalSide,
                reason = "AUTO ${cand.strength}"
            )
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectTimeframe(tf: Timeframe) {
        if (_uiState.value.selectedTimeframe == tf) return
        stateStore.saveTimeframe(tf)
        klineSweepJob?.cancel()
        analysisMap.clear()
        _uiState.update {
            it.copy(
                selectedTimeframe = tf,
                analyzedCount = 0,
                readyLongCount = 0,
                readyShortCount = 0,
                tokenRows = buildDisplayedRows()
            )
        }
        addLog("TF", "Switched timeframe to ${tf.label}", "INFO")
        triggerImmediateScan(fullRefresh = true)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                tokenRows = buildDisplayedRows(queryOverride = query)
            )
        }
        // Instantly queue kline analysis for newly matched tokens
        val clean = query.trim().uppercase()
        if (clean.length in 1..10) {
            klineJob?.cancel()
            klineJob = viewModelScope.launch {
                delay(220L)
                val matches = synchronized(tickerMap) {
                    tickerMap.values.filter {
                        !isExcludedStablecoin(it.symbol, it.baseAsset) &&
                            (it.symbol.contains(clean) || it.baseAsset.contains(clean))
                    }.take(8).map { it.symbol }
                }
                val tf = _uiState.value.selectedTimeframe
                matches.forEach { sym ->
                    val existing = synchronized(analysisMap) { analysisMap[sym] }
                    if (existing == null || existing.timeframe != tf) {
                        launch(Dispatchers.IO) {
                            try {
                                val candles = api.fetchKlines(sym, tf, limit = 65)
                                val res = IndicatorEngine.analyze(sym, tf, candles)
                                if (res != null && _uiState.value.selectedTimeframe == tf) {
                                    synchronized(analysisMap) { analysisMap[sym] = res }
                                    _uiState.update { it.copy(tokenRows = buildDisplayedRows()) }
                                }
                            } catch (_: Exception) {
                                // Ignore single-symbol fetch failure
                            }
                        }
                    }
                }
            }
        }
    }

    fun selectSortMode(mode: SortMode) {
        val nextOnlyReady = if (mode == SortMode.ALL) false else _uiState.value.onlyReadySignals
        _uiState.update {
            it.copy(
                sortMode = mode,
                onlyReadySignals = nextOnlyReady,
                tokenRows = buildDisplayedRows(sortOverride = mode, onlyReadyOverride = nextOnlyReady)
            )
        }
    }

    fun toggleOnlyReady() {
        val next = !_uiState.value.onlyReadySignals
        _uiState.update {
            it.copy(
                onlyReadySignals = next,
                tokenRows = buildDisplayedRows(onlyReadyOverride = next)
            )
        }
    }

    fun selectTokenForDetail(symbol: String?) {
        _uiState.update { it.copy(selectedTokenSymbol = symbol) }
        if (symbol != null) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val tf = _uiState.value.selectedTimeframe
                    val candles = api.fetchKlines(symbol, tf, limit = 65)
                    val res = IndicatorEngine.analyze(symbol, tf, candles)
                    if (res != null && _uiState.value.selectedTimeframe == tf) {
                        synchronized(analysisMap) { analysisMap[symbol] = res }
                        _uiState.update { it.copy(tokenRows = buildDisplayedRows()) }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun toggleAutoTrade(enabled: Boolean) {
        val updated = _uiState.value.settings.copy(autoTradeEnabled = enabled)
        stateStore.saveSettings(updated)
        _uiState.update {
            it.copy(
                settings = updated,
                bannerMessage = if (enabled) "Auto Trade ENABLED (${updated.leverage}x • Max ${updated.maxPositions})" else "Auto Trade turned OFF",
                bannerIsAlert = enabled
            )
        }
        addLog("AUTO", if (enabled) "Auto Trade turned ON" else "Auto Trade turned OFF", if (enabled) "LONG" else "INFO")
        if (enabled) evaluateAutoTrades()
    }

    fun updateSettings(newSettings: BotSettings, showSavedBanner: Boolean = false) {
        val sanitized = newSettings.copy(
            tradeAmountUsd = newSettings.tradeAmountUsd.coerceAtLeast(0.01),
            maxPositions = newSettings.maxPositions.coerceAtLeast(1),
            leverage = if (newSettings.leverage in LEVERAGE_OPTIONS) newSettings.leverage else 20,
            tpDollars = newSettings.tpDollars.coerceAtLeast(0.01),
            slDollars = newSettings.slDollars.coerceAtLeast(0.01)
        )
        stateStore.saveSettings(sanitized)
        val tpStr = "%.2f".format(sanitized.tpDollars)
        val slStr = "%.2f".format(sanitized.slDollars)
        _uiState.update {
            it.copy(
                settings = sanitized,
                bannerMessage = if (showSavedBanner) {
                    "Settings saved: $${sanitized.tradeAmountUsd} • Max ${sanitized.maxPositions} • ${sanitized.leverage}x • TP $$tpStr / SL $$slStr"
                } else it.bannerMessage,
                bannerIsAlert = if (showSavedBanner) false else it.bannerIsAlert
            )
        }
        addLog("SET", "Saved: $${sanitized.tradeAmountUsd} • ${sanitized.leverage}x • Max ${sanitized.maxPositions} • TP $$tpStr / SL $$slStr", "INFO")
    }

    fun manualTrade(symbol: String, side: SignalSide) {
        openPositionInternal(symbol, side, reason = "MANUAL")
    }

    private fun openPositionInternal(symbol: String, side: SignalSide, reason: String) {
        val settings = _uiState.value.settings
        val ticker = synchronized(tickerMap) { tickerMap[symbol] } ?: return
        val markPrice = ticker.lastPrice
        if (markPrice <= 0.0) return

        val currentPositions = _uiState.value.positions
        if (currentPositions.any { it.symbol == symbol }) {
            setBanner("$symbol already has an open position", isAlert = false)
            return
        }
        if (currentPositions.size >= settings.maxPositions) {
            setBanner("Max positions (${settings.maxPositions}) reached", isAlert = true)
            return
        }

        val creds = credsStore.load()
        if (creds?.isValid == true) {
            val isAuto = reason.startsWith("AUTO")
            val nowMs = System.currentTimeMillis()
            val blockedUntil = getBlockedUntil(symbol, nowMs)
            if (blockedUntil > nowMs) {
                if (!isAuto) {
                    val secsLeft = ((blockedUntil - nowMs) + 999L) / 1000L
                    setBanner("$symbol blocked for ${secsLeft}s after failed order", isAlert = true)
                }
                return
            }
            if (!inFlightOrderSymbols.add(symbol)) return
            viewModelScope.launch {
                try {
                    val res = api.placeMarketOrder(
                        creds = creds,
                        symbol = symbol,
                        side = side,
                        marginUsdt = settings.tradeAmountUsd,
                        leverage = settings.leverage,
                        markPrice = markPrice
                    )
                    if (res.success) {
                        clearSymbolBlock(symbol)
                        addLog(
                            side.name,
                            "LIVE $symbol ${settings.leverage}x @ ${Formatters.formatPrice(res.avgPrice)} ($reason)",
                            side.name
                        )
                        setBanner("LIVE ${side.name} $symbol filled @ ${Formatters.formatPrice(res.avgPrice)}", isAlert = false)
                        syncLiveAccountSilently()
                    } else {
                        val failAt = System.currentTimeMillis()
                        val shouldLog = blockSymbolForCooldown(symbol, failAt)
                        if (shouldLog) {
                            val tag = if (res.skipped) "SKIP" else "ERR"
                            val msg = if (res.skipped) {
                                "${res.errorMessage} (blocked 5m)"
                            } else {
                                "Order failed $symbol: ${res.errorMessage} (blocked 5m)"
                            }
                            addLog(tag, msg, "WARN")
                        }
                        setBanner(res.errorMessage ?: "Order failed for $symbol", isAlert = true)
                    }
                } finally {
                    inFlightOrderSymbols.remove(symbol)
                }
            }
            return
        }

        // Paper execution using real live Binance mark price
        val avail = computePaperWallet().availableUsdt
        if (avail < settings.tradeAmountUsd) {
            setBanner("Insufficient paper balance (${Formatters.formatUsdt(avail)})", isAlert = true)
            return
        }
        val qty = (settings.tradeAmountUsd * settings.leverage) / markPrice
        val newPos = FuturesPosition(
            id = "SIM_${UUID.randomUUID().toString().take(8)}",
            symbol = symbol,
            side = side,
            entryPrice = markPrice,
            markPrice = markPrice,
            quantity = qty,
            marginUsdt = settings.tradeAmountUsd,
            leverage = settings.leverage,
            tpDollars = settings.tpDollars,
            slDollars = settings.slDollars,
            unrealizedPnl = 0.0,
            openedAtMs = System.currentTimeMillis(),
            isLiveApi = false,
            entryReason = reason
        )
        paperPositions.add(0, newPos)
        stateStore.savePaperPositions(paperPositions)
        _uiState.update {
            it.copy(
                positions = paperPositions.toList(),
                wallet = computePaperWallet(),
                tokenRows = buildDisplayedRows()
            )
        }
        addLog(
            side.name,
            "PAPER $symbol ${settings.leverage}x $${settings.tradeAmountUsd} @ ${Formatters.formatPrice(markPrice)} ($reason)",
            side.name
        )
        setBanner("Opened ${side.name} $symbol @ ${Formatters.formatPrice(markPrice)}", isAlert = false)
    }

    fun closePosition(position: FuturesPosition, reason: String = "MANUAL") {
        if (!closingInFlightIds.add(position.id)) return
        val creds = credsStore.load()
        if (position.isLiveApi && creds?.isValid == true) {
            viewModelScope.launch {
                try {
                    val res = api.closePositionMarket(creds, position)
                    if (res.success) {
                        val closed = ClosedTrade(
                            id = UUID.randomUUID().toString().take(8),
                            symbol = position.symbol,
                            side = position.side,
                            entryPrice = position.entryPrice,
                            exitPrice = res.avgPrice,
                            marginUsdt = position.marginUsdt,
                            leverage = position.leverage,
                            realizedPnl = position.unrealizedPnl,
                            exitReason = reason,
                            closedAtMs = System.currentTimeMillis(),
                            isLiveApi = true
                        )
                        closedTrades.add(0, closed)
                        stateStore.saveClosedTrades(closedTrades)
                        addLog("CLOSE", "LIVE closed ${position.symbol} ($reason) PnL ${Formatters.formatSignedUsdt(position.unrealizedPnl)}", "INFO")
                        setBanner("Closed ${position.symbol} (${Formatters.formatSignedUsdt(position.unrealizedPnl)})", isAlert = false)
                        syncLiveAccountSilently()
                    } else {
                        addLog("ERR", "Close failed ${position.symbol}: ${res.errorMessage}", "WARN")
                        setBanner("Close failed: ${res.errorMessage}", isAlert = true)
                    }
                } finally {
                    closingInFlightIds.remove(position.id)
                }
            }
            return
        }
        closingInFlightIds.remove(position.id)

        // Paper close (avoid iterator.remove() on CopyOnWriteArrayList)
        val livePrice = tickerMap[position.symbol]?.lastPrice ?: position.markPrice
        val realized = computePositionPnl(position, livePrice)
        val beforeSize = paperPositions.size
        paperPositions = java.util.concurrent.CopyOnWriteArrayList(paperPositions.filterNot { it.id == position.id })
        if (paperPositions.size == beforeSize) return
        paperWalletBalance = max(0.0, paperWalletBalance + realized)
        stateStore.savePaperWalletBalance(paperWalletBalance)
        stateStore.savePaperPositions(paperPositions)

        val closed = ClosedTrade(
            id = UUID.randomUUID().toString().take(8),
            symbol = position.symbol,
            side = position.side,
            entryPrice = position.entryPrice,
            exitPrice = livePrice,
            marginUsdt = position.marginUsdt,
            leverage = position.leverage,
            realizedPnl = realized,
            exitReason = reason,
            closedAtMs = System.currentTimeMillis(),
            isLiveApi = false
        )
        closedTrades.add(0, closed)
        if (closedTrades.size > 50) closedTrades = java.util.concurrent.CopyOnWriteArrayList(closedTrades.take(50))
        stateStore.saveClosedTrades(closedTrades)

        _uiState.update {
            it.copy(
                positions = paperPositions.toList(),
                closedTrades = closedTrades.toList(),
                wallet = computePaperWallet(),
                tokenRows = buildDisplayedRows()
            )
        }
        addLog("CLOSE", "${position.symbol} ($reason) PnL ${Formatters.formatSignedUsdt(realized)}", if (realized >= 0) "LONG" else "SHORT")
        if (reason != "PANIC") {
            setBanner("Closed ${position.symbol} • ${Formatters.formatSignedUsdt(realized)}", isAlert = false)
        }
    }

    fun cancelPendingOrder(order: PendingOrder) {
        val creds = credsStore.load()
        if (order.isLiveApi && creds?.isValid == true) {
            viewModelScope.launch {
                val ok = api.cancelSingleOrder(creds, order.symbol, order.orderId)
                addLog("ORD", "${if (ok) "Canceled" else "Failed cancel"} ${order.symbol} #${order.orderId}", if (ok) "INFO" else "WARN")
                syncLiveAccountSilently()
            }
            return
        }
        paperOrders = java.util.concurrent.CopyOnWriteArrayList(paperOrders.filterNot { it.orderId == order.orderId })
        stateStore.savePaperOrders(paperOrders)
        _uiState.update { it.copy(pendingOrders = paperOrders.toList()) }
        addLog("ORD", "Canceled pending ${order.symbol}", "INFO")
    }

    fun closeAllPositions() {
        val all = _uiState.value.positions.toList()
        if (all.isEmpty()) {
            setBanner("No open positions to close", isAlert = false)
            return
        }
        all.forEach { closePosition(it, reason = "CLOSE ALL") }
    }

    /**
     * EMERGENCY PANIC BUTTON:
     * 1) Immediately turns OFF Auto Trade toggle
     * 2) Cancels ALL pending orders (Live Binance /fapi/v1/allOpenOrders + local pending queue)
     * 3) Closes ALL open futures positions at market price
     */
    fun triggerEmergencyPanic() {
        if (_uiState.value.isPanicRunning) return

        // 1. Immediately disable Auto Trade synchronously before any network call
        val killedSettings = _uiState.value.settings.copy(autoTradeEnabled = false)
        stateStore.saveSettings(killedSettings)
        _uiState.update {
            it.copy(
                settings = killedSettings,
                isPanicRunning = true,
                bannerMessage = "PANIC ACTIVE: Stopping bot, canceling orders & closing positions…",
                bannerIsAlert = true
            )
        }

        viewModelScope.launch {
            var canceledCount = 0
            var closedCount = 0
            val errors = mutableListOf<String>()

            val creds = credsStore.load()
            if (creds?.isValid == true) {
                // Cancel ALL open orders across every symbol that has pending orders or positions
                val symbolsWithOrders = (liveOrders.map { it.symbol } + livePositions.map { it.symbol }).distinct()
                for (sym in symbolsWithOrders) {
                    val countForSym = liveOrders.count { it.symbol == sym }
                    val ok = api.cancelAllOpenOrdersForSymbol(creds, sym)
                    if (ok) {
                        canceledCount += max(countForSym, if (liveOrders.any { it.symbol == sym }) 1 else 0)
                    } else if (countForSym > 0) {
                        errors.add("Cancel $sym")
                    }
                }
                // Close ALL live positions at market price
                for (pos in livePositions.toList()) {
                    val res = api.closePositionMarket(creds, pos)
                    if (res.success) {
                        closedCount++
                        closedTrades.add(
                            0,
                            ClosedTrade(
                                id = UUID.randomUUID().toString().take(8),
                                symbol = pos.symbol,
                                side = pos.side,
                                entryPrice = pos.entryPrice,
                                exitPrice = res.avgPrice,
                                marginUsdt = pos.marginUsdt,
                                leverage = pos.leverage,
                                realizedPnl = pos.unrealizedPnl,
                                exitReason = "PANIC",
                                closedAtMs = System.currentTimeMillis(),
                                isLiveApi = true
                            )
                        )
                    } else {
                        errors.add("Close ${pos.symbol}: ${res.errorMessage}")
                    }
                }
                stateStore.saveClosedTrades(closedTrades)
                syncLiveAccountSilently()
            }

            // Also cancel any local/paper pending orders & close any local/paper positions
            if (paperOrders.isNotEmpty()) {
                canceledCount += paperOrders.size
                paperOrders.clear()
                stateStore.savePaperOrders(paperOrders)
            }
            if (paperPositions.isNotEmpty()) {
                val snapshot = paperPositions.toList()
                for (pos in snapshot) {
                    val livePrice = synchronized(tickerMap) { tickerMap[pos.symbol]?.lastPrice } ?: pos.markPrice
                    val realized = computePositionPnl(pos, livePrice)
                    paperWalletBalance = max(0.0, paperWalletBalance + realized)
                    closedTrades.add(
                        0,
                        ClosedTrade(
                            id = UUID.randomUUID().toString().take(8),
                            symbol = pos.symbol,
                            side = pos.side,
                            entryPrice = pos.entryPrice,
                            exitPrice = livePrice,
                            marginUsdt = pos.marginUsdt,
                            leverage = pos.leverage,
                            realizedPnl = realized,
                            exitReason = "PANIC",
                            closedAtMs = System.currentTimeMillis(),
                            isLiveApi = false
                        )
                    )
                    closedCount++
                }
                paperPositions.clear()
                stateStore.savePaperWalletBalance(paperWalletBalance)
                stateStore.savePaperPositions(paperPositions)
                stateStore.saveClosedTrades(closedTrades)
            }

            val summary = PanicResult(
                ordersCanceled = canceledCount,
                positionsClosed = closedCount,
                errors = errors,
                timestampMs = System.currentTimeMillis()
            )
            val msg = if (errors.isEmpty()) {
                "PANIC DONE: Auto OFF • $canceledCount orders canceled • $closedCount positions closed"
            } else {
                "PANIC PARTIAL: Auto OFF • $closedCount closed • Err: ${errors.first()}"
            }
            addLog("PANIC", msg, "PANIC")

            _uiState.update {
                it.copy(
                    isPanicRunning = false,
                    lastPanicResult = summary,
                    bannerMessage = msg,
                    bannerIsAlert = true,
                    positions = if (creds?.isValid == true) livePositions else paperPositions.toList(),
                    pendingOrders = if (creds?.isValid == true) liveOrders else paperOrders.toList(),
                    closedTrades = closedTrades.toList(),
                    wallet = if (creds?.isValid == true && liveWallet != null) liveWallet!! else computePaperWallet(),
                    tokenRows = buildDisplayedRows()
                )
            }
        }
    }

    fun saveApiKeys(apiKey: String, apiSecret: String, useTestnet: Boolean) {
        val cleanKey = apiKey.trim()
        val cleanSecret = apiSecret.trim()
        if (cleanKey.length < 16 || cleanSecret.length < 16) {
            _uiState.update {
                it.copy(
                    apiState = it.apiState.copy(
                        statusMessage = "Key & Secret must be at least 16 characters"
                    )
                )
            }
            return
        }
        credsStore.save(cleanKey, cleanSecret, useTestnet)
        val saved = credsStore.load()
        val newSettings = _uiState.value.settings.copy(useTestnet = useTestnet)
        stateStore.saveSettings(newSettings)
        _uiState.update {
            it.copy(
                settings = newSettings,
                tradingMode = if (useTestnet) TradingMode.TESTNET else TradingMode.LIVE,
                apiState = ApiConnectionState(
                    hasKeysSaved = true,
                    maskedKey = saved?.maskedKey.orEmpty(),
                    isTesting = false,
                    isConnected = false,
                    statusMessage = "Encrypted locally (${if (useTestnet) "Testnet" else "Live"}). Testing…"
                )
            )
        }
        addLog("API", "Saved encrypted ${if (useTestnet) "Testnet" else "Live"} keys locally", "INFO")
        testApiConnection()
    }

    fun testApiConnection() {
        val creds = credsStore.load()
        if (creds == null || !creds.isValid) {
            _uiState.update {
                it.copy(
                    apiState = it.apiState.copy(statusMessage = "Enter & save API Key + Secret first")
                )
            }
            return
        }
        _uiState.update { it.copy(apiState = it.apiState.copy(isTesting = true, statusMessage = "Connecting to Binance Futures…")) }
        viewModelScope.launch {
            try {
                val acct = api.fetchLiveAccount(
                    creds = creds,
                    tpDollarsDefault = _uiState.value.settings.tpDollars,
                    slDollarsDefault = _uiState.value.settings.slDollars
                )
                liveWallet = acct.wallet
                livePositions = acct.positions
                liveOrders = acct.openOrders
                _uiState.update {
                    it.copy(
                        tradingMode = if (creds.useTestnet) TradingMode.TESTNET else TradingMode.LIVE,
                        wallet = acct.wallet,
                        positions = acct.positions,
                        pendingOrders = acct.openOrders,
                        apiState = it.apiState.copy(
                            isTesting = false,
                            isConnected = true,
                            statusMessage = "Connected • Bal ${Formatters.formatUsdt(acct.wallet.totalFuturesBalanceUsdt)}"
                        )
                    )
                }
                addLog("API", "Binance Futures connected (${if (creds.useTestnet) "Testnet" else "Live"})", "LONG")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        apiState = it.apiState.copy(
                            isTesting = false,
                            isConnected = false,
                            statusMessage = "Auth error: ${e.message ?: "Check key/IP whitelist"}"
                        )
                    )
                }
                addLog("API", "Connection failed: ${e.message}", "WARN")
            }
        }
    }

    fun clearApiKeys() {
        credsStore.clear()
        liveWallet = null
        livePositions = emptyList()
        liveOrders = emptyList()
        val offSettings = _uiState.value.settings.copy(autoTradeEnabled = false)
        stateStore.saveSettings(offSettings)
        _uiState.update {
            it.copy(
                settings = offSettings,
                tradingMode = TradingMode.PAPER,
                apiState = ApiConnectionState(
                    hasKeysSaved = false,
                    maskedKey = "",
                    isTesting = false,
                    isConnected = false,
                    statusMessage = "Keys cleared. Back to Local Paper Mode."
                ),
                wallet = computePaperWallet(),
                positions = paperPositions.toList(),
                pendingOrders = paperOrders.toList()
            )
        }
        addLog("API", "API keys deleted from device • Auto OFF", "INFO")
    }

    fun resetPaperWallet() {
        paperWalletBalance = 1000.0
        paperPositions.clear()
        paperOrders.clear()
        stateStore.savePaperWalletBalance(paperWalletBalance)
        stateStore.savePaperPositions(paperPositions)
        stateStore.savePaperOrders(paperOrders)
        _uiState.update {
            it.copy(
                wallet = computePaperWallet(),
                positions = emptyList(),
                pendingOrders = emptyList(),
                bannerMessage = "Paper wallet reset to $1,000.00 USDT",
                bannerIsAlert = false
            )
        }
        addLog("PAPER", "Reset paper balance to $1,000.00", "INFO")
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    private fun syncLiveAccountSilently() {
        val creds = credsStore.load() ?: return
        if (!creds.isValid) return
        viewModelScope.launch {
            try {
                val acct = api.fetchLiveAccount(
                    creds = creds,
                    tpDollarsDefault = _uiState.value.settings.tpDollars,
                    slDollarsDefault = _uiState.value.settings.slDollars
                )
                liveWallet = acct.wallet
                livePositions = acct.positions
                liveOrders = acct.openOrders
                _uiState.update {
                    it.copy(
                        wallet = acct.wallet,
                        positions = acct.positions,
                        pendingOrders = acct.openOrders,
                        apiState = it.apiState.copy(isConnected = true)
                    )
                }
            } catch (_: Exception) {
                // Keep last known live state without spamming errors
            }
        }
    }

    private fun computePaperWallet(): WalletSnapshot {
        val marginUsed = paperPositions.sumOf { it.marginUsdt }
        val totalUnreal = paperPositions.sumOf { it.unrealizedPnl }
        val totalBalance = paperWalletBalance + totalUnreal
        val available = max(0.0, paperWalletBalance - marginUsed)
        val realizedSession = closedTrades.filter { !it.isLiveApi }.sumOf { it.realizedPnl }
        return WalletSnapshot(
            availableUsdt = available,
            marginUsedUsdt = marginUsed,
            totalFuturesBalanceUsdt = totalBalance,
            totalUnrealizedPnl = totalUnreal,
            realizedPnlSession = realizedSession
        )
    }

    private fun computePositionPnl(pos: FuturesPosition, markPrice: Double): Double {
        if (pos.entryPrice <= 0.0 || markPrice <= 0.0) return pos.unrealizedPnl
        val priceDiffRatio = (markPrice - pos.entryPrice) / pos.entryPrice
        val dir = if (pos.side == SignalSide.LONG) 1.0 else -1.0
        return priceDiffRatio * pos.marginUsdt * pos.leverage * dir
    }

    private fun buildDisplayedRows(
        queryOverride: String? = null,
        sortOverride: SortMode? = null,
        onlyReadyOverride: Boolean? = null
    ): List<TokenRowItem> {
        val query = (queryOverride ?: _uiState.value.searchQuery).trim().uppercase()
        val sort = sortOverride ?: _uiState.value.sortMode
        val onlyReady = onlyReadyOverride ?: _uiState.value.onlyReadySignals
        val posBySymbol = _uiState.value.positions.associateBy { it.symbol }

        val tickers = synchronized(tickerMap) { tickerMap.values.toList() }
        val analyses = synchronized(analysisMap) { HashMap(analysisMap) }
        val maxVol = maxQuoteVolume.coerceAtLeast(1.0)

        val rows = ArrayList<TokenRowItem>(tickers.size)
        for (t in tickers) {
            if (isExcludedStablecoin(t.symbol, t.baseAsset)) continue
            if (query.isNotEmpty() && !t.symbol.contains(query) && !t.baseAsset.contains(query)) {
                continue
            }
            val a = analyses[t.symbol]
            if (onlyReady && a?.isEntryReady != true) continue
            // When search box is empty, LONG filter shows ONLY LONG; SHORT filter shows ONLY SHORT
            if (query.isEmpty()) {
                when (sort) {
                    SortMode.LONG_FIRST -> if (a?.signalSide != SignalSide.LONG) continue
                    SortMode.SHORT_FIRST -> if (a?.signalSide != SignalSide.SHORT) continue
                    else -> {}
                }
            }
            val openPos = posBySymbol[t.symbol]
            val volFrac = kotlin.math.sqrt(t.quoteVolume24h / maxVol).toFloat().coerceIn(0.04f, 1f)
            rows.add(
                TokenRowItem(
                    symbol = t.symbol,
                    baseAsset = t.baseAsset,
                    price = t.lastPrice,
                    changePercent24h = t.priceChangePercent,
                    quoteVolume24h = t.quoteVolume24h,
                    volumeBarFraction = volFrac,
                    analysis = a,
                    openPositionSide = openPos?.side,
                    openPositionPnl = openPos?.unrealizedPnl
                )
            )
        }

        // Stable tie-breakers ensure ZERO row jumping or flickering between 1s ticks!
        return when (sort) {
            SortMode.ALL, SortMode.STRENGTH -> rows.sortedWith(
                compareByDescending<TokenRowItem> { it.analysis?.isEntryReady == true }
                    .thenByDescending { it.analysis?.strength ?: -1 }
                    .thenByDescending { it.quoteVolume24h }
                    .thenBy { it.symbol }
            )
            SortMode.LONG_FIRST -> rows.sortedWith(
                compareByDescending<TokenRowItem> { it.analysis?.signalSide == SignalSide.LONG }
                    .thenByDescending { it.analysis?.isEntryReady == true }
                    .thenByDescending { it.analysis?.strength ?: -1 }
                    .thenByDescending { it.quoteVolume24h }
                    .thenBy { it.symbol }
            )
            SortMode.SHORT_FIRST -> rows.sortedWith(
                compareByDescending<TokenRowItem> { it.analysis?.signalSide == SignalSide.SHORT }
                    .thenByDescending { it.analysis?.isEntryReady == true }
                    .thenByDescending { it.analysis?.strength ?: -1 }
                    .thenByDescending { it.quoteVolume24h }
                    .thenBy { it.symbol }
            )
            SortMode.VOLUME -> rows.sortedWith(
                compareByDescending<TokenRowItem> { it.openPositionSide != null }
                    .thenByDescending { it.quoteVolume24h }
                    .thenBy { it.symbol }
            )
            SortMode.CHANGE -> rows.sortedWith(
                compareByDescending<TokenRowItem> { it.changePercent24h }
                    .thenBy { it.symbol }
            )
        }
    }

    private fun setBanner(message: String, isAlert: Boolean) {
        _uiState.update { it.copy(bannerMessage = message, bannerIsAlert = isAlert) }
    }

    private fun addLog(tag: String, message: String, level: String) {
        val entry = BotLogEntry(
            id = logIdGen.getAndIncrement(),
            timeLabel = Formatters.formatClock(System.currentTimeMillis()),
            tag = tag,
            message = message,
            level = level
        )
        logs.add(0, entry)
        if (logs.size > 40) logs = java.util.concurrent.CopyOnWriteArrayList(logs.take(40))
        _uiState.update { it.copy(logs = logs.toList()) }
    }

    private fun getBlockedUntil(symbol: String, nowMs: Long = System.currentTimeMillis()): Long {
        val until = failedOrderCooldownUntil[symbol] ?: 0L
        if (until <= nowMs && until != 0L) {
            synchronized(failedOrderCooldownUntil) {
                if ((failedOrderCooldownUntil[symbol] ?: 0L) <= nowMs) {
                    failedOrderCooldownUntil.remove(symbol)
                    stateStore.saveBlockedSymbols(failedOrderCooldownUntil, nowMs)
                }
            }
            return 0L
        }
        return until
    }

    private fun isSymbolBlocked(symbol: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        return getBlockedUntil(symbol, nowMs) > nowMs
    }

    private fun blockSymbolForCooldown(symbol: String, failAtMs: Long): Boolean {
        synchronized(failedOrderCooldownUntil) {
            val prevUntil = failedOrderCooldownUntil[symbol] ?: 0L
            val wasAlreadyBlocked = prevUntil > failAtMs
            failedOrderCooldownUntil[symbol] = failAtMs + ORDER_FAILURE_COOLDOWN_MS
            stateStore.saveBlockedSymbols(failedOrderCooldownUntil, failAtMs)
            return !wasAlreadyBlocked
        }
    }

    private fun clearSymbolBlock(symbol: String) {
        synchronized(failedOrderCooldownUntil) {
            if (failedOrderCooldownUntil.remove(symbol) != null) {
                stateStore.saveBlockedSymbols(failedOrderCooldownUntil)
            }
        }
    }

    private fun isExcludedStablecoin(symbol: String, baseAsset: String = symbol.removeSuffix("USDT")): Boolean {
        val base = baseAsset.uppercase()
        val sym = symbol.uppercase()
        return base in EXCLUDED_STABLECOINS || EXCLUDED_STABLECOINS.any { sym == "${it}USDT" }
    }

    companion object {
        const val SCAN_INTERVAL_SECONDS = 20
        const val TOP_SCAN_COUNT = 150
        const val ORDER_FAILURE_COOLDOWN_MS = 5 * 60_000L
        val EXCLUDED_STABLECOINS = setOf("USDC", "FDUSD", "TUSD", "DAI")
        val LEVERAGE_OPTIONS = listOf(10, 15, 20, 30, 50, 75)
    }
}
