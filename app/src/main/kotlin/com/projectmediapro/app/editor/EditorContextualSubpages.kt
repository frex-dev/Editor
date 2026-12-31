package com.projectmediapro.app.editor

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectmediapro.core.model.AudioEnhanceConfig
import com.projectmediapro.core.model.Clip
import com.projectmediapro.core.model.ClipAnimationConfig
import com.projectmediapro.core.model.ClipAnimationEvaluator
import com.projectmediapro.core.model.ClipCrop
import com.projectmediapro.core.model.ClipInAnimation
import com.projectmediapro.core.model.ClipLoopAnimation
import com.projectmediapro.core.model.ClipOutAnimation
import com.projectmediapro.core.model.ClipTransition
import com.projectmediapro.core.model.ClipVisualEffects
import com.projectmediapro.core.model.MorphShapeConfig
import com.projectmediapro.core.model.MorphShapePreset
import com.projectmediapro.core.model.OverlayBlendMode
import com.projectmediapro.core.model.OverlayVisualStyle
import com.projectmediapro.core.model.PanZoomConfig
import com.projectmediapro.core.model.SpeedRampEvaluator
import com.projectmediapro.core.model.SpeedRampPreset
import com.projectmediapro.core.model.TimelineSanitizer
import com.projectmediapro.core.model.TrackType
import com.projectmediapro.core.model.VideoFilterPreset
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Navigation pages rendered strictly INSIDE the right-side contextual editing menu so
 * editing never pops extra floating dialogs over the preview.
 */
enum class ContextualSubpage(val title: String) {
    ROOT("Tools"),
    TRIM("Trim"),
    COPY("Copy"),
    VOLUME("Volume & EQ"),
    EFFECTS_HUB("Effects"),
    ADJUSTMENTS("Adjustments"),
    FILTERS("Filters"),
    FX("FX Effects"),
    ANIMATION("Animation"),
    SPEED("Speed"),
    CROP("Crop"),
    PAN_ZOOM("Pan & Zoom"),
    TRANSITION("Transition"),
    TRANSFORM("Transform"),
    SHAPE_PICKER("Shapes"),
    SHAPE_COLOR("Color"),
    SHAPE_OPACITY("Opacity"),
    SHAPE_BLEND("Blending"),
    SHAPE_BORDER("Border"),
    SHAPE_GLOW("Glow"),
    SHAPE_SHADOW("Shadow"),
}

/**
 * Shared catalog of FX effects exposed in both `Layer → Effects` and contextual `Effects → FX`.
 */
object FloraFxCatalog {
    data class FxItem(val id: String, val label: String, val accentArgb: Long)

    val ALL: List<FxItem> = listOf(
        FxItem("fx_auto_hdr", "Auto HDR", 0xFF38BDF8L),
        FxItem("fx_glow", "Glow", 0xFFFACC15L),
        FxItem("fx_glitch", "Glitch", 0xFFEC4899L),
        FxItem("fx_slow", "Slow Blur", 0xFF818CF8L),
        FxItem("fx_sparkle", "Sparkle", 0xFFFBBF24L),
        FxItem("fx_rgb_split", "RGB Split", 0xFFF43F5EL),
        FxItem("fx_vignette", "Vignette", 0xFF64748BL),
        FxItem("fx_grain", "Film Grain", 0xFFD97706L),
        FxItem("fx_pixelate", "Pixelate", 0xFF10B981L),
        FxItem("fx_distortion", "Distortion", 0xFF06B6D4L),
        FxItem("fx_light_leak", "Light Leak", 0xFFFB923CL),
        FxItem("fx_color_iso", "Color Iso", 0xFFA855F7L),
    )
}

/**
 * Compact filter families with sub-options (filter families → presets → intensity).
 */
object FloraFilterFamilies {
    data class Family(val name: String, val presets: List<VideoFilterPreset>)

    val ALL: List<Family> = listOf(
        Family("Cinematic", listOf(VideoFilterPreset.NONE, VideoFilterPreset.CINEMA, VideoFilterPreset.CINEMATIC_COOL, VideoFilterPreset.TEAL_ORANGE, VideoFilterPreset.BLEACH_BYPASS)),
        Family("Vintage", listOf(VideoFilterPreset.VINTAGE, VideoFilterPreset.RETRO_FILM, VideoFilterPreset.FADE_FILM, VideoFilterPreset.SEPIA_CLASSIC, VideoFilterPreset.MATTE)),
        Family("B&W", listOf(VideoFilterPreset.BW, VideoFilterPreset.FILM_NOIR, VideoFilterPreset.NOIR_PUNCH)),
        Family("Warm", listOf(VideoFilterPreset.WARM, VideoFilterPreset.GOLDEN_SUNSET, VideoFilterPreset.SUNSET_WARM, VideoFilterPreset.SOLAR_GOLD)),
        Family("Cool", listOf(VideoFilterPreset.COOL, VideoFilterPreset.MINT_FRESH, VideoFilterPreset.MISTY_MOSS, VideoFilterPreset.MOODY_FOREST)),
        Family("Neon", listOf(VideoFilterPreset.CYBER_NEON, VideoFilterPreset.TOKYO_NIGHT, VideoFilterPreset.AURORA_GLOW, VideoFilterPreset.CRIMSON_MOOD)),
        Family("Soft", listOf(VideoFilterPreset.VIVID, VideoFilterPreset.DREAMY_GLOW, VideoFilterPreset.PASTEL_SOFT, VideoFilterPreset.MOODY)),
    )
}

@Composable
internal fun ContextualTrimSubpage(
    clip: Clip,
    trackType: TrackType,
    playheadProvider: () -> Long,
    onEvent: (EditorEvent) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SubpageActionRow(
                label = "Trim Left",
                icon = Icons.Rounded.FirstPage,
                tint = EditorStudioTokens.TrackVideo,
                modifier = Modifier.weight(1f),
            ) {
                onEvent(EditorEvent.TrimLeftToPlayhead(playheadProvider()))
            }
            SubpageActionRow(
                label = "Trim Right",
                icon = Icons.Rounded.LastPage,
                tint = EditorStudioTokens.TrackVideo,
                modifier = Modifier.weight(1f),
            ) {
                onEvent(EditorEvent.TrimRightToPlayhead(playheadProvider()))
            }
        }
        SubpageActionRow("Split at Playhead", Icons.Rounded.ContentCut, EditorStudioTokens.SelectionGold) {
            if (trackType == TrackType.AUDIO) {
                onEvent(EditorEvent.SplitSelectedAudioAtPlayhead(playheadProvider()))
            } else {
                onEvent(EditorEvent.SplitAtPlayhead(playheadProvider()))
            }
        }
        val currentDurMs = TimelineSanitizer.effectiveDurationMs(clip).coerceAtLeast(TimelineSanitizer.MIN_CLIP_DURATION_MS)
        val canAdjustDuration = trackType == TrackType.OVERLAY || trackType == TrackType.TEXT || clip.isStillImage || clip.loopEnabled
        if (canAdjustDuration) {
            val maxDurSec = if (clip.loopEnabled) 120f else 30f
            val durSec = (currentDurMs / 1000f).coerceIn(0.2f, maxDurSec)
            CompactMenuSlider(
                label = "Duration",
                valueText = String.format(Locale.US, "%.1fs", durSec),
                value = durSec,
                range = 0.2f..maxDurSec,
            ) { nextSec ->
                val nextMs = (nextSec * 1000f).toLong().coerceAtLeast(TimelineSanitizer.MIN_CLIP_DURATION_MS)
                onEvent(EditorEvent.ResizeTimedClip(clip.id, clip.startTimeMs, nextMs))
            }
        }
    }
}

