package karasu.presentation.component.ink

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.tachiyomi.util.view.InkReveal
import eu.kanade.tachiyomi.util.view.InkShapes
import eu.kanade.tachiyomi.util.view.ink.InkRect
import eu.kanade.tachiyomi.util.view.ink.InkReveals
import karasu.presentation.theme.LocalInkStyle
import karasu.presentation.theme.inkTitleLarge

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
            progress.animateTo(1f, tween((InkReveal.OPEN_S * 1000f).toInt(), easing = LinearEasing))
        }
        val paper = MaterialTheme.colorScheme.surfaceContainer
        val hairline = MaterialTheme.colorScheme.outlineVariant
        Column(
            modifier
                .widthIn(min = 280.dp, max = 560.dp)
                .graphicsLayer {
                    this.shape = InkDialogShape(progress.value)
                    clip = true
                }
                // The paper and its hairline follow the growing card, so its edge has the line
                // on every frame, not loose pieces of the final card's border.
                .drawBehind {
                    val outline = InkDialogShape(progress.value).createOutline(size, layoutDirection, this)
                    drawOutline(outline, paper)
                    // Twice as wide inside the clip: the same 1dp shows along the edge.
                    drawOutline(outline, hairline, style = Stroke(2.dp.toPx()))
                }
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

/**
 * The card growing out of its middle in its own shape ([InkReveals.card], the same frames as a
 * View dialog): its own corners on every frame (rounder only while it is too small for them),
 * its height trailing its width a little. A rounded rectangle on every frame, so the clip holds
 * on every API level.
 */
private class InkDialogShape(private val p: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = InkShapes.DIALOG
        if (p <= 0f) return Outline.Rectangle(Rect(0f, 0f, 0f, 0f))
        val card = InkRect().set(0f, 0f, size.width, size.height, radius)
        val seed = with(density) { 56.dp.toPx() }
        val frame = if (p >= 1f) card else InkReveals.card(p * InkReveal.OPEN_S, card, seed, InkRect())
        if (frame.isEmpty) return Outline.Rectangle(Rect(0f, 0f, 0f, 0f))
        return Outline.Rounded(
            RoundRect(frame.left, frame.top, frame.right, frame.bottom, CornerRadius(frame.radius, frame.radius)),
        )
    }
}

private fun contentAlpha(p: Float): Float {
    val t = ((p - 0.04f) / 0.3f).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}
