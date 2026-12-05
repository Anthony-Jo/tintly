package io.github.anthonyjo.tintly.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TintlyColors = darkColorScheme(
    primary = Color(0xFFFFD54F),
    onPrimary = Color.Black,
    background = Color.Black,
    surface = Color.Black,
)

@Composable
fun TintlyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TintlyColors, content = content)
}