@Composable
internal fun ContextualCopySubpage(
    playheadProvider: () -> Long,
    isVideo: Boolean,
    onEvent: (EditorEvent) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SubpageActionRow("Duplicate", Icons.Rounded.ContentCopy, EditorStudioTokens.TrackVideo) {
            onEvent(EditorEvent.DuplicateSelected)
        }
        if (isVideo) {
            SubpageActionRow("Copy From Here", Icons.Rounded.FirstPage, EditorStudioTokens.SelectionGold) {
                onEvent(EditorEvent.CopyFromHere(playheadProvider()))
            }
            SubpageActionRow("Copy Till Here", Icons.Rounded.LastPage, EditorStudioTokens.SelectionGold) {
                onEvent(EditorEvent.CopyTillHere(playheadProvider()))
            }
        }
    }
}

/**
 * Compact Volume & Mute subpage featuring vertical EQ bars inside the right-side menu box.
 */
@Composable
internal fun ContextualVolumeSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val initEnhance = clip.audioEnhance ?: AudioEnhanceConfig()
    var volume by remember(clip.id, clip.volume) { mutableFloatStateOf(clip.volume) }
    var boost by remember(clip.id, clip.audioBoost) { mutableFloatStateOf(clip.audioBoost) }
    var leftGain by remember(clip.id, initEnhance.leftChannelGain) { mutableFloatStateOf(initEnhance.safeLeftChannelGain) }
    var rightGain by remember(clip.id, initEnhance.rightChannelGain) { mutableFloatStateOf(initEnhance.safeRightChannelGain) }
    var eqBands by remember(clip.id, initEnhance.eqBandsDb) {
        val b = initEnhance.safeEqBandsDb
        mutableStateOf(
            if (b.size == AudioEnhanceConfig.GRAPHIC_EQ_BAND_COUNT) b
            else List(AudioEnhanceConfig.GRAPHIC_EQ_BAND_COUNT) { 0f },
        )
    }
    val bandLabels = remember { listOf("60", "230", "910", "3.6k", "14k") }

    fun pushMix(
        nextVol: Float = volume,
        nextBoost: Float = boost,
        nextBands: List<Float> = eqBands,
        nextLeft: Float = leftGain,
        nextRight: Float = rightGain,
    ) {
        val activeEq = if (nextBands.any { kotlin.math.abs(it) > 0.05f }) nextBands else emptyList()
        onEvent(
            EditorEvent.ApplyVolume(
                volume = nextVol,
                audioBoost = nextBoost,
                fadeInMs = clip.audioFadeInMs,
                fadeOutMs = clip.audioFadeOutMs,
                audioEnhance = initEnhance.copy(
                    eqBandsDb = activeEq,
                    leftChannelGain = nextLeft.coerceIn(0f, AudioEnhanceConfig.MAX_CHANNEL_GAIN),
                    rightChannelGain = nextRight.coerceIn(0f, AudioEnhanceConfig.MAX_CHANNEL_GAIN),
                ),
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SubpageActionRow(
            label = if (clip.muted) "Unmute Audio" else "Mute Audio",
            icon = if (clip.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            tint = if (clip.muted) EditorStudioTokens.AccentDestructive else EditorStudioTokens.TrackAudio,
        ) { onEvent(EditorEvent.ToggleSelectedMute) }

        CompactMenuSlider(
            label = "Volume",
            valueText = "${(volume * 100f).roundToInt()}%",
            value = volume.coerceIn(0f, 1f),
            range = 0f..1f,
        ) {
            volume = it
            pushMix(nextVol = it)
        }
        CompactMenuSlider(
            label = "Boost",
            valueText = "${(boost * 100f).roundToInt()}%",
            value = boost.coerceIn(1f, Clip.MAX_AUDIO_BOOST),
            range = 1f..Clip.MAX_AUDIO_BOOST,
        ) {
            boost = it
            pushMix(nextBoost = it)
        }

        // Vertical Equalizer Bars (replacing horizontal EQ sliders)
        Text(
            text = "Equalizer",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = EditorStudioTokens.TextSecondary,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(138.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(EditorStudioTokens.ChromeBar)
                .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom,
        ) {
            val count = min(eqBands.size, bandLabels.size)
            for (i in 0 until count) {
                val db = eqBands[i].coerceIn(-12f, 12f)
                val frac = ((db + 12f) / 24f).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (db >= 0f) "+${db.roundToInt()}" else "${db.roundToInt()}",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EditorStudioTokens.TextMuted,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    VerticalBarControl(
                        fraction = frac,
                        activeColor = EditorStudioTokens.TrackAudio,
                        modifier = Modifier.weight(1f).width(22.dp),
                    ) { nextFrac ->
                        val nextDb = (nextFrac * 24f - 12f).coerceIn(-12f, 12f)
                        val updated = eqBands.toMutableList().apply { set(i, nextDb) }
                        eqBands = updated
                        pushMix(nextBands = updated)
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = bandLabels[i],
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Medium,
                        color = EditorStudioTokens.TextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        // Parallel LHS / RHS Stereo Channel Controls below Equalizer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Channels (LHS / RHS)",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorStudioTokens.TextSecondary,
            )
            Text(
                text = "Reset",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorStudioTokens.TrackVideo,
                modifier = Modifier.clickable {
                    leftGain = 1f
                    rightGain = 1f
                    pushMix(nextLeft = 1f, nextRight = 1f)
                },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(EditorStudioTokens.ChromeBar)
                .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(8.dp))
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "${(leftGain * 100f).roundToInt()}%",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = EditorStudioTokens.TextPrimary,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(3.dp))
                VerticalBarControl(
                    fraction = (leftGain / AudioEnhanceConfig.MAX_CHANNEL_GAIN).coerceIn(0f, 1f),
                    activeColor = EditorStudioTokens.TrackAudio,
                    modifier = Modifier.weight(1f).width(28.dp),
                ) { nextFrac ->
                    val nextL = (nextFrac * AudioEnhanceConfig.MAX_CHANNEL_GAIN).coerceIn(0f, AudioEnhanceConfig.MAX_CHANNEL_GAIN)
                    leftGain = nextL
                    pushMix(nextLeft = nextL)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "LHS",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = EditorStudioTokens.TextSecondary,
                )
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "${(rightGain * 100f).roundToInt()}%",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = EditorStudioTokens.TextPrimary,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(3.dp))
                VerticalBarControl(
                    fraction = (rightGain / AudioEnhanceConfig.MAX_CHANNEL_GAIN).coerceIn(0f, 1f),
                    activeColor = EditorStudioTokens.TrackVideo,
                    modifier = Modifier.weight(1f).width(28.dp),
                ) { nextFrac ->
                    val nextR = (nextFrac * AudioEnhanceConfig.MAX_CHANNEL_GAIN).coerceIn(0f, AudioEnhanceConfig.MAX_CHANNEL_GAIN)
                    rightGain = nextR
                    pushMix(nextRight = nextR)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "RHS",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = EditorStudioTokens.TextSecondary,
                )
            }
        }
    }
}

@Composable
internal fun ContextualEffectsHubSubpage(
    onOpenAdjustments: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenFx: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SubpageActionRow("Adjustments", Icons.Rounded.AutoFixHigh, EditorStudioTokens.TrackVideo, onOpenAdjustments)
        SubpageActionRow("Filters", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackOverlay, onOpenFilters)
        SubpageActionRow("FX Effects", Icons.Rounded.AutoAwesome, EditorStudioTokens.SelectionGold, onOpenFx)
    }
}

