package com.projectmediapro.app.editor

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin


internal data class PreviewEyedropperRequest(
    val initialArgb: Long,
    val onPicked: (Long) -> Unit,
    val onCancel: () -> Unit,
)

/**
 * Global editor-scoped eyedropper launcher provided by [EditorLandscapeWorkspace].
 * Any [StudioColorWheelDialog] or compact color subpage (e.g. Chroma Key) can invoke this
 * to let the user drag/tap directly over the live layer preview to sample an exact pixel color.
 */
internal val LocalPreviewColorSampler = staticCompositionLocalOf<((Long, (Long) -> Unit, () -> Unit) -> Unit)?> { null }

/**
 * Reusable circular rainbow trigger button used alongside preset color swatches across
 * Shape Studio, Text Studio, Canvas Background, and Layer Effects.
 */
@Composable
internal fun StudioCustomColorButton(
    selectedArgb: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    val rainbow = remember {
        listOf(
            Color(0xFFFF3B30),
            Color(0xFFFFCC00),
            Color(0xFF34C759),
            Color(0xFF00C7BE),
            Color(0xFF007AFF),
            Color(0xFFAF52DE),
            Color(0xFFFF2D55),
            Color(0xFFFF3B30),
        )
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.sweepGradient(rainbow))
            .border(width = 1.5.dp, color = Color.White.copy(alpha = 0.85f), shape = CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.48f)
                .clip(CircleShape)
                .background(Color(selectedArgb.toInt()))
                .border(width = 1.dp, color = Color.Black.copy(alpha = 0.65f), shape = CircleShape),
        )
    }
}

/**
 * Shared circular HSV color wheel dialog returning an opaque ARGB [Long] (`0xFFRRGGBB`).
 */
