package archx.gui.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.window.Popup

/** Nur noch für den Schriftzug. */
val Outfit = FontFamily(
    Font("fonts/Outfit-Regular.ttf", FontWeight.Normal),
    Font("fonts/Outfit-Medium.ttf", FontWeight.Medium),
    Font("fonts/Outfit-SemiBold.ttf", FontWeight.SemiBold),
    Font("fonts/Outfit-Bold.ttf", FontWeight.Bold),
)

/** Schrift der ganzen Oberfläche. Ziffern laufen über [Digits] gleich breit, damit Werte beim Ziehen nicht springen. */
val Geist = FontFamily(
    Font("fonts/Geist-Regular.ttf", FontWeight.Normal),
    Font("fonts/Geist-Medium.ttf", FontWeight.Medium),
    Font("fonts/Geist-SemiBold.ttf", FontWeight.SemiBold),
)
const val Digits = "tnum"

/** Material nur für Menüs und Fokus, alles andere zeichnet die [Palette]. */
@Composable
fun ArchXTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme = darkColorScheme(
            surface = Palette.Popup,
            surfaceContainer = Palette.Popup,
            surfaceContainerHigh = Palette.Popup,
            onSurface = Palette.TextHi,
            background = Palette.Bg,
            primary = Palette.Brand,
        ),
        typography = base.copy(
            bodyLarge = base.bodyLarge.copy(fontFamily = Geist),
            bodyMedium = base.bodyMedium.copy(fontFamily = Geist),
            bodySmall = base.bodySmall.copy(fontFamily = Geist),
            labelLarge = base.labelLarge.copy(fontFamily = Geist),
            labelMedium = base.labelMedium.copy(fontFamily = Geist),
            labelSmall = base.labelSmall.copy(fontFamily = Geist),
            titleMedium = base.titleMedium.copy(fontFamily = Geist),
        ),
    ) {
        // bewusst ersetzt statt gemischt: Material gibt sonst jedem Text 24sp Zeilenhöhe und Sperrung mit
        CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = Geist, fontFeatureSettings = Digits), content = content)
    }
}
