package fr.kurzawa.abeille.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFFF0A202),
    onPrimary = Color(0xFF2B1A00),
    primaryContainer = Color(0xFFFFE3A3),
    onPrimaryContainer = Color(0xFF2B1A00),
    secondary = Color(0xFF7A5A1E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6E2BC),
    onSecondaryContainer = Color(0xFF2A1C04),
    background = Color(0xFFFFF9F0),
    onBackground = Color(0xFF221A0E),
    surface = Color(0xFFFFF9F0),
    onSurface = Color(0xFF221A0E),
    surfaceVariant = Color(0xFFF1E4CC),
    onSurfaceVariant = Color(0xFF5C4E3A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF4E2),
    surfaceContainer = Color(0xFFFBEFD9),
    surfaceContainerHigh = Color(0xFFF6E8CD),
    surfaceContainerHighest = Color(0xFFF0E1C3),
    outline = Color(0xFF8A7A63),
    outlineVariant = Color(0xFFDCCCAE),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB82E),
    onPrimary = Color(0xFF2B1A00),
    primaryContainer = Color(0xFF4A3300),
    onPrimaryContainer = Color(0xFFFFE0A0),
    secondary = Color(0xFFE2C48C),
    onSecondary = Color(0xFF3E2D07),
    secondaryContainer = Color(0xFF574316),
    onSecondaryContainer = Color(0xFFFFE0A8),
    background = Color(0xFF16120C),
    onBackground = Color(0xFFEEE3D2),
    surface = Color(0xFF16120C),
    onSurface = Color(0xFFEEE3D2),
    surfaceVariant = Color(0xFF4D4436),
    onSurfaceVariant = Color(0xFFD2C4AC),
    surfaceContainerLowest = Color(0xFF110D08),
    surfaceContainerLow = Color(0xFF1E1912),
    surfaceContainer = Color(0xFF231D15),
    surfaceContainerHigh = Color(0xFF2D261C),
    surfaceContainerHighest = Color(0xFF383026),
    outline = Color(0xFF9C8F7A),
    outlineVariant = Color(0xFF4D4436),
)

/** Vert « connecté », lisible sur les deux fonds. */
@Composable
fun successColor(): Color = if (isSystemInDarkTheme()) Color(0xFF73D49B) else Color(0xFF2E8B57)

/**
 * Boutons texte en brun miel : le miel de `primary` ne fait que 2:1 sur le fond crème,
 * illisible pour du texte ; `secondary` dépasse 4,5:1 sur toutes les surfaces, clair comme sombre.
 */
@Composable
fun linkColors(): ButtonColors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary)

@Composable
fun AbeilleTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
