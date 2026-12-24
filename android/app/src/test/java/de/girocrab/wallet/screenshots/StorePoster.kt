package de.girocrab.wallet.screenshots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class PosterStyle {
    Brand,
    Paper,
}

private val BrandTop = Color(0xFF129874)
private val BrandMid = Color(0xFF0B6A51)
private val BrandBottom = Color(0xFF063A2E)

private val PaperBackground = Color(0xFFF4F8F6)
private val PaperTint = Color(0xFFD6F1E7)
private val PaperInk = Color(0xFF063A2E)
private val PaperSubtitle = Color(0xFF3A574F)

private val PhoneBezelOuter = Color(0xFF13181C)
private val PhoneBezelRim = Color(0xFF2D373E)
private val PhoneButtonColor = Color(0xFF1E262C)

/**
 * Store screenshot poster designed for a 360dp x 640dp canvas (1080x1920 px at xxhdpi / 3x).
 * Modeled after clean editorial Play Store / F-Droid posters with a crisp Android phone bezel
 * and live rendered CashFolio Compose screens.
 */
@Composable
fun StorePoster(
    headline: String,
    subtitle: String,
    style: PosterStyle,
    statusBarColor: Color = Color(0xFFF3F6F9),
    statusBarTime: String = "9:41",
    screen: @Composable () -> Unit,
) {
    val onBrand = style == PosterStyle.Brand
    val headlineColor = if (onBrand) Color.White else PaperInk
    val subtitleColor = if (onBrand) Color(0xFFE4F7F0) else PaperSubtitle

    Box(
        modifier = Modifier
            .size(width = 360.dp, height = 640.dp)
            .testTag("poster_root")
            .background(
                brush = if (onBrand) {
                    Brush.linearGradient(
                        colors = listOf(BrandTop, BrandMid, BrandBottom),
                        start = Offset(0f, 0f),
                        end = Offset(1080f, 1920f),
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(PaperBackground, Color(0xFFECF4F1)),
                    )
                },
            ),
    ) {
        // Subtle radial glow + fine dot grid backdrop
        PosterBackdrop(onBrand = onBrand)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 20.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Editorial headline & subtitle
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = headline,
                    color = headlineColor,
                    fontSize = 26.sp,
                    lineHeight = 29.sp,
                    letterSpacing = (-0.5).sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    color = subtitleColor,
                    fontSize = 12.5.sp,
                    lineHeight = 16.5.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 304.dp),
                )
            }

            Spacer(Modifier.height(14.dp))

            // Full Android phone shell (rounded corners & side buttons visible)
            AndroidPhoneShell(
                onBrand = onBrand,
                statusBarColor = statusBarColor,
                statusBarTime = statusBarTime,
                screen = screen,
            )
        }
    }
}

