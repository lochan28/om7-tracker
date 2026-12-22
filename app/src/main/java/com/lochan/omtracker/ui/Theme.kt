package com.lochan.omtracker.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lochan.omtracker.R

/** On, or following something. Red is only ever recording. */
val Accent = Color(0xFF7DD3FC)
val Warn = Color(0xFFFBBF24)
val Danger = Color(0xFFEF4444)
/** Text and icons on top of [Accent]. */
val Ink = Color(0xFF0B1220)
val Panel = Color(0x99121619)
val PanelSolid = Color(0xFF15171B)
val PageFill = Color(0xFF0D0F12)
val SheetFill = Color(0xFF15181C)
val GroupFill = Color(0xFF1A1D22)
val TileFill = Color(0xFF262A30)
val SubText = Color(0xFFA9B0B8)

/** Barlow, SIL Open Font License (app/licenses/Barlow-OFL.txt). */
private val Barlow = FontFamily(
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

private fun type(size: Int, weight: FontWeight = FontWeight.Medium) =
    TextStyle(fontFamily = Barlow, fontWeight = weight, fontSize = size.sp, lineHeight = 1.25.em)

@Composable
fun OMTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.Black,
            secondary = Color(0xFF60A5FA),
            background = Color.Black,
            surface = PanelSolid,
            onSurface = Color.White,
        ),
        typography = Typography(
            bodyLarge = type(16), bodyMedium = type(14), bodySmall = type(13),
            labelLarge = type(15, FontWeight.SemiBold), labelMedium = type(13, FontWeight.SemiBold), labelSmall = type(12, FontWeight.SemiBold),
        ),
        content = content,
    )
}
