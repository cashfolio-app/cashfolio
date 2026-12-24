package de.girocrab.wallet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.width
import de.girocrab.wallet.core.DailyBalance
import de.girocrab.wallet.ui.components.BalanceTrendChart
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

@OptIn(ExperimentalTestApi::class)
class ChartBubbleTest {
    @Test
    fun touchingAChartMovesNothingAndKeepsThePointVisible() = runDesktopComposeUiTest(width = 360, height = 260) {
        val balances = (1..28).map { DailyBalance("2026-11-${it.toString().padStart(2, '0')}", 1_000_000L + it * 40_000L) }
        setContent {
            Column {
                BalanceTrendChart(balances, false, Modifier.fillMaxWidth().testTag("chart"))
                Text("below", Modifier.testTag("below"))
            }
        }
        val before = onNodeWithTag("below").getBoundsInRoot()
        for (share in listOf(0.2f, 0.5f, 0.97f)) {
            onNodeWithTag("chart").performTouchInput { click(Offset(width * share, height * 0.4f)) }
            mainClock.advanceTimeBy(500)
            waitForIdle()
            val bubble = onNodeWithTag("chart-bubble").getBoundsInRoot()
            assertEquals(before, onNodeWithTag("below").getBoundsInRoot(), "Nothing may move at $share")
            val touched = onNodeWithTag("chart").getBoundsInRoot().width * share
            assertTrue(touched < bubble.left || touched > bubble.right, "The bubble covers the point at $share")
            assertTrue(bubble.right <= onNodeWithTag("chart").getBoundsInRoot().right, "The bubble leaves the chart at $share")
            val png = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes
            File("build/ios-style").apply { mkdirs() }.resolve("review-bubble-${(share * 100).toInt()}.png").writeBytes(png)
        }
    }
}
