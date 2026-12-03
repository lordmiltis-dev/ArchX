package archx.gui.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.ProvideTextStyle

val Outfit = FontFamily(
    Font("fonts/Outfit-Regular.ttf", FontWeight.Normal),
    Font("fonts/Outfit-Medium.ttf", FontWeight.Medium),
    Font("fonts/Outfit-SemiBold.ttf", FontWeight.SemiBold),
    Font("fonts/Outfit-Bold.ttf", FontWeight.Bold),
)

/** Material nur für Menüs und Fokus, alles andere zeichnet die [Palette]. */
@Composable
fun ArchXTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme = darkColorScheme(
            surface = Palette.Strip,
            surfaceContainer = Palette.Strip,
            surfaceContainerHigh = Palette.Strip,
            onSurface = Palette.TextHi,
            background = Palette.Bg,
            primary = Palette.Accent,
        ),
        typography = base.copy(
            bodyLarge = base.bodyLarge.copy(fontFamily = Outfit),
            bodyMedium = base.bodyMedium.copy(fontFamily = Outfit),
            bodySmall = base.bodySmall.copy(fontFamily = Outfit),
            labelLarge = base.labelLarge.copy(fontFamily = Outfit),
            labelMedium = base.labelMedium.copy(fontFamily = Outfit),
            labelSmall = base.labelSmall.copy(fontFamily = Outfit),
            titleMedium = base.titleMedium.copy(fontFamily = Outfit),
        ),
    ) { ProvideTextStyle(TextStyle(fontFamily = Outfit), content) }
}
