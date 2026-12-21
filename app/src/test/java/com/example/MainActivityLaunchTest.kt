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
import com.example.data.model.Timeframe
import com.example.util.Formatters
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
    fun appResourcesValid() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val logoRes = ctx.resources.getIdentifier("rajon_rs_logo", "drawable", ctx.packageName)
        assertTrue("rajon_rs_logo drawable must exist", logoRes != 0)
    }
}
