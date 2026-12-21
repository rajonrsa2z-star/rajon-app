package com.example.data.engine

import com.example.data.model.Candle
import com.example.data.model.GateCheck
import com.example.data.model.SignalSide
import com.example.data.model.Timeframe
import com.example.data.model.TokenAnalysis
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic 5-indicator engine:
 * - READY when 4 of 5 indicators (RSI, EMA, MACD, VWAP, Volume) agree AND confidence >= 80%.
 * - PUMPED/DUMPED blocks ONLY when price moved > 3% in the last 15 minutes (NOT 24h!).
 * - Hard guards: NO LONG if RSI > 70, NO SHORT if RSI < 30.
 * - Evaluates closed candles only so entries wait for confirmation close.
 */
object IndicatorEngine {

    private const val MIN_CANDLES_REQUIRED = 35
    private const val RSI_PERIOD = 14
    private const val SPARKLINE_POINTS = 18
    private const val READY_MIN_CONFIDENCE = 80
    private const val MAX_15M_MOVE_PCT = 3.0

    fun analyze(
        symbol: String,
        timeframe: Timeframe,
        candles: List<Candle>,
        nowMs: Long = System.currentTimeMillis()
    ): TokenAnalysis? {
        if (candles.size < MIN_CANDLES_REQUIRED) return null

        // Strictly drop the currently forming (unclosed) candle.
        val closedCandles = if (candles.size > MIN_CANDLES_REQUIRED) {
            candles.dropLast(1)
        } else {
            candles
        }

        val closes = closedCandles.map { it.close }
        val volumes = closedCandles.map { it.volume }
        val lastIdx = closedCandles.lastIndex
        val lastCandle = closedCandles[lastIdx]
        val prevCandle = closedCandles[lastIdx - 1]

        // 1. Wilder's RSI(14) + sparkline history + slope
        val rsiSeries = computeRsiSeries(closes, RSI_PERIOD)
        if (rsiSeries.size < 4) return null
        val rsi = rsiSeries.last()
        val prevRsi = rsiSeries[rsiSeries.lastIndex - 1]
        val rsiDelta = rsi - prevRsi
        val rsiHistory = rsiSeries.takeLast(SPARKLINE_POINTS).map { it.toFloat().coerceIn(0f, 100f) }
        val priceHistory = closes.takeLast(SPARKLINE_POINTS).map { it.toFloat() }

        // 2. EMA(9 / 21 / 50)
        val ema9 = computeEmaSeries(closes, 9).last()
        val ema21 = computeEmaSeries(closes, 21).last()
        val ema50 = computeEmaSeries(closes, min(50, closes.size)).last()
        val emaTrend = when {
            ema9 > ema21 && lastCandle.close >= ema21 * 0.999 -> SignalSide.LONG
            ema9 < ema21 && lastCandle.close <= ema21 * 1.001 -> SignalSide.SHORT
            else -> SignalSide.NEUTRAL
        }

        // 3. MACD(12, 26, 9)
        val ema12Series = computeEmaSeries(closes, 12)
        val ema26Series = computeEmaSeries(closes, 26)
        val macdSeries = ArrayList<Double>(closes.size)
        for (i in closes.indices) {
            macdSeries.add(ema12Series[i] - ema26Series[i])
        }
        val signalSeries = computeEmaSeries(macdSeries, 9)
        val macdLine = macdSeries.last()
        val macdSignal = signalSeries.last()
        val macdHistogram = macdLine - macdSignal
        val macdPrevHistogram = if (macdSeries.size >= 2) {
            macdSeries[macdSeries.lastIndex - 1] - signalSeries[signalSeries.lastIndex - 1]
        } else 0.0

        val macdBias = when {
            macdLine > macdSignal && macdHistogram >= macdPrevHistogram * 0.9 -> SignalSide.LONG
            macdLine < macdSignal && macdHistogram <= macdPrevHistogram * 0.9 -> SignalSide.SHORT
            else -> SignalSide.NEUTRAL
        }

        // 4. VWAP over closed window
        var tpVolSum = 0.0
        var volSum = 0.0
        val vwapWindow = closedCandles.takeLast(min(40, closedCandles.size))
        for (c in vwapWindow) {
            val tp = (c.high + c.low + c.close) / 3.0
            tpVolSum += tp * c.volume
            volSum += c.volume
        }
        val vwap = if (volSum > 0.0) tpVolSum / volSum else lastCandle.close
        val vwapBias = when {
            lastCandle.close > vwap * 1.0002 -> SignalSide.LONG
            lastCandle.close < vwap * 0.9998 -> SignalSide.SHORT
            else -> SignalSide.NEUTRAL
        }

        // 5. Volume surge & rising check
        val avgWindowStart = max(0, volumes.size - 21)
        val avgWindow = volumes.subList(avgWindowStart, volumes.size - 1)
        val avgVol = if (avgWindow.isNotEmpty()) avgWindow.average() else 0.0
        val volumeRatio = if (avgVol > 0.0) lastCandle.volume / avgVol else 0.0
        val volumeRising = lastCandle.volume > prevCandle.volume && volumeRatio >= 1.08
        val lowVolume = volumeRatio < 0.85

        // RSI direction bias (strict 70/30 hard guardrails)
        val rsiBias = when {
            rsi <= 70.0 && rsiDelta > 0.0 -> SignalSide.LONG
            rsi >= 30.0 && rsiDelta < 0.0 -> SignalSide.SHORT
            else -> SignalSide.NEUTRAL
        }

        // 4-of-5 consensus voting (RSI, EMA, MACD, VWAP, Volume supporting candle close direction)
        val lastIsGreen = lastCandle.close >= lastCandle.open
        val lastIsRed = lastCandle.close <= lastCandle.open

        val longVotes = listOf(
            rsiBias == SignalSide.LONG,
            emaTrend == SignalSide.LONG,
            macdBias == SignalSide.LONG,
            vwapBias == SignalSide.LONG,
            volumeRising && lastIsGreen
        ).count { it }

        val shortVotes = listOf(
            rsiBias == SignalSide.SHORT,
            emaTrend == SignalSide.SHORT,
            macdBias == SignalSide.SHORT,
            vwapBias == SignalSide.SHORT,
            volumeRising && lastIsRed
        ).count { it }

        val agreedSide = when {
            longVotes >= 4 && rsi <= 70.0 && longVotes > shortVotes -> SignalSide.LONG
            shortVotes >= 4 && rsi >= 30.0 && shortVotes > longVotes -> SignalSide.SHORT
            else -> SignalSide.NEUTRAL
        }

        // 15-minute move check (strictly last 15 minutes, NOT 24h!)
        val has15mResolution = timeframe == Timeframe.M1 || timeframe == Timeframe.M5 || timeframe == Timeframe.M15
        val lookbackCount = when (timeframe) {
            Timeframe.M1 -> 15
            Timeframe.M5 -> 3
            Timeframe.M15 -> 1
            Timeframe.H1, Timeframe.H4, Timeframe.D1 -> 0
        }
        val move15mPct = if (has15mResolution && lookbackCount > 0) {
            val baseIdx = (lastIdx - lookbackCount + 1).coerceAtLeast(0)
            val baseCandle15m = closedCandles[baseIdx]
            if (baseCandle15m.open > 0.0) {
                ((lastCandle.close - baseCandle15m.open) / baseCandle15m.open) * 100.0
            } else 0.0
        } else {
            0.0
        }
        val isPumped = has15mResolution && move15mPct > MAX_15M_MOVE_PCT
        val isDumped = has15mResolution && move15mPct < -MAX_15M_MOVE_PCT

        // Pullback + closed confirmation candle check
        val recent3 = closedCandles.takeLast(4).dropLast(1)
        val longPullback = recent3.any { c ->
            c.close < c.open || c.low <= ema9 * 1.003 || c.low <= vwap * 1.002
        } && lastCandle.close > lastCandle.open
        val shortPullback = recent3.any { c ->
            c.close > c.open || c.high >= ema9 * 0.997 || c.high >= vwap * 0.998
        } && lastCandle.close < lastCandle.open

        val swingWindow = closedCandles.takeLast(10)
        val swingHigh = swingWindow.maxOf { it.high }
        val swingLow = swingWindow.minOf { it.low }
        val swingRange = swingHigh - swingLow
        val rangePositionPct = if (swingRange > 0.0) {
            ((lastCandle.close - swingLow) / swingRange * 100.0).coerceIn(0.0, 100.0)
        } else 50.0

        val strength = when (agreedSide) {
            SignalSide.LONG -> computeStrength(
                isLong = true,
                votes = longVotes,
                rsi = rsi,
                rsiDelta = rsiDelta,
                ema21 = ema21,
                ema50 = ema50,
                close = lastCandle.close,
                ema9 = ema9,
                vwap = vwap,
                macdHist = macdHistogram,
                macdPrevHist = macdPrevHistogram,
                volumeRatio = volumeRatio,
                volumeRising = volumeRising,
                hasPullback = longPullback,
                notChased = !isPumped
            )
            SignalSide.SHORT -> computeStrength(
                isLong = false,
                votes = shortVotes,
                rsi = rsi,
                rsiDelta = rsiDelta,
                ema21 = ema21,
                ema50 = ema50,
                close = lastCandle.close,
                ema9 = ema9,
                vwap = vwap,
                macdHist = macdHistogram,
                macdPrevHist = macdPrevHistogram,
                volumeRatio = volumeRatio,
                volumeRising = volumeRising,
                hasPullback = shortPullback,
                notChased = !isDumped
            )
            SignalSide.NEUTRAL -> 0
        }

        val antiChasePass = when (agreedSide) {
            SignalSide.LONG -> !isPumped
            SignalSide.SHORT -> !isDumped
            SignalSide.NEUTRAL -> !isPumped && !isDumped
        }
        val pullbackPass = when (agreedSide) {
            SignalSide.LONG -> longPullback
            SignalSide.SHORT -> shortPullback
            SignalSide.NEUTRAL -> false
        }
        val votesCount = when (agreedSide) {
            SignalSide.LONG -> longVotes
            SignalSide.SHORT -> shortVotes
            SignalSide.NEUTRAL -> max(longVotes, shortVotes)
        }

        // READY when 4 of 5 indicators agree AND confidence >= 80% AND not pumped/dumped >3% in 15m
        val isEntryReady = agreedSide != SignalSide.NEUTRAL &&
            votesCount >= 4 &&
            strength >= READY_MIN_CONFIDENCE &&
            antiChasePass

        val statusCode = when {
            isEntryReady -> "READY"
            agreedSide == SignalSide.LONG && rsi > 70.0 -> "RSI>70"
            agreedSide == SignalSide.SHORT && rsi < 30.0 -> "RSI<30"
            agreedSide == SignalSide.LONG && isPumped -> "PUMPED"
            agreedSide == SignalSide.SHORT && isDumped -> "DUMPED"
            agreedSide != SignalSide.NEUTRAL && votesCount >= 4 -> "${votesCount}/5"
            lowVolume -> "LOW VOL"
            else -> "WAIT"
        }

        val gates = listOf(
            GateCheck(
                name = "RSI(14)",
                passed = rsiBias != SignalSide.NEUTRAL && (agreedSide == SignalSide.NEUTRAL || rsiBias == agreedSide),
                detail = "${"%.1f".format(rsi)} (${if (rsiDelta >= 0) "+" else ""}${"%.1f".format(rsiDelta)})" +
                    when {
                        rsi > 70.0 -> " • >70 BLOCK"
                        rsi < 30.0 -> " • <30 BLOCK"
                        else -> " • ${rsiBias.name}"
                    }
            ),
            GateCheck(
                name = "EMA 9/21",
                passed = emaTrend != SignalSide.NEUTRAL && (agreedSide == SignalSide.NEUTRAL || emaTrend == agreedSide),
                detail = emaTrend.name
            ),
            GateCheck(
                name = "MACD",
                passed = macdBias != SignalSide.NEUTRAL && (agreedSide == SignalSide.NEUTRAL || macdBias == agreedSide),
                detail = "${formatSigned(macdHistogram)} • ${macdBias.name}"
            ),
            GateCheck(
                name = "VWAP",
                passed = vwapBias != SignalSide.NEUTRAL && (agreedSide == SignalSide.NEUTRAL || vwapBias == agreedSide),
                detail = when (vwapBias) {
                    SignalSide.LONG -> "Above VWAP (LONG)"
                    SignalSide.SHORT -> "Below VWAP (SHORT)"
                    SignalSide.NEUTRAL -> "At VWAP"
                }
            ),
            GateCheck(
                name = "Volume",
                passed = volumeRising,
                detail = "${"%.2f".format(volumeRatio)}x avg${if (volumeRising) " ↑" else " ↓"}"
            ),
            GateCheck(
                name = "15m Guard",
                passed = antiChasePass,
                detail = if (has15mResolution) {
                    "${if (move15mPct >= 0) "+" else ""}${"%.2f".format(move15mPct)}% in 15m" +
                        when {
                            isPumped -> " • >3% PUMPED"
                            isDumped -> " • <-3% DUMPED"
                            else -> " • OK"
                        }
                } else {
                    "Switch ≤15m for 15m move • OK"
                }
            )
        )

        return TokenAnalysis(
            symbol = symbol,
            timeframe = timeframe,
            rsi = rsi,
            rsiDelta = rsiDelta,
            rsiHistory = rsiHistory,
            priceHistory = priceHistory,
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHistogram = macdHistogram,
            macdPrevHistogram = macdPrevHistogram,
            ema9 = ema9,
            ema21 = ema21,
            ema50 = ema50,
            emaTrend = emaTrend,
            vwap = vwap,
            vwapBias = vwapBias,
            volumeRatio = volumeRatio,
            volumeRising = volumeRising,
            rangePositionPct = rangePositionPct,
            hasPullback = pullbackPass,
            candleConfirmed = pullbackPass,
            signalSide = agreedSide,
            strength = strength.coerceIn(0, 100),
            isEntryReady = isEntryReady,
            statusCode = statusCode,
            gates = gates,
            analyzedAtMs = nowMs,
            rsiBias = rsiBias,
            macdBias = macdBias,
            lastCandleBullish = lastIsGreen,
            move15mPct = move15mPct,
            has15mResolution = has15mResolution,
            votesCount = votesCount
        )
    }