@Composable
internal fun StudioColorWheelDialog(
    title: String,
    initialArgb: Long,
    onDismiss: () -> Unit,
    onColorSelected: (Long) -> Unit,
) {
    val initialHsv = remember(initialArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialArgb.toInt(), it) }
    }
    var hue by remember(initialArgb) { mutableFloatStateOf(initialHsv[0].coerceIn(0f, 360f)) }
    var saturation by remember(initialArgb) { mutableFloatStateOf(initialHsv[1].coerceIn(0f, 1f)) }
    var value by remember(initialArgb) { mutableFloatStateOf(initialHsv[2].coerceIn(0f, 1f)) }

    val selectedInt = remember(hue, saturation, value) {
        AndroidColor.HSVToColor(0xFF, floatArrayOf(hue, saturation, value))
    }
    val selectedLong = remember(selectedInt) {
        selectedInt.toLong() and 0xFFFFFFFFL
    }
    val hexLabel = remember(selectedInt) {
        String.format("#%06X", selectedInt and 0xFFFFFF)
    }

    val wheelColors = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000),
        )
    }

    val previewSampler = LocalPreviewColorSampler.current
    var waitingForPreviewPick by remember { mutableStateOf(false) }

    if (!waitingForPreviewPick) Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = EditorStudioTokens.ChromePanel,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, EditorStudioTokens.BorderStrong, RoundedCornerShape(16.dp)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EditorStudioTokens.TextPrimary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (previewSampler != null) {
                            Surface(
                                onClick = {
                                    waitingForPreviewPick = true
                                    previewSampler(
                                        selectedLong,
                                        { pickedArgb ->
                                            val hsv = FloatArray(3)
                                            AndroidColor.colorToHSV(pickedArgb.toInt(), hsv)
                                            hue = hsv[0].coerceIn(0f, 360f)
                                            saturation = hsv[1].coerceIn(0f, 1f)
                                            value = hsv[2].coerceIn(0f, 1f)
                                            waitingForPreviewPick = false
                                            onColorSelected(pickedArgb)
                                        },
                                        { waitingForPreviewPick = false },
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = EditorStudioTokens.ChromeElevated,
                                modifier = Modifier.border(
                                    1.dp,
                                    EditorStudioTokens.SelectionGold.copy(alpha = 0.75f),
                                    RoundedCornerShape(8.dp),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Colorize,
                                        contentDescription = "Pick from preview",
                                        tint = EditorStudioTokens.SelectionGold,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Pick",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EditorStudioTokens.TextPrimary,
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(selectedInt))
                                .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                        )
                        Text(
                            text = hexLabel,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = EditorStudioTokens.TextSecondary,
                        )
                    }
                }

                // Circular HSV Color Wheel
                Canvas(
                    modifier = Modifier
                        .size(210.dp)
                        .aspectRatio(1f)
                        .pointerInput(Unit) {
                            fun updateFromOffset(offset: Offset) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val radius = minOf(cx, cy).coerceAtLeast(1f)
                                val dx = offset.x - cx
                                val dy = offset.y - cy
                                val dist = hypot(dx, dy).coerceAtMost(radius)
                                val angleDeg = ((atan2(dy, dx) * 180.0 / PI) + 360.0) % 360.0
                                hue = angleDeg.toFloat()
                                saturation = (dist / radius).coerceIn(0f, 1f)
                            }
                            detectTapGestures { offset -> updateFromOffset(offset) }
                        }
                        .pointerInput(Unit) {
                            fun updateFromOffset(offset: Offset) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val radius = minOf(cx, cy).coerceAtLeast(1f)
                                val dx = offset.x - cx
                                val dy = offset.y - cy
                                val dist = hypot(dx, dy).coerceAtMost(radius)
                                val angleDeg = ((atan2(dy, dx) * 180.0 / PI) + 360.0) % 360.0
                                hue = angleDeg.toFloat()
                                saturation = (dist / radius).coerceIn(0f, 1f)
                            }
                            detectDragGestures { change, _ ->
                                change.consume()
                                updateFromOffset(change.position)
                            }
                        },
                ) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Base hue sweep wheel
                    drawCircle(
                        brush = Brush.sweepGradient(wheelColors, center = center),
                        radius = radius,
                        center = center,
                    )
                    // Radial white center for saturation
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, Color.Transparent),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                    // Brightness dimming overlay
                    if (value < 0.999f) {
                        drawCircle(
                            color = Color.Black.copy(alpha = (1f - value).coerceIn(0f, 1f)),
                            radius = radius,
                            center = center,
                        )
                    }
                    // Subtle outer border
                    drawCircle(
                        color = Color.White.copy(alpha = 0.28f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )

                    // Active thumb indicator
                    val rad = (hue * PI / 180.0).toFloat()
                    val thumbX = center.x + cos(rad) * (saturation * radius)
                    val thumbY = center.y + sin(rad) * (saturation * radius)
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.6f),
                        radius = 10.dp.toPx(),
                        center = Offset(thumbX, thumbY),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                    drawCircle(
                        color = Color(selectedInt),
                        radius = 8.dp.toPx(),
                        center = Offset(thumbX, thumbY),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 8.5.dp.toPx(),
                        center = Offset(thumbX, thumbY),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }

                // Brightness slider
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Brightness",
                            fontSize = 11.sp,
                            color = EditorStudioTokens.TextSecondary,
                        )
                        Text(
                            text = "${(value * 100f).roundToInt()}%",
                            fontSize = 11.sp,
                            color = EditorStudioTokens.TextSecondary,
                        )
                    }
                    Slider(
                        value = value,
                        onValueChange = { value = it.coerceIn(0f, 1f) },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(selectedInt),
                        ),
                        modifier = Modifier.fillMaxWidth().height(28.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = EditorStudioTokens.TextSecondary)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = { onColorSelected(selectedLong) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EditorStudioTokens.AccentExport,
                            contentColor = Color.White,
                        ),
                    ) {
                        Text("Apply")
                    }
                }
            }
        }
    }
}