@Composable
internal fun ContextualAdjustmentsSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val init = clip.visualEffects ?: ClipVisualEffects()
    var brightness by remember(clip.id) { mutableFloatStateOf(init.brightness) }
    var contrast by remember(clip.id) { mutableFloatStateOf(init.contrast) }
    var saturation by remember(clip.id) { mutableFloatStateOf(init.saturation) }
    var hue by remember(clip.id) { mutableFloatStateOf(init.hue) }
    var warmth by remember(clip.id) { mutableFloatStateOf(init.warmth) }
    var tint by remember(clip.id) { mutableFloatStateOf(init.tint) }
    var highlights by remember(clip.id) { mutableFloatStateOf(init.highlights) }
    var shadows by remember(clip.id) { mutableFloatStateOf(init.shadows) }
    var sharpen by remember(clip.id) { mutableFloatStateOf(init.sharpen) }
    var vignette by remember(clip.id) { mutableFloatStateOf(init.vignette) }

    fun push() {
        onEvent(
            EditorEvent.ApplyClipEffects(
                effects = init.copy(
                    brightness = brightness,
                    contrast = contrast,
                    saturation = saturation,
                    hue = hue,
                    warmth = warmth,
                    tint = tint,
                    highlights = highlights,
                    shadows = shadows,
                    sharpen = sharpen,
                    vignette = vignette,
                ).sanitized(),
                keepDialogOpen = true,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 52.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CompactMenuSlider("Brightness", "${(brightness * 200f).roundToInt()}", brightness, ClipVisualEffects.MIN_BRIGHTNESS..ClipVisualEffects.MAX_BRIGHTNESS) { brightness = it; push() }
        CompactMenuSlider("Contrast", "${(contrast * 200f).roundToInt()}", contrast, ClipVisualEffects.MIN_CONTRAST..ClipVisualEffects.MAX_CONTRAST) { contrast = it; push() }
        CompactMenuSlider("Saturation", "${saturation.roundToInt()}", saturation, ClipVisualEffects.MIN_SATURATION..ClipVisualEffects.MAX_SATURATION) { saturation = it; push() }
        CompactMenuSlider("Hue", "${hue.roundToInt()}°", hue, ClipVisualEffects.MIN_HUE..ClipVisualEffects.MAX_HUE) { hue = it; push() }
        CompactMenuSlider("Warmth", "${(warmth * 200f).roundToInt()}", warmth, ClipVisualEffects.MIN_WARMTH..ClipVisualEffects.MAX_WARMTH) { warmth = it; push() }
        CompactMenuSlider("Tint", "${(tint * 200f).roundToInt()}", tint, ClipVisualEffects.MIN_TINT..ClipVisualEffects.MAX_TINT) { tint = it; push() }
        CompactMenuSlider("Highlights", "${(highlights * 100f).roundToInt()}", highlights, ClipVisualEffects.MIN_TONE..ClipVisualEffects.MAX_TONE) { highlights = it; push() }
        CompactMenuSlider("Shadows", "${(shadows * 100f).roundToInt()}", shadows, ClipVisualEffects.MIN_TONE..ClipVisualEffects.MAX_TONE) { shadows = it; push() }
        CompactMenuSlider("Sharpness", "${(sharpen * 100f).roundToInt()}%", sharpen, 0f..1f) { sharpen = it; push() }
        CompactMenuSlider("Vignette", "${(vignette * 100f).roundToInt()}%", vignette, 0f..1f) { vignette = it; push() }
        SubpageActionRow("Reset Adjustments", Icons.Rounded.Refresh, EditorStudioTokens.TextSecondary) {
            brightness = 0f; contrast = 0f; saturation = 0f; hue = 0f
            warmth = 0f; tint = 0f; highlights = 0f; shadows = 0f
            sharpen = 0f; vignette = 0f
            push()
        }
    }
}

@Composable
internal fun ContextualFiltersSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val init = clip.visualEffects ?: ClipVisualEffects()
    var selectedFamilyIdx by remember { mutableIntStateOf(0) }
    val family = FloraFilterFamilies.ALL[selectedFamilyIdx.coerceIn(0, FloraFilterFamilies.ALL.lastIndex)]
    var activeFilter by remember(clip.id, init.filter) { mutableStateOf(init.filter) }
    var intensity by remember(clip.id, init.lookIntensity) { mutableFloatStateOf(init.lookIntensity) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Filter families (sub-option)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(items = FloraFilterFamilies.ALL.indices.toList(), key = { it }) { idx ->
                val fam = FloraFilterFamilies.ALL[idx]
                FilterChip(
                    selected = selectedFamilyIdx == idx,
                    onClick = { selectedFamilyIdx = idx },
                    label = { Text(fam.name, fontSize = 9.5.sp, maxLines = 1) },
                )
            }
        }
        // Filter presets within family (sub-sub-option)
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().height(110.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(family.presets, key = { it.name }) { preset ->
                val sel = activeFilter == preset
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) EditorStudioTokens.TrackOverlay.copy(alpha = 0.25f) else EditorStudioTokens.ChromeElevated)
                        .border(1.dp, if (sel) EditorStudioTokens.TrackOverlay else EditorStudioTokens.Hairline, RoundedCornerShape(6.dp))
                        .clickable {
                            activeFilter = preset
                            onEvent(EditorEvent.ApplyClipEffects(init.copy(filter = preset, lookIntensity = intensity).sanitized(), keepDialogOpen = true))
                        }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = preset.name.replace('_', ' ').lowercase(Locale.US).replaceFirstChar { it.uppercase() },
                        fontSize = 8.5.sp,
                        color = if (sel) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        CompactMenuSlider(
            label = "Intensity",
            valueText = "${(intensity * 100f).roundToInt()}%",
            value = intensity.coerceIn(0f, 1f),
            range = 0f..1f,
        ) {
            intensity = it
            onEvent(EditorEvent.ApplyClipEffects(init.copy(filter = activeFilter, lookIntensity = it).sanitized(), keepDialogOpen = true))
        }
    }
}

