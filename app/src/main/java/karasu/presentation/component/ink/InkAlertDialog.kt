package karasu.presentation.component.ink

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import karasu.presentation.theme.LocalInkStyle
import karasu.presentation.theme.inkTitleLarge
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Sumi: the Compose dialogs (settings choices, confirmations) on the same raised paper as the view
 * dialogs, opened by a blot of ink from the middle, with the title in the brush serif. Same
 * parameters as Material's AlertDialog; outside the ink theme it is that dialog.
 */
@Composable
fun InkAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = AlertDialogDefaults.containerColor,
    properties: DialogProperties = DialogProperties(),
) {
    if (!LocalInkStyle.current) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            containerColor = containerColor,
            properties = properties,
        )
        return
    }
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            progress.animateTo(1f, tween(640, easing = LinearEasing))
        }
        val shape = RoundedCornerShape(28.dp)
        Column(
            modifier
                .widthIn(min = 280.dp, max = 560.dp)
                .graphicsLayer {
                    this.shape = InkDialogShape(progress.value)
                    clip = true
                }
                .background(MaterialTheme.colorScheme.surfaceContainer, shape)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape)
                .padding(24.dp),
        ) {
            Column(Modifier.graphicsLayer { alpha = contentAlpha(progress.value) }) {
                if (icon != null) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.secondary) {
                        Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)) { icon() }
                    }
                }
                if (title != null) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        ProvideTextStyle(MaterialTheme.typography.inkTitleLarge) {
                            Box(
                                Modifier
                                    .padding(bottom = 16.dp)
                                    .align(if (icon == null) Alignment.Start else Alignment.CenterHorizontally),
                            ) { title() }
                        }
                    }
                }
                if (text != null) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                            Box(
                                Modifier
                                    .weight(1f, fill = false)
                                    .padding(bottom = 24.dp)
                                    .align(Alignment.Start),
                            ) { text() }
                        }
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                }
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                    ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // The way out in a quiet grey, the answer in the accent, so an action
                            // like Remove never looks the same as Cancel.
                            if (dismissButton != null) {
                                val quiet = MaterialTheme.colorScheme.onSurfaceVariant
                                MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = quiet)) {
                                    CompositionLocalProvider(LocalContentColor provides quiet) { dismissButton() }
                                }
                            }
                            confirmButton()
                        }
                    }
                }
            }
        }
    }
}

/** A round blot in the middle that stretches into the card, its height trailing its width. */
private class InkDialogShape(private val p: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (p <= 0f) return Outline.Rectangle(Rect(0f, 0f, 0f, 0f))
        if (p >= 1f) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        val seed = with(density) { 48.dp.toPx() }
        val radius = with(density) { 28.dp.toPx() }
        val w = size.width
        val h = size.height
        val ww = min(w, seed + (w - seed) * spring(p))
        val hh = min(h, seed + (h - seed) * spring(max(0f, p * 1.08f - 0.08f)))
        val r = min(min(ww, hh) / 2f, radius + (min(ww, hh) / 2f - radius) * (1f - ease(p)))
        val left = (w - ww) / 2f
        val top = (h - hh) / 2f
        return Outline.Generic(Path().apply { addRoundRect(RoundRect(left, top, left + ww, top + hh, CornerRadius(r, r))) })
    }
}

private fun contentAlpha(p: Float): Float {
    val t = ((p - 0.14f) / 0.3f).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

private fun ease(p: Float) = 1f - (1f - p.coerceIn(0f, 1f)).pow(3)

private fun spring(p: Float): Float {
    if (p <= 0f) return 0f
    if (p >= 1f) return 1f
    val wave = 1f - exp(-5.2f * p) * cos(9.5f * p)
    // Once at full size it never dips below it again, or the card would shrink for a few
    // frames and show what is behind its edge.
    return if (p >= 0.16534698f) max(1f, wave) else wave
}
