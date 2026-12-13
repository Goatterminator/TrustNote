package hu.trustnote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFF2DD4BF)
val Danger = Color(0xFFF87171)

private val Colors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF00201C),
    primaryContainer = Color(0xFF0F3D38),
    onPrimaryContainer = Color(0xFFB2F5EA),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0E1116),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF0E1116),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF1A2029),
    onSurfaceVariant = Color(0xFF9AA4B2),
    surfaceContainerLowest = Color(0xFF0A0D11),
    surfaceContainerLow = Color(0xFF131820),
    surfaceContainer = Color(0xFF161B23),
    surfaceContainerHigh = Color(0xFF1C222C),
    surfaceContainerHighest = Color(0xFF232A35),
    outline = Color(0xFF3A4452),
    outlineVariant = Color(0xFF262D38),
    error = Danger,
    onError = Color(0xFF2B0606),
)

@Composable
fun TrustNoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