@Composable
internal fun ContextualFxSubpage(
    playheadProvider: () -> Long,
    onEvent: (EditorEvent) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(FloraFxCatalog.ALL, key = { it.id }) { fx ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(fx.accentArgb.toInt()).copy(alpha = 0.16f))
                    .border(1.dp, Color(fx.accentArgb.toInt()).copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button) {
                        onEvent(EditorEvent.AddFxEffectLayer(fx.id, fx.label, playheadProvider()))
                    }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = fx.label,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = EditorStudioTokens.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Compact Animation subpage strictly inside the right-side menu featuring an auto-playing
 * looping preview card demonstrating the selected In / On (Overall) / Out preset at its duration.
 */
@Composable
internal fun ContextualAnimationSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val clipDurMs = TimelineSanitizer.effectiveDurationMs(clip).coerceAtLeast(300L)
    val initial = remember(clip.id, clip.animation) {
        (clip.animation ?: ClipAnimationConfig()).sanitized(clipDurMs)
    }
    var tab by remember(clip.id) { mutableIntStateOf(0) } // 0=In, 1=On, 2=Out
    var inPreset by remember(clip.id) { mutableStateOf(initial.inPreset) }
    var inDurMs by remember(clip.id) { mutableFloatStateOf(initial.inDurationMs.toFloat()) }
    var loopPreset by remember(clip.id) { mutableStateOf(initial.loopPreset) }
    var outPreset by remember(clip.id) { mutableStateOf(initial.outPreset) }
    var outDurMs by remember(clip.id) { mutableFloatStateOf(initial.outDurationMs.toFloat()) }

    fun push() {
        val next = ClipAnimationConfig(
            inPreset = inPreset,
            inDurationMs = inDurMs.toLong(),
            outPreset = outPreset,
            outDurationMs = outDurMs.toLong(),
            loopPreset = loopPreset,
            loopSpeed = initial.loopSpeed,
            loopIntensity = initial.loopIntensity,
        ).sanitized(clipDurMs)
        onEvent(EditorEvent.ApplyClipAnimation(if (next.isIdentity) null else next))
    }

    // Auto-playing looping preview clock for the selected animation
    var previewElapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(tab, inPreset, inDurMs, loopPreset, outPreset, outDurMs) {
        var startNs = 0L
        val cycleMs = when (tab) {
            0 -> (inDurMs.toLong().coerceAtLeast(250L) + 450L)
            2 -> (outDurMs.toLong().coerceAtLeast(250L) + 450L)
            else -> 1_600L
        }
        while (true) {
            withFrameNanos { ns ->
                if (startNs == 0L) startNs = ns
                previewElapsedMs = ((ns - startNs) / 1_000_000L) % cycleMs
            }
        }
    }

    val previewConfig = when (tab) {
        0 -> ClipAnimationConfig(inPreset = inPreset, inDurationMs = inDurMs.toLong().coerceAtLeast(150L))
        2 -> ClipAnimationConfig(outPreset = outPreset, outDurationMs = outDurMs.toLong().coerceAtLeast(150L))
        else -> ClipAnimationConfig(loopPreset = loopPreset, loopSpeed = 1.2f, loopIntensity = 0.75f)
    }
    val previewSpanMs = when (tab) {
        0 -> inDurMs.toLong().coerceAtLeast(250L) + 400L
        2 -> outDurMs.toLong().coerceAtLeast(250L) + 400L
        else -> 1_600L
    }
    val eval = ClipAnimationEvaluator.evaluate(previewConfig, previewElapsedMs.coerceAtMost(previewSpanMs), previewSpanMs)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Live looping animation preview box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(EditorStudioTokens.PreviewVoid)
                .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 28.dp)
                    .graphicsLayer {
                        scaleX = eval.scale
                        scaleY = eval.scale
                        translationX = eval.translationXFraction * 90f
                        translationY = eval.translationYFraction * 44f
                        rotationZ = eval.rotationDegrees
                        alpha = eval.opacity.coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(5.dp))
                    .background(EditorStudioTokens.TrackVoice),
                contentAlignment = Alignment.Center,
            ) {
                Text("PREVIEW", fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        // In / On / Out tabs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("In", "On", "Out").forEachIndexed { idx, label ->
                val sel = tab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (sel) EditorStudioTokens.TrackVoice.copy(alpha = 0.25f) else EditorStudioTokens.ChromeElevated)
                        .border(1.dp, if (sel) EditorStudioTokens.TrackVoice else EditorStudioTokens.Hairline, RoundedCornerShape(5.dp))
                        .clickable { tab = idx },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = if (sel) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextSecondary)
                }
            }
        }

        when (tab) {
            0 -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().height(92.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(ClipInAnimation.entries, key = { it.name }) { preset ->
                        MiniPresetChip(
                            label = preset.name.replace('_', ' '),
                            selected = inPreset == preset,
                            accent = EditorStudioTokens.TrackVoice,
                        ) { inPreset = preset; push() }
                    }
                }
                CompactMenuSlider("Duration", String.format(Locale.US, "%.1fs", inDurMs / 1000f), inDurMs, 100f..2500f) {
                    inDurMs = it; push()
                }
            }
            1 -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().height(112.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(ClipLoopAnimation.entries, key = { it.name }) { preset ->
                        MiniPresetChip(
                            label = preset.name.replace('_', ' '),
                            selected = loopPreset == preset,
                            accent = EditorStudioTokens.TrackVoice,
                        ) { loopPreset = preset; push() }
                    }
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().height(92.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(ClipOutAnimation.entries, key = { it.name }) { preset ->
                        MiniPresetChip(
                            label = preset.name.replace('_', ' '),
                            selected = outPreset == preset,
                            accent = EditorStudioTokens.TrackVoice,
                        ) { outPreset = preset; push() }
                    }
                }
                CompactMenuSlider("Duration", String.format(Locale.US, "%.1fs", outDurMs / 1000f), outDurMs, 100f..2500f) {
                    outDurMs = it; push()
                }
            }
        }
    }
}

