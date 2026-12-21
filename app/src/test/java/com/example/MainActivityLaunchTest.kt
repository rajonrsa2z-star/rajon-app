package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.engine.IndicatorEngine
import com.example.data.model.Candle
import com.example.data.model.SymbolMeta
import com.example.data.model.Timeframe
import com.example.data.network.BinanceApiClient
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun allTabsAndWhatsAppRenderCleanly() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("emergency_panic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("auto_trade_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("whatsapp_button").assertIsDisplayed()

        // Verify POS tab renders with WhatsApp footer
        composeRule.onNodeWithTag("nav_pos").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("whatsapp_button").assertIsDisplayed()

        // Verify SET tab renders with leverage buttons & WhatsApp footer
        composeRule.onNodeWithTag("nav_set").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lev_20x").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("whatsapp_button").assertIsDisplayed()

        // Verify Formatters & IndicatorEngine
        assertTrue(Formatters.formatClock(System.currentTimeMillis()).contains(":"))
        val candles = (0 until 60).map { i ->
            val p = 100.0 + i * 0.5
            Candle(i * 60_000L, p, p + 1.0, p - 0.5, p + 0.4, 1000.0 + i * 20)
        }
        val analysis = IndicatorEngine.analyze("BTCUSDT", Timeframe.M5, candles)
        assertNotNull(analysis)
    }

    @Test
    fun precisionRoundingMatchesBinanceRules() {
        val injMeta = SymbolMeta(
            symbol = "INJUSDT",
            baseAsset = "INJ",
            quoteAsset = "USDT",
            stepSize = 0.1,
            tickSize = 0.001,
            quantityPrecision = 1,
            pricePrecision = 3,
            minQty = 0.1,
            minNotional = 5.0,
            stepSizeStr = "0.1",
            tickSizeStr = "0.001",
            hasExchangeFilters = true
        )
        assertEquals("12.3", BinanceApiClient.formatQuantityToStepStatic(12.399, injMeta))
        assertEquals("24.568", BinanceApiClient.formatPriceToTickStatic(24.5678, injMeta))

        val trxMeta = SymbolMeta(
            symbol = "TRXUSDT",
            baseAsset = "TRX",
            quoteAsset = "USDT",
            stepSize = 1.0,
            tickSize = 0.00001,
            quantityPrecision = 0,
            pricePrecision = 5,
            minQty = 1.0,
            minNotional = 5.0,
            stepSizeStr = "1",
            tickSizeStr = "0.00001",
            hasExchangeFilters = true
        )
        assertEquals("1234", BinanceApiClient.formatQuantityToStepStatic(1234.987, trxMeta))
        assertEquals("0.24568", BinanceApiClient.formatPriceToTickStatic(0.245678, trxMeta))

        // SAPIENUSDT example: LOT_SIZE stepSize=0.1, MARKET_LOT_SIZE stepSize=1, quantityPrecision=0, tickSize=0.0001
        val sapienMeta = SymbolMeta(
            symbol = "SAPIENUSDT",
            baseAsset = "SAPIEN",
            quoteAsset = "USDT",
            stepSize = 0.1,
            tickSize = 0.0001,
            quantityPrecision = 0,
            pricePrecision = 4,
            minQty = 1.0,
            minNotional = 5.0,
            stepSizeStr = "0.1",
            tickSizeStr = "0.0001",
            hasExchangeFilters = true,
            marketStepSizeStr = "1",
            marketMinQty = 1.0
        )
        assertEquals("123", BinanceApiClient.formatQuantityToStepStatic(123.45600000001, sapienMeta))
        assertEquals("0.0812", BinanceApiClient.formatPriceToTickStatic(0.08123456, sapienMeta))

        // MUBARAKUSDT example: stepSize=1, quantityPrecision=0, tickSize=0.00001, pricePrecision=5
        val mubarakMeta = SymbolMeta(
            symbol = "MUBARAKUSDT",
            baseAsset = "MUBARAK",
            quoteAsset = "USDT",
            stepSize = 1.0,
            tickSize = 0.00001,
            quantityPrecision = 0,
            pricePrecision = 5,
            minQty = 1.0,
            minNotional = 5.0,
            stepSizeStr = "1",
            tickSizeStr = "0.00001",
            hasExchangeFilters = true,
            marketStepSizeStr = "1",
            marketMinQty = 1.0
        )
        assertEquals("485", BinanceApiClient.formatQuantityToStepStatic(485.99999999999, mubarakMeta))
        assertEquals("0.04123", BinanceApiClient.formatPriceToTickStatic(0.0412349, mubarakMeta))
        // Price rounding for potential TP/SL prices
        assertEquals("0.04251", BinanceApiClient.formatPriceToTickStatic(0.0425144, mubarakMeta))
        assertEquals("0.03988", BinanceApiClient.formatPriceToTickStatic(0.039876, mubarakMeta))
    }

    @Test
    fun appResourcesValid() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val logoRes = ctx.resources.getIdentifier("rajon_rs_logo", "drawable", ctx.packageName)
        assertTrue("rajon_rs_logo drawable must exist", logoRes != 0)
    }
}