    private fun computeStrength(
        isLong: Boolean,
        votes: Int,
        rsi: Double,
        rsiDelta: Double,
        ema9: Double,
        ema21: Double,
        ema50: Double,
        close: Double,
        vwap: Double,
        macdHist: Double,
        macdPrevHist: Double,
        volumeRatio: Double,
        volumeRising: Boolean,
        hasPullback: Boolean,
        notChased: Boolean
    ): Int {
        // 4/5 consensus starts at 55%; 5/5 starts at 68%
        var score = if (votes >= 5) 68.0 else 55.0

        // RSI momentum & safe zone (+0..8)
        if ((isLong && rsi in 42.0..64.0) || (!isLong && rsi in 36.0..58.0)) score += 5.0 else score += 2.0
        if (abs(rsiDelta) > 0.8) score += 3.0 else score += 1.0

        // EMA stack (+0..6)
        if ((isLong && ema21 >= ema50 * 0.998) || (!isLong && ema21 <= ema50 * 1.002)) score += 4.0
        if ((isLong && close > ema9) || (!isLong && close < ema9)) score += 2.0

        // MACD acceleration (+0..6)
        if ((isLong && macdHist > macdPrevHist) || (!isLong && macdHist < macdPrevHist)) score += 6.0
        else score += 2.0

        // Volume strength (+0..6)
        score += when {
            volumeRatio >= 1.6 && volumeRising -> 6.0
            volumeRatio >= 1.2 && volumeRising -> 4.0
            volumeRising -> 2.0
            else -> 0.0
        }

        // Anti-chase & pullback confirmation (+0..6)
        if (notChased) score += 3.0
        if (hasPullback) score += 3.0

        // VWAP separation (+0..3)
        val vwapDistPct = if (vwap > 0.0) abs(close - vwap) / vwap * 100.0 else 0.0
        if (vwapDistPct in 0.04..2.0) score += 3.0

        return score.toInt().coerceIn(50, 100)
    }

    private fun computeEmaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1.0)
        val out = ArrayList<Double>(values.size)
        var ema = values[0]
        out.add(ema)
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            out.add(ema)
        }
        return out
    }

    private fun computeRsiSeries(closes: List<Double>, period: Int): List<Double> {
        if (closes.size <= period) return emptyList()
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff > 0) gainSum += diff else lossSum += -diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        val rsiOut = ArrayList<Double>(closes.size - period)
        rsiOut.add(rsiFromAvgs(avgGain, avgLoss))

        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            rsiOut.add(rsiFromAvgs(avgGain, avgLoss))
        }
        return rsiOut
    }

    private fun rsiFromAvgs(avgGain: Double, avgLoss: Double): Double {
        if (avgLoss <= 1e-12) return 100.0
        if (avgGain <= 1e-12) return 0.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    private fun formatSigned(value: Double): String {
        val sign = if (value >= 0) "+" else ""
        return when {
            abs(value) >= 100 -> "$sign${"%.1f".format(value)}"
            abs(value) >= 1 -> "$sign${"%.2f".format(value)}"
            abs(value) >= 0.01 -> "$sign${"%.4f".format(value)}"
            else -> "$sign${"%.6f".format(value)}"
        }
    }
}