@Composable
internal fun ContextualSpeedSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    var speed by remember(clip.id, clip.playbackSpeed) { mutableFloatStateOf(clip.playbackSpeed) }
    var ramp by remember(clip.id, clip.speedRamp) { mutableStateOf(clip.speedRamp) }
    val presets = remember { listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 4.0f) }

    fun push(nextSpeed: Float = speed, nextRamp: SpeedRampPreset = ramp) {
        onEvent(
            EditorEvent.ApplySpeed(
                speed = nextSpeed.coerceIn(Clip.MIN_PLAYBACK_SPEED, Clip.MAX_PLAYBACK_SPEED),
                speedRamp = nextRamp,
                preservePitch = clip.preservePitch,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Live speed curve graph
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(EditorStudioTokens.ChromeBar)
                .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(6.dp)),
        ) {
            val segs = SpeedRampEvaluator.segmentSpeeds(ramp).map { (it * speed).coerceIn(0.25f, 8f) }
            val baseY = size.height * 0.78f
            drawLine(
                color = EditorStudioTokens.Hairline,
                start = androidx.compose.ui.geometry.Offset(0f, baseY),
                end = androidx.compose.ui.geometry.Offset(size.width, baseY),
                strokeWidth = 1.dp.toPx(),
            )
            if (segs.isNotEmpty()) {
                val path = Path()
                val stepX = if (segs.size > 1) size.width / (segs.size - 1) else size.width
                segs.forEachIndexed { idx, v ->
                    val x = idx * stepX
                    val norm = ((v - 0.25f) / 4.25f).coerceIn(0.06f, 0.94f)
                    val y = size.height - norm * size.height
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, EditorStudioTokens.TrackVideo, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
            }
        }

        CompactMenuSlider(
            label = "Speed",
            valueText = String.format(Locale.US, "%.2fx", speed),
            value = speed.coerceIn(0.25f, 4.0f),
            range = 0.25f..4.0f,
        ) { next ->
            speed = next
            ramp = SpeedRampPreset.NONE
            push(nextSpeed = next, nextRamp = SpeedRampPreset.NONE)
        }

        // 3-column constant speed presets
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().height(64.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(presets, key = { it }) { p ->
                val isSpeedSelected = ramp == SpeedRampPreset.NONE && kotlin.math.abs(speed - p) < 0.02f
                MiniPresetChip(
                    label = "${p}x",
                    selected = isSpeedSelected,
                    accent = EditorStudioTokens.TrackVideo,
                    onClick = {
                        speed = p
                        ramp = SpeedRampPreset.NONE
                        push(nextSpeed = p, nextRamp = SpeedRampPreset.NONE)
                    },
                )
            }
        }

        // Speed Curve Templates with visual curve thumbnails (3 per row)
        Text(
            text = "Speed Curve Templates",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = EditorStudioTokens.TextSecondary,
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().height(152.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(SpeedRampPreset.entries, key = { it.name }) { preset ->
                val sel = ramp == preset
                val label = when (preset) {
                    SpeedRampPreset.NONE -> "Normal"
                    SpeedRampPreset.MONTAGE -> "Montage"
                    SpeedRampPreset.HERO -> "Hero"
                    SpeedRampPreset.BULLET -> "Bullet"
                    SpeedRampPreset.FLASH_IN -> "Flash In"
                    SpeedRampPreset.JUMP_CUT -> "Jump Cut"
                    SpeedRampPreset.CINEMATIC_RAMP -> "Cinematic"
                    SpeedRampPreset.SMOOTH_EASE -> "Smooth"
                    SpeedRampPreset.SLOW_MO_CURVE -> "Slow-Mo"
                    SpeedRampPreset.SPEED_UP_RAMP -> "Speed Up"
                    SpeedRampPreset.PULSE_BEAT -> "Pulse"
                    SpeedRampPreset.FLASH_CUT -> "Flash Cut"
                    SpeedRampPreset.DRAMATIC_DIP -> "Dip"
                    SpeedRampPreset.SMOOTH_BOUNCE -> "Bounce"
                    SpeedRampPreset.HERO_FREEZE -> "Freeze"
                    SpeedRampPreset.WAVE_FLOW -> "Wave"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) EditorStudioTokens.TrackVideo.copy(alpha = 0.22f) else EditorStudioTokens.ChromeElevated)
                        .border(
                            width = if (sel) 1.2.dp else 0.8.dp,
                            color = if (sel) EditorStudioTokens.TrackVideo else EditorStudioTokens.Hairline,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .clickable(role = Role.RadioButton) {
                            ramp = preset
                            if (preset != SpeedRampPreset.NONE) speed = 1f
                            push(nextSpeed = if (preset != SpeedRampPreset.NONE) 1f else speed, nextRamp = preset)
                        }
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
                        val segs = SpeedRampEvaluator.segmentSpeeds(preset)
                        if (segs.isNotEmpty()) {
                            val path = Path()
                            val stepX = if (segs.size > 1) size.width / (segs.size - 1) else size.width
                            segs.forEachIndexed { idx, v ->
                                val x = idx * stepX
                                val norm = ((v - 0.25f) / 3.25f).coerceIn(0.10f, 0.90f)
                                val y = size.height - norm * size.height
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = if (sel) EditorStudioTokens.SelectionGold else EditorStudioTokens.TrackVideo,
                                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }
                    Text(
                        text = label,
                        fontSize = 8.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (clip.isVideo) {
            SubpageActionRow("Extract Audio", Icons.Rounded.AudioFile, EditorStudioTokens.TrackAudio) {
                onEvent(EditorEvent.ExtractAudioFromSelected)
            }
        }
    }
}

@Composable
internal fun ContextualCropSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val init = clip.crop?.sanitized() ?: ClipCrop()
    var left by remember(clip.id) { mutableFloatStateOf(init.left) }
    var top by remember(clip.id) { mutableFloatStateOf(init.top) }
    var right by remember(clip.id) { mutableFloatStateOf(init.right) }
    var bottom by remember(clip.id) { mutableFloatStateOf(init.bottom) }

    fun push() {
        val next = ClipCrop(left, top, right, bottom).sanitized()
        onEvent(EditorEvent.ApplyCrop(if (next.isIdentity) null else next))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CompactMenuSlider("Left", "${(left * 100f).roundToInt()}%", left, 0f..0.45f) { left = it; push() }
        CompactMenuSlider("Right", "${((1f - right) * 100f).roundToInt()}%", 1f - right, 0f..0.45f) { right = 1f - it; push() }
        CompactMenuSlider("Top", "${(top * 100f).roundToInt()}%", top, 0f..0.45f) { top = it; push() }
        CompactMenuSlider("Bottom", "${((1f - bottom) * 100f).roundToInt()}%", 1f - bottom, 0f..0.45f) { bottom = 1f - it; push() }
        SubpageActionRow("Reset Crop", Icons.Rounded.Refresh, EditorStudioTokens.TextSecondary) {
            left = 0f; top = 0f; right = 1f; bottom = 1f; push()
        }
    }
}

@Composable
internal fun ContextualTransformSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    var rot by remember(clip.id, clip.rotationDegrees) { mutableFloatStateOf(clip.rotationDegrees.toFloat()) }
    var flipH by remember(clip.id, clip.flipHorizontal) { mutableStateOf(clip.flipHorizontal) }
    var flipV by remember(clip.id, clip.flipVertical) { mutableStateOf(clip.flipVertical) }

    fun push() {
        onEvent(
            EditorEvent.ApplyTransform(
                rotationDegrees = rot.roundToInt(),
                flipHorizontal = flipH,
                flipVertical = flipV,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CompactMenuSlider("Rotate", "${rot.roundToInt()}°", rot, -180f..180f) { rot = it; push() }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                MiniPresetChip("Flip H", flipH, EditorStudioTokens.TrackVideo) { flipH = !flipH; push() }
            }
            Box(modifier = Modifier.weight(1f)) {
                MiniPresetChip("Flip V", flipV, EditorStudioTokens.TrackVideo) { flipV = !flipV; push() }
            }
        }
        SubpageActionRow("Reset Transform", Icons.Rounded.Refresh, EditorStudioTokens.TextSecondary) {
            onEvent(EditorEvent.ResetSelectedTransform)
        }
    }
}

/**
 * Dedicated Shape Studio subpage right inside the contextual menu:
 * - Corner count bar 1..10 (default 4: 1=Circle, 2=Line, 3=Triangle, 4=Rect, ...)
 * - Stretch X / Y sliders
 * - Rich shape grid (Star, Chat Bubble, Heart, Arrow, Diamond, Pill, Squircle, etc.)
 */
@Composable
internal fun ContextualShapePickerSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val cfg = (clip.morphShape ?: MorphShapeConfig()).sanitized()
    var corners by remember(clip.id, cfg.cornerCount) { mutableFloatStateOf(cfg.cornerCount.toFloat()) }
    var stretchX by remember(clip.id, cfg.stretchX) { mutableFloatStateOf(cfg.stretchX) }
    var stretchY by remember(clip.id, cfg.stretchY) { mutableFloatStateOf(cfg.stretchY) }
    val previewRenderer = remember { MorphShapeCanvasRenderer() }

    val quickShapes = remember {
        listOf(
            MorphShapePreset.CIRCLE,
            MorphShapePreset.LINE,
            MorphShapePreset.TRIANGLE,
            MorphShapePreset.RECTANGLE,
            MorphShapePreset.PENTAGON,
            MorphShapePreset.HEXAGON,
            MorphShapePreset.STAR_4,
            MorphShapePreset.STAR_5,
            MorphShapePreset.STAR_6,
            MorphShapePreset.CHAT_BUBBLE,
            MorphShapePreset.HEART,
            MorphShapePreset.ARROW,
            MorphShapePreset.DIAMOND,
            MorphShapePreset.PILL,
            MorphShapePreset.SQUIRCLE,
            MorphShapePreset.CLOVER,
            MorphShapePreset.SCALLOP,
            MorphShapePreset.SUNBURST,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 52.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Live compact shape preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(EditorStudioTokens.PreviewVoid)
                .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(6.dp)),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawIntoCanvas { c ->
                    previewRenderer.drawMorphShape(
                        canvas = c.nativeCanvas,
                        config = cfg,
                        centerX = size.width * 0.5f,
                        centerY = size.height * 0.5f,
                        diameterPx = min(size.width, size.height) * 0.78f,
                        elapsedMs = 0L,
                        durationMs = 1_000L,
                    )
                }
            }
        }
        // 1..10 Corners bar (default 4: 1=Circle, 2=Line, 3=Triangle, 4=Rectangle, ...)
        CompactMenuSlider(
            label = "Corners (${MorphShapePreset.forCornerCount(corners.roundToInt()).displayLabel})",
            valueText = "${corners.roundToInt()}",
            value = corners,
            range = 1f..10f,
        ) { next ->
            corners = next
            val count = next.roundToInt().coerceIn(1, 10)
            val mapped = MorphShapePreset.forCornerCount(count)
            onEvent(
                EditorEvent.ApplyMorphShape(
                    config = cfg.copy(
                        cornerCount = count,
                        startShape = mapped,
                        endShape = mapped,
                    ),
                    clipId = clip.id,
                ),
            )
        }
        CompactMenuSlider("Stretch X", String.format(Locale.US, "%.2fx", stretchX), stretchX, 0.35f..2.5f) {
            stretchX = it
            onEvent(EditorEvent.ApplyMorphShape(cfg.copy(stretchX = it), clip.id))
        }
        CompactMenuSlider("Stretch Y", String.format(Locale.US, "%.2fx", stretchY), stretchY, 0.35f..2.5f) {
            stretchY = it
            onEvent(EditorEvent.ApplyMorphShape(cfg.copy(stretchY = it), clip.id))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().height(124.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(quickShapes, key = { it.name }) { preset ->
                MiniPresetChip(
                    label = preset.displayLabel,
                    selected = cfg.startShape == preset && cfg.endShape == preset,
                    accent = EditorStudioTokens.SelectionGold,
                ) {
                    onEvent(
                        EditorEvent.ApplyMorphShape(
                            config = cfg.copy(startShape = preset, endShape = preset),
                            clipId = clip.id,
                        ),
                    )
                }
            }
        }
        SubpageActionRow("Reset Shape", Icons.Rounded.Refresh, EditorStudioTokens.TextSecondary) {
            corners = 4f; stretchX = 1f; stretchY = 1f
            onEvent(
                EditorEvent.ApplyMorphShape(
                    config = cfg.copy(
                        cornerCount = 4,
                        startShape = MorphShapePreset.RECTANGLE,
                        endShape = MorphShapePreset.RECTANGLE,
                        stretchX = 1f,
                        stretchY = 1f,
                    ),
                    clipId = clip.id,
                ),
            )
        }
    }
}

/**
 * KineMaster-style Pan & Zoom inspector: lets the user set Start Position and End Position
 * (zoom up to 4.0x + pan X/Y) independently, or lock them equal with the "=" toggle.
 */
@Composable
internal fun ContextualPanZoomSubpage(
    clip: Clip,
    editingEnd: Boolean = false,
    onEditingEndChange: (Boolean) -> Unit = {},
    onEvent: (EditorEvent) -> Unit,
) {
    val initial = remember(clip.id, clip.panZoom) { (clip.panZoom ?: PanZoomConfig()).sanitized() }
    var linked by remember(clip.id, initial.linked) { mutableStateOf(initial.linked) }
    var startScale by remember(clip.id, initial.startScale) { mutableFloatStateOf(initial.startScale) }
    var startX by remember(clip.id, initial.startOffsetX) { mutableFloatStateOf(initial.startOffsetX) }
    var startY by remember(clip.id, initial.startOffsetY) { mutableFloatStateOf(initial.startOffsetY) }
    var endScale by remember(clip.id, initial.endScale) { mutableFloatStateOf(initial.endScale) }
    var endX by remember(clip.id, initial.endOffsetX) { mutableFloatStateOf(initial.endOffsetX) }
    var endY by remember(clip.id, initial.endOffsetY) { mutableFloatStateOf(initial.endOffsetY) }

    fun emit(
        sScale: Float = startScale,
        sX: Float = startX,
        sY: Float = startY,
        eScale: Float = endScale,
        eX: Float = endX,
        eY: Float = endY,
        isLinked: Boolean = linked,
    ) {
        val cfg = PanZoomConfig(
            startScale = sScale,
            startOffsetX = sX,
            startOffsetY = sY,
            endScale = if (isLinked) sScale else eScale,
            endOffsetX = if (isLinked) sX else eX,
            endOffsetY = if (isLinked) sY else eY,
            linked = isLinked,
        ).sanitized()
        onEvent(EditorEvent.ApplyPanZoom(cfg, clip.id))
    }

    val activeScale = if (editingEnd && !linked) endScale else startScale
    val activeX = if (editingEnd && !linked) endX else startX
    val activeY = if (editingEnd && !linked) endY else startY

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // KineMaster-style Start / = / End selector row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (!editingEnd || linked) EditorStudioTokens.SelectionGold.copy(alpha = 0.22f) else EditorStudioTokens.ChromeElevated)
                    .border(
                        width = if (!editingEnd || linked) 1.5.dp else 1.dp,
                        color = if (!editingEnd || linked) EditorStudioTokens.SelectionGold else EditorStudioTokens.BorderSubtle,
                        shape = RoundedCornerShape(6.dp),
                    )
                    .clickable {
                        onEditingEndChange(false)
                        onEvent(EditorEvent.SeekTimeline(clip.startTimeMs, isScrubbing = false))
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Start", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EditorStudioTokens.TextPrimary)
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (linked) EditorStudioTokens.AccentExport else EditorStudioTokens.ChromeElevated)
                    .border(1.dp, if (linked) EditorStudioTokens.AccentExport else EditorStudioTokens.BorderSubtle, RoundedCornerShape(6.dp))
                    .clickable {
                        val nextLinked = !linked
                        linked = nextLinked
                        if (nextLinked) {
                            endScale = startScale
                            endX = startX
                            endY = startY
                        }
                        emit(isLinked = nextLinked)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("=", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (editingEnd && !linked) EditorStudioTokens.SelectionGold.copy(alpha = 0.22f) else EditorStudioTokens.ChromeElevated)
                    .border(
                        width = if (editingEnd && !linked) 1.5.dp else 1.dp,
                        color = if (editingEnd && !linked) EditorStudioTokens.SelectionGold else EditorStudioTokens.BorderSubtle,
                        shape = RoundedCornerShape(6.dp),
                    )
                    .clickable {
                        onEditingEndChange(true)
                        val endMs = (clip.startTimeMs + clip.durationMs - 33L).coerceAtLeast(clip.startTimeMs)
                        onEvent(EditorEvent.SeekTimeline(endMs, isScrubbing = false))
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("End", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EditorStudioTokens.TextPrimary)
            }
        }

        CompactMenuSlider(
            label = if (linked) "Zoom (Start = End)" else if (editingEnd) "End Zoom" else "Start Zoom",
            valueText = String.format(Locale.US, "%.2fx", activeScale),
            value = activeScale,
            range = PanZoomConfig.MIN_SCALE..PanZoomConfig.MAX_SCALE,
        ) { next ->
            if (editingEnd && !linked) {
                endScale = next
                emit(eScale = next)
            } else {
                startScale = next
                if (linked) endScale = next
                emit(sScale = next, eScale = if (linked) next else endScale)
            }
        }

        CompactMenuSlider(
            label = "Pan X",
            valueText = "${(activeX * 100f).roundToInt()}%",
            value = activeX,
            range = PanZoomConfig.MIN_OFFSET..PanZoomConfig.MAX_OFFSET,
        ) { next ->
            if (editingEnd && !linked) {
                endX = next
                emit(eX = next)
            } else {
                startX = next
                if (linked) endX = next
                emit(sX = next, eX = if (linked) next else endX)
            }
        }

        CompactMenuSlider(
            label = "Pan Y",
            valueText = "${(activeY * 100f).roundToInt()}%",
            value = activeY,
            range = PanZoomConfig.MIN_OFFSET..PanZoomConfig.MAX_OFFSET,
        ) { next ->
            if (editingEnd && !linked) {
                endY = next
                emit(eY = next)
            } else {
                startY = next
                if (linked) endY = next
                emit(sY = next, eY = if (linked) next else endY)
            }
        }

        Text(
            text = "Tip: Pinch or drag directly on preview to frame",
            fontSize = 8.5.sp,
            color = EditorStudioTokens.TextMuted,
        )

        SubpageActionRow(
            label = "Reset Pan & Zoom",
            icon = Icons.Rounded.Refresh,
            tint = EditorStudioTokens.TextSecondary,
        ) {
            linked = false
            startScale = 1f
            startX = 0f
            startY = 0f
            endScale = 1f
            endX = 0f
            endY = 0f
            onEvent(EditorEvent.ApplyPanZoom(null, clip.id))
        }
    }
}

