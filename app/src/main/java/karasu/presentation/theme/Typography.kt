package karasu.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

val Typography.header: TextStyle
    @Composable
    get() = bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
    )

/**
 * Title styles in the theme's title face (Zen Kaku Gothic New under the ink look). Under themes without their
 * own face they are identical to the Material title styles, so they are safe to use everywhere.
 */
val Typography.inkTitleLarge: TextStyle
    get() = titleLarge.copy(fontFamily = headlineSmall.fontFamily)

val Typography.inkTitleMedium: TextStyle
    get() = titleMedium.copy(fontFamily = headlineSmall.fontFamily)

val Typography.inkTitleSmall: TextStyle
    get() = titleSmall.copy(fontFamily = headlineSmall.fontFamily)