@Composable
private fun PosterBackdrop(onBrand: Boolean) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        // Top-left soft emerald/white glow
        val topGlowCenter = Offset(size.width * 0.22f, size.height * 0.14f)
        val topGlowRadius = size.width * 0.85f
        drawCircle(
            brush = Brush.radialGradient(
                colors = if (onBrand) {
                    listOf(Color.White.copy(alpha = 0.15f), Color.Transparent)
                } else {
                    listOf(PaperTint.copy(alpha = 0.85f), Color.Transparent)
                },
                center = topGlowCenter,
                radius = topGlowRadius,
            ),
            radius = topGlowRadius,
            center = topGlowCenter,
        )

        // Soft behind-phone glow so the shell has depth
        val centerGlow = Offset(size.width * 0.5f, size.height * 0.56f)
        val centerRadius = size.width * 0.72f
        drawCircle(
            brush = Brush.radialGradient(
                colors = if (onBrand) {
                    listOf(Color(0xFF30D5A0).copy(alpha = 0.16f), Color.Transparent)
                } else {
                    listOf(PaperTint.copy(alpha = 0.7f), Color.Transparent)
                },
                center = centerGlow,
                radius = centerRadius,
            ),
            radius = centerRadius,
            center = centerGlow,
        )

        // Subtle dot grid
        val dotColor = if (onBrand) {
            Color.White.copy(alpha = 0.075f)
        } else {
            BrandMid.copy(alpha = 0.06f)
        }
        val step = 14.dp.toPx()
        val dotRadius = 1.dp.toPx()
        var y = step
        while (y < size.height) {
            var x = step
            while (x < size.width) {
                drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

@Composable
private fun AndroidPhoneShell(
    onBrand: Boolean,
    statusBarColor: Color,
    statusBarTime: String,
    screen: @Composable () -> Unit,
) {
    val shellWidth = 248.dp
    val shellHeight = 492.dp
    val bezelThickness = 6.dp
    val innerWidth = shellWidth - bezelThickness * 2 // 236dp
    val outerCorner = 32.dp
    val innerCorner = outerCorner - bezelThickness // strictly concentric 26dp

    // Target realistic Android phone width (392dp Pixel logical width) scaled cleanly via LocalDensity
    val targetLogicalWidthDp = 392f
    val scaleFactor = innerWidth.value / targetLogicalWidthDp

    Box(
        modifier = Modifier
            .width(shellWidth + 6.dp)
            .height(shellHeight),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle hardware side buttons (right edge: volume + power)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-1).dp, y = 84.dp)
                .width(3.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                .background(PhoneButtonColor),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-1).dp, y = 132.dp)
                .width(3.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                .background(PhoneButtonColor),
        )

        // Phone body with elevation shadow + dark metallic bezel
        Box(
            modifier = Modifier
                .size(width = shellWidth, height = shellHeight)
                .shadow(
                    elevation = if (onBrand) 28.dp else 20.dp,
                    shape = RoundedCornerShape(outerCorner),
                    ambientColor = Color.Black.copy(alpha = if (onBrand) 0.55f else 0.30f),
                    spotColor = Color.Black.copy(alpha = if (onBrand) 0.60f else 0.35f),
                )
                .clip(RoundedCornerShape(outerCorner))
                .background(PhoneBezelOuter)
                .border(
                    width = 1.2.dp,
                    color = PhoneBezelRim,
                    shape = RoundedCornerShape(outerCorner),
                )
                .padding(bezelThickness),
        ) {
            // Clipped inner phone display (clip in parent density so innerCorner is strictly concentric)
            val parentDensity = LocalDensity.current
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(innerCorner)),
            ) {
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = parentDensity.density * scaleFactor,
                        fontScale = parentDensity.fontScale,
                    ),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                AndroidStatusBar(
                                    time = statusBarTime,
                                    backgroundColor = statusBarColor,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                ) {
                                    screen()
                                }
                            }

                            // Bottom Android gesture navigation pill
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 7.dp)
                                    .width(112.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color(0xFF1A1F24).copy(alpha = 0.65f)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AndroidStatusBar(
    time: String,
    backgroundColor: Color,
) {
    val ink = Color(0xFF181C20)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .background(backgroundColor)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Centered punch-hole camera
        Box(
            modifier = Modifier
                .size(13.dp)
                .clip(CircleShape)
                .background(Color(0xFF0A0D10))
                .border(1.dp, Color(0xFF232A30), CircleShape),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = time,
                color = ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SignalBarsIcon(color = ink)
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(15.dp),
                )
                BatteryIcon(color = ink)
            }
        }
    }
}

@Composable
private fun SignalBarsIcon(color: Color) {
    Canvas(modifier = Modifier.size(width = 15.dp, height = 11.dp)) {
        val barCount = 4
        val barWidth = size.width / (barCount * 2 - 1)
        for (i in 0 until barCount) {
            val h = size.height * (0.35f + 0.215f * i)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * barWidth * 2f, size.height - h),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
    }
}

@Composable
private fun BatteryIcon(color: Color) {
    Canvas(modifier = Modifier.size(width = 22.dp, height = 11.dp)) {
        val stroke = 1.1.dp.toPx()
        val bodyWidth = size.width - 3.dp.toPx()
        drawRoundRect(
            color = color.copy(alpha = 0.45f),
            topLeft = Offset(0f, 0f),
            size = Size(bodyWidth, size.height),
            cornerRadius = CornerRadius(2.5.dp.toPx()),
            style = Stroke(width = stroke),
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(1.8.dp.toPx(), 1.8.dp.toPx()),
            size = Size((bodyWidth - 3.6.dp.toPx()) * 0.84f, size.height - 3.6.dp.toPx()),
            cornerRadius = CornerRadius(1.2.dp.toPx()),
        )
        drawRoundRect(
            color = color.copy(alpha = 0.45f),
            topLeft = Offset(bodyWidth + 1.dp.toPx(), size.height * 0.28f),
            size = Size(2.dp.toPx(), size.height * 0.44f),
            cornerRadius = CornerRadius(1.dp.toPx()),
        )
    }
}