@Composable
internal fun ContextualTransitionSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val init = clip.visualEffects ?: ClipVisualEffects()
    var activeTransition by remember(clip.id, init.transitionIn) { mutableStateOf(init.transitionIn) }
    var durationMs by remember(clip.id, init.fadeInMs) {
        mutableFloatStateOf(
            if (init.fadeInMs > 0L) init.fadeInMs.toFloat() else ClipVisualEffects.DEFAULT_FADE_MS.toFloat(),
        )
    }

    val options = remember {
        listOf(
            ClipTransition.NONE to "None",
            ClipTransition.FADE_BLACK to "Fade",
            ClipTransition.FADE_WHITE to "White",
            ClipTransition.SLIDE_UP to "Slide Up",
            ClipTransition.SLIDE_DOWN to "Slide Dn",
            ClipTransition.WHIP_LEFT to "Whip L",
            ClipTransition.WHIP_RIGHT to "Whip R",
            ClipTransition.PULSE to "Pulse",
            ClipTransition.MIRROR to "Mirror",
            ClipTransition.PAGE_TURN to "Page Turn",
            ClipTransition.GLITCH_WHIP to "Glitch",
            ClipTransition.GLITCH_SLICES to "Slices",
            ClipTransition.ZOOM_IN to "Zoom In",
            ClipTransition.ZOOM_OUT to "Zoom Out",
            ClipTransition.SPIN_CW to "Spin",
            ClipTransition.FLASH_ZOOM to "Flash",
            ClipTransition.DREAM_BLUR to "Blur",
            ClipTransition.MORPH_CUT to "Morph",
            ClipTransition.RIPPLE_WAVE to "Ripple",
            ClipTransition.PIXEL_MOSAIC to "Mosaic",
            ClipTransition.CIRCLE_IRIS to "Iris",
        )
    }

    fun push(nextTrans: ClipTransition = activeTransition, nextDurMs: Float = durationMs) {
        val cleanDur = if (nextTrans == ClipTransition.NONE) 0L else nextDurMs.roundToInt().toLong().coerceIn(150L, 2_000L)
        onEvent(
            EditorEvent.ApplyClipEffects(
                effects = init.copy(
                    transitionIn = nextTrans,
                    fadeInMs = cleanDur,
                ).sanitized(),
                keepDialogOpen = true,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth().height(216.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(options, key = { it.first.name }) { (trans, label) ->
                val sel = activeTransition == trans
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) EditorStudioTokens.SelectionGold.copy(alpha = 0.24f) else EditorStudioTokens.ChromeElevated)
                        .border(
                            width = if (sel) 1.2.dp else 0.8.dp,
                            color = if (sel) EditorStudioTokens.SelectionGold else EditorStudioTokens.Hairline,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .clickable(role = Role.RadioButton) {
                            activeTransition = trans
                            push(nextTrans = trans)
                        }
                        .padding(horizontal = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 8.5.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (activeTransition != ClipTransition.NONE) {
            CompactMenuSlider(
                label = "Duration",
                valueText = String.format(Locale.US, "%.2fs", durationMs / 1_000f),
                value = durationMs.coerceIn(150f, 2_000f),
                range = 150f..2_000f,
            ) { next ->
                durationMs = next
                push(nextDurMs = next)
            }
        }
    }
}

@Composable
internal fun ContextualShapeColorSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val cfg = (clip.morphShape ?: MorphShapeConfig()).sanitized()
    var gradEnabled by remember(clip.id, cfg.gradientEndColorArgb) { mutableStateOf(cfg.gradientEndColorArgb != null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Fill Color", fontSize = 9.5.sp, color = EditorStudioTokens.TextSecondary)
        CompactSwatchGrid(MorphShapeConfig.FILL_SWATCHES, cfg.fillColorArgb) { argb ->
            onEvent(EditorEvent.ApplyMorphShape(cfg.copy(fillColorArgb = argb, fillOpacity = if (cfg.fillOpacity < 0.05f) 1f else cfg.fillOpacity), clip.id))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Gradient", fontSize = 10.sp, color = EditorStudioTokens.TextPrimary)
            Switch(
                checked = gradEnabled,
                onCheckedChange = { on ->
                    gradEnabled = on
                    onEvent(
                        EditorEvent.ApplyMorphShape(
                            cfg.copy(gradientEndColorArgb = if (on) (cfg.gradientEndColorArgb ?: MorphShapeConfig.DEFAULT_GRADIENT_END_COLOR_ARGB) else null),
                            clip.id,
                        ),
                    )
                },
            )
        }
        if (gradEnabled) {
            CompactSwatchGrid(MorphShapeConfig.FILL_SWATCHES, cfg.gradientEndColorArgb ?: MorphShapeConfig.DEFAULT_GRADIENT_END_COLOR_ARGB) { argb ->
                onEvent(EditorEvent.ApplyMorphShape(cfg.copy(gradientEndColorArgb = argb), clip.id))
            }
        }
    }
}

/**
 * 0–100% VERTICAL Opacity bar strictly inside the contextual menu box.
 */
@Composable
internal fun ContextualOpacitySubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val currentOpacity = if (clip.isMorphShape) {
        clip.morphShape?.fillOpacity ?: 1f
    } else {
        clip.overlayStyle?.opacity ?: 1f
    }
    var opacity by remember(clip.id, currentOpacity) { mutableFloatStateOf(currentOpacity.coerceIn(0f, 1f)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${(opacity * 100f).roundToInt()}%",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = EditorStudioTokens.TextPrimary,
        )
        VerticalBarControl(
            fraction = opacity,
            activeColor = EditorStudioTokens.TrackVideo,
            modifier = Modifier
                .width(34.dp)
                .weight(1f),
        ) { next ->
            opacity = next
            if (clip.isMorphShape) {
                val cfg = (clip.morphShape ?: MorphShapeConfig()).copy(fillOpacity = next)
                onEvent(EditorEvent.ApplyMorphShape(cfg, clip.id))
            } else {
                val baseStyle = (clip.overlayStyle ?: OverlayVisualStyle()).copy(opacity = next)
                onEvent(
                    EditorEvent.ApplyOverlayPosition(
                        centerX = clip.overlayCenterX,
                        centerY = clip.overlayCenterY,
                        widthFraction = clip.overlayWidthFraction,
                        rotationDegrees = clip.rotationDegrees,
                        style = baseStyle,
                    ),
                )
            }
        }
        Text("0% — 100%", fontSize = 9.sp, color = EditorStudioTokens.TextMuted)
    }
}

@Composable
internal fun ContextualBlendSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val currentMode = clip.overlayStyle?.blendMode ?: OverlayBlendMode.NORMAL
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(OverlayBlendMode.entries, key = { it.name }) { mode ->
            val label = mode.displayLabel.ifBlank { mode.name.replace('_', ' ') }
            MiniPresetChip(
                label = label,
                selected = currentMode == mode,
                accent = EditorStudioTokens.TrackOverlay,
            ) {
                val nextStyle = (clip.overlayStyle ?: OverlayVisualStyle()).copy(blendMode = mode)
                onEvent(
                    EditorEvent.ApplyOverlayPosition(
                        centerX = clip.overlayCenterX,
                        centerY = clip.overlayCenterY,
                        widthFraction = clip.overlayWidthFraction,
                        rotationDegrees = clip.rotationDegrees,
                        style = nextStyle,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun ContextualShapeBorderSubpage(clip: Clip, onEvent: (EditorEvent) -> Unit) {
    val cfg = (clip.morphShape ?: MorphShapeConfig()).sanitized()
    var widthFrac by remember(clip.id, cfg.strokeWidthFraction) { mutableFloatStateOf(cfg.strokeWidthFraction) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CompactMenuSlider("Border Width", "${(widthFrac * 100f).roundToInt()}%", widthFrac, 0f..MorphShapeConfig.MAX_STROKE_WIDTH_FRACTION) {
            widthFrac = it
            onEvent(EditorEvent.ApplyMorphShape(cfg.copy(strokeWidthFraction = it), clip.id))
        }
        Text("Border Color", fontSize = 9.5.sp, color = EditorStudioTokens.TextSecondary)
        CompactSwatchGrid(MorphShapeConfig.FILL_SWATCHES, cfg.strokeColorArgb) { argb ->
            onEvent(EditorEvent.ApplyMorphShape(cfg.copy(strokeColorArgb = argb), clip.id))
        }
    }
}

@Composable
internal fun ContextualShapeGlowSubpage(clip: Clip, onEvent: (EditorEvent) -> Unit) {
    val cfg = (clip.morphShape ?: MorphShapeConfig()).sanitized()
    var glow by remember(clip.id, cfg.glowIntensity) { mutableFloatStateOf(cfg.glowIntensity) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CompactMenuSlider("Glow Intensity", "${(glow * 100f).roundToInt()}%", glow, 0f..1f) {
            glow = it
            onEvent(EditorEvent.ApplyMorphShape(cfg.copy(glowIntensity = it), clip.id))
        }
        Text("Glow Color", fontSize = 9.5.sp, color = EditorStudioTokens.TextSecondary)
        CompactSwatchGrid(MorphShapeConfig.FILL_SWATCHES, cfg.glowColorArgb) { argb ->
            onEvent(EditorEvent.ApplyMorphShape(cfg.copy(glowColorArgb = argb), clip.id))
        }
    }
}

@Composable
internal fun ContextualShapeShadowSubpage(clip: Clip, onEvent: (EditorEvent) -> Unit) {
    val cfg = (clip.morphShape ?: MorphShapeConfig()).sanitized()
    var enabled by remember(clip.id, cfg.shadowEnabled) { mutableStateOf(cfg.shadowEnabled) }
    var offset by remember(clip.id, cfg.shadowOffsetFraction) { mutableFloatStateOf(cfg.shadowOffsetFraction) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Shadow", fontSize = 10.5.sp, color = EditorStudioTokens.TextPrimary)
            Switch(checked = enabled, onCheckedChange = {
                enabled = it
                onEvent(EditorEvent.ApplyMorphShape(cfg.copy(shadowEnabled = it), clip.id))
            })
        }
        if (enabled) {
            CompactMenuSlider("Distance", "${(offset * 100f).roundToInt()}", offset, 0f..0.12f) {
                offset = it
                onEvent(EditorEvent.ApplyMorphShape(cfg.copy(shadowOffsetFraction = it), clip.id))
            }
            Text("Shadow Color", fontSize = 9.5.sp, color = EditorStudioTokens.TextSecondary)
            CompactSwatchGrid(MorphShapeConfig.FILL_SWATCHES, cfg.shadowColorArgb) { argb ->
                onEvent(EditorEvent.ApplyMorphShape(cfg.copy(shadowColorArgb = argb), clip.id))
            }
        }
    }
}

@Composable
private fun VerticalBarControl(
    fraction: Float,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
) {
    var isDragging by remember { mutableStateOf(false) }
    var localFraction by remember { mutableFloatStateOf(fraction.coerceIn(0f, 1f)) }
    val latestOnChange by rememberUpdatedState(onChange)
    val lastEmitMs = remember { longArrayOf(0L) }

    if (!isDragging) {
        localFraction = fraction.coerceIn(0f, 1f)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(EditorStudioTokens.ChromeElevated)
            .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val next = (1f - (offset.y / h)).coerceIn(0f, 1f)
                    localFraction = next
                    latestOnChange(next)
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        latestOnChange(localFraction)
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnChange(localFraction)
                    },
                ) { change, _ ->
                    change.consume()
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val next = (1f - (change.position.y / h)).coerceIn(0f, 1f)
                    localFraction = next
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastEmitMs[0] >= 28L) {
                        lastEmitMs[0] = now
                        latestOnChange(next)
                    }
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(localFraction.coerceIn(0.03f, 1f))
                .background(activeColor),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(localFraction.coerceIn(0.03f, 1f)),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.85f)),
            )
        }
    }
}

@Composable
private fun CompactMenuSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    var isDragging by remember { mutableStateOf(false) }
    var localValue by remember { mutableFloatStateOf(value.coerceIn(range.start, range.endInclusive)) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    val lastEmitMs = remember { longArrayOf(0L) }

    if (!isDragging) {
        localValue = value.coerceIn(range.start, range.endInclusive)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, fontSize = 9.5.sp, color = EditorStudioTokens.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(valueText, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = EditorStudioTokens.TextPrimary, maxLines = 1)
        }
        Slider(
            value = localValue.coerceIn(range.start, range.endInclusive),
            onValueChange = { next ->
                isDragging = true
                val clamped = next.coerceIn(range.start, range.endInclusive)
                localValue = clamped
                val now = SystemClock.elapsedRealtime()
                if (now - lastEmitMs[0] >= 32L) {
                    lastEmitMs[0] = now
                    latestOnChange(clamped)
                }
            },
            onValueChangeFinished = {
                isDragging = false
                latestOnChange(localValue.coerceIn(range.start, range.endInclusive))
            },
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(26.dp),
        )
    }
}

@Composable
private fun CompactSwatchGrid(
    swatches: List<Long>,
    selectedArgb: Long,
    onSelect: (Long) -> Unit,
) {
    var showWheel by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioCustomColorButton(
                selectedArgb = selectedArgb,
                onClick = { showWheel = true },
                size = 28.dp,
            )
            Text(
                text = "Custom color wheel",
                fontSize = 9.5.sp,
                color = EditorStudioTokens.TextSecondary,
                modifier = Modifier.clickable { showWheel = true },
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            modifier = Modifier.fillMaxWidth().height(104.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            items(swatches, key = { it }) { argb ->
                val sel = argb == selectedArgb
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb.toInt()))
                        .border(
                            width = if (sel) 2.dp else 1.dp,
                            color = if (sel) Color.White else EditorStudioTokens.BorderStrong,
                            shape = CircleShape,
                        )
                        .clickable(role = Role.RadioButton) { onSelect(argb) },
                )
            }
        }
    }
    if (showWheel) {
        StudioColorWheelDialog(
            title = "Pick Color",
            initialArgb = selectedArgb,
            onDismiss = { showWheel = false },
            onColorSelected = { argb ->
                showWheel = false
                onSelect(argb)
            },
        )
    }
}

@Composable
private fun SubpageActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit,
) = SubpageActionRow(
    label = label,
    icon = icon,
    tint = tint,
    modifier = Modifier,
    onClick = onClick,
)

@Composable
private fun SubpageActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(EditorStudioTokens.ChromeElevated)
            .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = EditorStudioTokens.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MiniPresetChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (selected) accent.copy(alpha = 0.24f) else EditorStudioTokens.ChromeElevated)
            .border(1.dp, if (selected) accent else EditorStudioTokens.Hairline, RoundedCornerShape(5.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 8.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
