package com.projectmediapro.app.editor

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import com.projectmediapro.core.model.ChromaKeyConfig
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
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
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
import com.projectmediapro.core.model.ClipCrop
import com.projectmediapro.core.model.ClipMaskLayer
import com.projectmediapro.core.model.ClipMaskShape
import com.projectmediapro.core.model.ClipMaskStack
import com.projectmediapro.core.model.ClipInAnimation
import com.projectmediapro.core.model.ClipLoopAnimation
import com.projectmediapro.core.model.ClipOutAnimation
import com.projectmediapro.core.model.ClipTransition
import com.projectmediapro.core.model.ClipVisualEffects
import com.projectmediapro.core.model.RainGlassPreset
import com.projectmediapro.core.model.RainGlassConfig
import com.projectmediapro.core.model.MotionBlurConfig
import com.projectmediapro.core.model.GlowConfig
import com.projectmediapro.core.model.FloraFxRuntime
import com.projectmediapro.core.model.MorphShapeConfig
import com.projectmediapro.core.model.MorphShapePreset
import com.projectmediapro.core.model.OverlayBlendMode
import com.projectmediapro.core.model.OverlayVisualStyle
import com.projectmediapro.core.model.PanZoomConfig
import com.projectmediapro.core.model.SpeedRampEvaluator
import com.projectmediapro.core.model.SpeedRampPreset
import com.projectmediapro.core.model.TimelineSanitizer
import com.projectmediapro.core.model.TextAlignment
import com.projectmediapro.core.model.TextOverlayStyle
import com.projectmediapro.core.model.TextFontFamily
import com.projectmediapro.core.model.TrackType
import com.projectmediapro.core.model.VideoFilterPreset
import kotlinx.coroutines.delay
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
    CHROMA_KEY("Chroma Key"),
    ANIMATION("Animation"),
    SPEED("Speed"),
    CROP("Crop"),
    MASK("Mask"),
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
    TEXT_COLOR("Text Color"),
    TEXT_SHADOW("Shadow"),
    TEXT_BACKGROUND("Background"),
    TEXT_TRANSFORM("Transform"),
    TEXT_BORDER("Border"),
    TEXT_GLOW("Glow"),
    TEXT_ALIGNMENT("Alignment"),
    TEXT_3D("3D Text"),
    TEXT_FONTS("Fonts"),
    TEXT_CURVE("Curve"),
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
        Family("None", listOf(VideoFilterPreset.NONE)),
        Family("Creative", listOf(VideoFilterPreset.POSTERIZE, VideoFilterPreset.NEGATIVE, VideoFilterPreset.SOLARIZE, VideoFilterPreset.POP_ART, VideoFilterPreset.THERMAL, VideoFilterPreset.XRAY)),
        Family("Sepia", listOf(VideoFilterPreset.SEPIA, VideoFilterPreset.SEPIA_CLASSIC, VideoFilterPreset.VINTAGE, VideoFilterPreset.RETRO_FILM, VideoFilterPreset.FADE_FILM, VideoFilterPreset.MATTE)),
        Family("Cinematic", listOf(VideoFilterPreset.CINEMA, VideoFilterPreset.CINEMATIC_COOL, VideoFilterPreset.TEAL_ORANGE, VideoFilterPreset.BLEACH_BYPASS)),
        Family("B&W", listOf(VideoFilterPreset.BW, VideoFilterPreset.FILM_NOIR, VideoFilterPreset.NOIR_PUNCH)),
        Family("Warm", listOf(VideoFilterPreset.WARM, VideoFilterPreset.GOLDEN_SUNSET, VideoFilterPreset.SUNSET_WARM, VideoFilterPreset.SOLAR_GOLD)),
        Family("Cool", listOf(VideoFilterPreset.COOL, VideoFilterPreset.MINT_FRESH, VideoFilterPreset.MISTY_MOSS, VideoFilterPreset.MOODY_FOREST)),
        Family("Neon", listOf(VideoFilterPreset.CYBER_NEON, VideoFilterPreset.TOKYO_NIGHT, VideoFilterPreset.AURORA_GLOW, VideoFilterPreset.DUOTONE_CYBER, VideoFilterPreset.DUOTONE_SUNSET, VideoFilterPreset.CRIMSON_MOOD)),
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
        SubpageActionRow(
            label = if (clip.loopEnabled) "Loop: ON (Extendable)" else "Loop: OFF (Enable to Extend)",
            icon = Icons.Rounded.Loop,
            tint = if (clip.loopEnabled) EditorStudioTokens.AccentConfirmGreen else EditorStudioTokens.TrackAudio,
        ) {
            onEvent(EditorEvent.SetClipLoopEnabled(clip.id, !clip.loopEnabled))
        }
        val canAdjustDuration = trackType == TrackType.OVERLAY || trackType == TrackType.TEXT || trackType == TrackType.AUDIO || clip.isStillImage || clip.loopEnabled
        if (canAdjustDuration) {
            val maxDurSec = if (clip.loopEnabled) 600f else 120f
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
    var activeFilter by remember(clip.id, init.filter) { mutableStateOf(init.filter) }
    var intensity by remember(clip.id, init.lookIntensity) { mutableFloatStateOf(init.lookIntensity) }
    val initialFamilyIdx = remember(clip.id, init.filter) {
        val found = FloraFilterFamilies.ALL.indexOfFirst { init.filter in it.presets }
        if (found >= 0) found else 0
    }
    var selectedFamilyIdx by remember(clip.id) { mutableIntStateOf(initialFamilyIdx) }
    val family = FloraFilterFamilies.ALL[selectedFamilyIdx.coerceIn(0, FloraFilterFamilies.ALL.lastIndex)]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Two-pane KineMaster-style filter browser:
        // Left: vertical column of parent categories with "None" topmost.
        // Right: 2 horizontal rows of child filters for the selected parent.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LazyColumn(
                modifier = Modifier
                    .width(74.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(items = FloraFilterFamilies.ALL.indices.toList(), key = { "pfam_$it" }) { idx ->
                    val fam = FloraFilterFamilies.ALL[idx]
                    val isNoneParent = idx == 0
                    val isSelected = selectedFamilyIdx == idx || (isNoneParent && activeFilter == VideoFilterPreset.NONE)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (isSelected) EditorStudioTokens.SelectionGold.copy(alpha = 0.22f)
                                else EditorStudioTokens.ChromeElevated,
                            )
                            .border(
                                width = if (isSelected) 1.2.dp else 0.7.dp,
                                color = if (isSelected) EditorStudioTokens.SelectionGold else EditorStudioTokens.Hairline,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .clickable {
                                selectedFamilyIdx = idx
                                if (isNoneParent) {
                                    activeFilter = VideoFilterPreset.NONE
                                    onEvent(
                                        EditorEvent.ApplyClipEffects(
                                            init.copy(filter = VideoFilterPreset.NONE, lookIntensity = intensity).sanitized(),
                                            keepDialogOpen = true,
                                        ),
                                    )
                                }
                            }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = fam.name,
                            fontSize = 9.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) EditorStudioTokens.SelectionGold else EditorStudioTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Right side: 2 rows of child filters
            if (selectedFamilyIdx == 0) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(EditorStudioTokens.ChromeElevated.copy(alpha = 0.55f))
                        .border(0.8.dp, EditorStudioTokens.Hairline, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "No Filter",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EditorStudioTokens.TextPrimary,
                        )
                        Text(
                            text = "Pick a category on the left",
                            fontSize = 8.5.sp,
                            color = EditorStudioTokens.TextMuted,
                        )
                    }
                }
            } else {
                LazyHorizontalGrid(
                    rows = GridCells.Fixed(2),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    items(family.presets, key = { it.name }) { preset ->
                        val sel = activeFilter == preset
                        val (swatchA, swatchB) = filterPresetSwatchColors(preset)
                        val label = preset.name
                            .replace('_', ' ')
                            .lowercase(Locale.US)
                            .split(' ')
                            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                        Column(
                            modifier = Modifier
                                .width(66.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(7.dp))
                                .background(EditorStudioTokens.ChromeElevated)
                                .border(
                                    width = if (sel) 1.5.dp else 0.8.dp,
                                    color = if (sel) EditorStudioTokens.SelectionGold else EditorStudioTokens.Hairline,
                                    shape = RoundedCornerShape(7.dp),
                                )
                                .clickable {
                                    activeFilter = preset
                                    onEvent(
                                        EditorEvent.ApplyClipEffects(
                                            init.copy(filter = preset, lookIntensity = intensity).sanitized(),
                                            keepDialogOpen = true,
                                        ),
                                    )
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(swatchA, swatchB))),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(19.dp)
                                    .padding(horizontal = 3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 8.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) EditorStudioTokens.SelectionGold else EditorStudioTokens.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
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
 * Inline Mask subpage inside the right-side inspector menu (no AI / no popups).
 * Works across Video, Overlay, and Text layers.
 */
@Composable
internal fun ContextualMaskSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val existing = clip.mask?.sanitized()?.layers?.firstOrNull()
    var shape by remember(clip.id, existing?.shape) { mutableStateOf(existing?.shape ?: ClipMaskShape.NONE) }
    var widthFrac by remember(clip.id, existing?.widthFraction) { mutableFloatStateOf(existing?.widthFraction ?: 0.65f) }
    var heightFrac by remember(clip.id, existing?.heightFraction) { mutableFloatStateOf(existing?.heightFraction ?: 0.65f) }
    var feather by remember(clip.id, existing?.feather) { mutableFloatStateOf(existing?.feather ?: 0.04f) }
    var cornerRadius by remember(clip.id, existing?.cornerRadius) { mutableFloatStateOf(existing?.cornerRadius ?: 0.20f) }
    var centerX by remember(clip.id, existing?.centerX) { mutableFloatStateOf(existing?.centerX ?: 0.50f) }
    var centerY by remember(clip.id, existing?.centerY) { mutableFloatStateOf(existing?.centerY ?: 0.50f) }
    var rotation by remember(clip.id, existing?.rotationDegrees) { mutableFloatStateOf(existing?.rotationDegrees ?: 0f) }
    var inverted by remember(clip.id, existing?.inverted) { mutableStateOf(existing?.inverted ?: false) }

    fun push(
        nextShape: ClipMaskShape = shape,
        nextW: Float = widthFrac,
        nextH: Float = heightFrac,
        nextFeather: Float = feather,
        nextCorner: Float = cornerRadius,
        nextX: Float = centerX,
        nextY: Float = centerY,
        nextRot: Float = rotation,
        nextInv: Boolean = inverted,
    ) {
        if (nextShape == ClipMaskShape.NONE) {
            onEvent(EditorEvent.ApplyClipMask(null))
        } else {
            val layer = ClipMaskLayer(
                shape = nextShape,
                centerX = nextX,
                centerY = nextY,
                widthFraction = nextW,
                heightFraction = nextH,
                rotationDegrees = nextRot,
                cornerRadius = nextCorner,
                feather = nextFeather,
                inverted = nextInv,
            ).sanitized()
            onEvent(EditorEvent.ApplyClipMask(ClipMaskStack(layers = listOf(layer)).sanitized()))
        }
    }

    val shapeOptions = remember {
        listOf(
            ClipMaskShape.NONE to "None",
            ClipMaskShape.CIRCLE to "Circle",
            ClipMaskShape.ROUNDED_RECT to "Rect",
            ClipMaskShape.LINEAR_SPLIT to "Split",
            ClipMaskShape.DIAMOND to "Diamond",
            ClipMaskShape.HEART to "Heart",
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        shapeOptions.chunked(3).forEach { rowShapes ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rowShapes.forEach { (itemShape, label) ->
                    val sel = shape == itemShape
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (sel) EditorStudioTokens.TrackOverlay.copy(alpha = 0.24f)
                                else EditorStudioTokens.ChromeElevated,
                            )
                            .border(
                                width = if (sel) 1.2.dp else 0.7.dp,
                                color = if (sel) EditorStudioTokens.TrackOverlay else EditorStudioTokens.Hairline,
                                shape = RoundedCornerShape(6.dp),
                            )
                            .clickable {
                                shape = itemShape
                                push(nextShape = itemShape)
                            }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 9.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) EditorStudioTokens.TrackOverlay else EditorStudioTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (shape != ClipMaskShape.NONE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (inverted) EditorStudioTokens.SelectionGold.copy(alpha = 0.22f)
                            else EditorStudioTokens.ChromeElevated,
                        )
                        .border(
                            width = if (inverted) 1.2.dp else 0.7.dp,
                            color = if (inverted) EditorStudioTokens.SelectionGold else EditorStudioTokens.Hairline,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .clickable {
                            inverted = !inverted
                            push(nextInv = inverted)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (inverted) "Inverted ON" else "Invert Mask",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (inverted) EditorStudioTokens.SelectionGold else EditorStudioTokens.TextPrimary,
                    )
                }
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(EditorStudioTokens.ChromeElevated)
                        .border(0.7.dp, EditorStudioTokens.Hairline, RoundedCornerShape(6.dp))
                        .clickable {
                            widthFrac = 0.65f
                            heightFrac = 0.65f
                            feather = 0.04f
                            cornerRadius = 0.20f
                            centerX = 0.50f
                            centerY = 0.50f
                            rotation = 0f
                            inverted = false
                            push()
                        }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Reset", fontSize = 9.sp, color = EditorStudioTokens.TextSecondary)
                }
            }

            CompactMenuSlider("Width", "${(widthFrac * 100f).roundToInt()}%", widthFrac, 0.08f..1.50f) {
                widthFrac = it; push(nextW = it)
            }
            CompactMenuSlider("Height", "${(heightFrac * 100f).roundToInt()}%", heightFrac, 0.08f..1.50f) {
                heightFrac = it; push(nextH = it)
            }
            CompactMenuSlider("Feather", "${(feather * 100f).roundToInt()}%", feather, 0f..0.40f) {
                feather = it; push(nextFeather = it)
            }
            if (shape == ClipMaskShape.ROUNDED_RECT) {
                CompactMenuSlider("Corner", "${(cornerRadius * 100f).roundToInt()}%", cornerRadius, 0f..0.50f) {
                    cornerRadius = it; push(nextCorner = it)
                }
            }
            CompactMenuSlider("Pos X", "${(centerX * 100f).roundToInt()}%", centerX, 0f..1f) {
                centerX = it; push(nextX = it)
            }
            CompactMenuSlider("Pos Y", "${(centerY * 100f).roundToInt()}%", centerY, 0f..1f) {
                centerY = it; push(nextY = it)
            }
            CompactMenuSlider("Rotate", "${rotation.roundToInt()}°", rotation, -180f..180f) {
                rotation = it; push(nextRot = it)
            }
        }
    }
}

/**
 * Filters-style two-pane Animation browser inside the right-side inspector menu.
 * No separate preview box: selecting an In / Overall / Out preset loops the main preview canvas
 * directly over the relevant clip time window.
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
    var tab by remember(clip.id) { mutableIntStateOf(0) } // 0=In, 1=Overall, 2=Out
    var inPreset by remember(clip.id) { mutableStateOf(initial.inPreset) }
    var inDurMs by remember(clip.id) { mutableFloatStateOf(initial.inDurationMs.toFloat()) }
    var loopPreset by remember(clip.id) { mutableStateOf(initial.loopPreset) }
    var loopSpeed by remember(clip.id) { mutableFloatStateOf(initial.loopSpeed) }
    var loopIntensity by remember(clip.id) { mutableFloatStateOf(initial.loopIntensity) }
    var outPreset by remember(clip.id) { mutableStateOf(initial.outPreset) }
    var outDurMs by remember(clip.id) { mutableFloatStateOf(initial.outDurationMs.toFloat()) }
    val latestOnEvent by rememberUpdatedState(onEvent)

    fun push() {
        val next = ClipAnimationConfig(
            inPreset = inPreset,
            inDurationMs = inDurMs.toLong(),
            outPreset = outPreset,
            outDurationMs = outDurMs.toLong(),
            loopPreset = loopPreset,
            loopSpeed = loopSpeed,
            loopIntensity = loopIntensity,
        ).sanitized(clipDurMs)
        latestOnEvent(EditorEvent.ApplyClipAnimation(if (next.isIdentity) null else next))
    }

    // Drive the MAIN preview stage in a loop for the currently active animation tab
    val shouldLoopMainPreview = when (tab) {
        0 -> inPreset != ClipInAnimation.NONE
        1 -> loopPreset != ClipLoopAnimation.NONE
        else -> outPreset != ClipOutAnimation.NONE
    }
    LaunchedEffect(
        clip.id,
        clip.startTimeMs,
        clipDurMs,
        tab,
        shouldLoopMainPreview,
        inPreset,
        inDurMs,
        loopPreset,
        outPreset,
        outDurMs,
    ) {
        if (!shouldLoopMainPreview) return@LaunchedEffect
        val clipStart = clip.startTimeMs
        val clipEnd = clipStart + clipDurMs
        val (windowStart, windowSpan) = when (tab) {
            0 -> clipStart to inDurMs.toLong().coerceIn(200L, clipDurMs)
            1 -> clipStart to clipDurMs.coerceAtMost(3_000L).coerceAtLeast(400L)
            else -> {
                val outSpan = outDurMs.toLong().coerceIn(200L, clipDurMs)
                (clipEnd - outSpan).coerceAtLeast(clipStart) to outSpan
            }
        }
        val holdMs = 220L
        val cycleMs = (windowSpan + holdMs).coerceAtLeast(320L)
        val t0 = SystemClock.uptimeMillis()
        while (true) {
            val elapsed = (SystemClock.uptimeMillis() - t0) % cycleMs
            val targetMs = (windowStart + elapsed.coerceAtMost(windowSpan)).coerceIn(clipStart, clipEnd)
            latestOnEvent(EditorEvent.SeekTimeline(targetMs, isScrubbing = true))
            delay(40L)
        }
    }

    val categories = listOf(
        Triple("In", inPreset != ClipInAnimation.NONE, 0),
        Triple("Overall", loopPreset != ClipLoopAnimation.NONE, 1),
        Triple("Out", outPreset != ClipOutAnimation.NONE, 2),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Two-pane Filters-style layout: Left category list + Right 2-row horizontal preset grid
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LazyColumn(
                modifier = Modifier
                    .width(70.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(categories, key = { it.third }) { (label, active, idx) ->
                    val isSelected = tab == idx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                when {
                                    isSelected -> EditorStudioTokens.TrackVoice.copy(alpha = 0.24f)
                                    active -> EditorStudioTokens.AccentConfirmGreen.copy(alpha = 0.14f)
                                    else -> EditorStudioTokens.ChromeElevated
                                },
                            )
                            .border(
                                width = if (isSelected) 1.2.dp else 0.7.dp,
                                color = when {
                                    isSelected -> EditorStudioTokens.TrackVoice
                                    active -> EditorStudioTokens.AccentConfirmGreen.copy(alpha = 0.60f)
                                    else -> EditorStudioTokens.Hairline
                                },
                                shape = RoundedCornerShape(6.dp),
                            )
                            .clickable { tab = idx }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(EditorStudioTokens.AccentConfirmGreen),
                            )
                        }
                        Text(
                            text = label,
                            fontSize = 9.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) EditorStudioTokens.TrackVoice else EditorStudioTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (tab) {
                    0 -> items(ClipInAnimation.entries, key = { "in_${it.name}" }) { preset ->
                        val sel = inPreset == preset
                        val label = preset.name.replace('_', ' ').lowercase(Locale.US)
                            .split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                        AnimationPresetCard(label = label, selected = sel) {
                            inPreset = preset
                            push()
                        }
                    }
                    1 -> items(ClipLoopAnimation.entries, key = { "loop_${it.name}" }) { preset ->
                        val sel = loopPreset == preset
                        val label = preset.name.replace('_', ' ').lowercase(Locale.US)
                            .split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                        AnimationPresetCard(label = label, selected = sel) {
                            loopPreset = preset
                            push()
                        }
                    }
                    else -> items(ClipOutAnimation.entries, key = { "out_${it.name}" }) { preset ->
                        val sel = outPreset == preset
                        val label = preset.name.replace('_', ' ').lowercase(Locale.US)
                            .split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                        AnimationPresetCard(label = label, selected = sel) {
                            outPreset = preset
                            push()
                        }
                    }
                }
            }
        }

        // Bottom parameter controls for active tab
        when (tab) {
            0 -> CompactMenuSlider(
                label = "In Duration",
                valueText = String.format(Locale.US, "%.1fs", inDurMs / 1000f),
                value = inDurMs,
                range = 100f..2500f,
            ) {
                inDurMs = it; push()
            }
            1 -> {
                CompactMenuSlider(
                    label = "Speed",
                    valueText = String.format(Locale.US, "%.1fx", loopSpeed),
                    value = loopSpeed,
                    range = 0.25f..3.0f,
                ) {
                    loopSpeed = it; push()
                }
                CompactMenuSlider(
                    label = "Strength",
                    valueText = "${(loopIntensity * 100f).roundToInt()}%",
                    value = loopIntensity,
                    range = 0.1f..1.5f,
                ) {
                    loopIntensity = it; push()
                }
            }
            else -> CompactMenuSlider(
                label = "Out Duration",
                valueText = String.format(Locale.US, "%.1fs", outDurMs / 1000f),
                value = outDurMs,
                range = 100f..2500f,
            ) {
                outDurMs = it; push()
            }
        }
    }
}

@Composable
private fun AnimationPresetCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (selected) EditorStudioTokens.TrackVoice.copy(alpha = 0.24f)
                else EditorStudioTokens.ChromeElevated,
            )
            .border(
                width = if (selected) 1.5.dp else 0.8.dp,
                color = if (selected) EditorStudioTokens.TrackVoice else EditorStudioTokens.Hairline,
                shape = RoundedCornerShape(7.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 8.5.sp,
            lineHeight = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) EditorStudioTokens.TrackVoice else EditorStudioTokens.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun ContextualSpeedSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    var speed by remember(clip.id, clip.playbackSpeed) { mutableFloatStateOf(clip.playbackSpeed) }
    var ramp by remember(clip.id, clip.speedRamp) { mutableStateOf(clip.speedRamp) }
    var customPoints by remember(clip.id, clip.customSpeedCurve, clip.speedRamp, clip.playbackSpeed) {
        val initPts = if (clip.customSpeedCurve.size >= 2) {
            clip.customSpeedCurve
        } else if (clip.speedRamp != SpeedRampPreset.NONE) {
            SpeedRampEvaluator.segmentSpeeds(clip.speedRamp).toList()
        } else {
            List(8) { clip.playbackSpeed.coerceIn(0.25f, 4.0f) }
        }
        mutableStateOf(initPts)
    }
    var activeNodeIdx by remember(clip.id) { mutableIntStateOf(-1) }
    val presets = remember { listOf(0.125f, 0.25f, 0.5f, 1.0f, 2.0f, 4.0f, 8.0f) }

    fun push(
        nextSpeed: Float = speed,
        nextRamp: SpeedRampPreset = ramp,
        nextCurve: List<Float> = emptyList(),
    ) {
        onEvent(
            EditorEvent.ApplySpeed(
                speed = nextSpeed.coerceIn(Clip.MIN_PLAYBACK_SPEED, Clip.MAX_PLAYBACK_SPEED),
                speedRamp = nextRamp,
                preservePitch = clip.preservePitch,
                customSpeedCurve = nextCurve,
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
        // Taller interactive editable speed curve graph (drag nodes vertically to reshape speed)
        val latestPts by rememberUpdatedState(customPoints)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(EditorStudioTokens.ChromeBar)
                .border(1.dp, EditorStudioTokens.Hairline, RoundedCornerShape(8.dp))
                .pointerInput(clip.id) {
                    detectTapGestures { pos ->
                        val pts = latestPts.toMutableList()
                        if (pts.size >= 2 && size.width > 0 && size.height > 0) {
                            val idx = ((pos.x / size.width.toFloat()) * (pts.size - 1)).roundToInt().coerceIn(0, pts.lastIndex)
                            val norm = (1f - pos.y / size.height.toFloat()).coerceIn(0.04f, 0.96f)
                            val nextVal = (0.25f + norm * 3.75f).coerceIn(0.25f, 4.0f)
                            pts[idx] = nextVal
                            activeNodeIdx = idx
                            customPoints = pts
                            ramp = SpeedRampPreset.NONE
                            push(nextSpeed = 1f, nextRamp = SpeedRampPreset.NONE, nextCurve = pts)
                        }
                    }
                }
                .pointerInput(clip.id) {
                    detectVerticalDragGestures(
                        onDragStart = { pos ->
                            val count = latestPts.size.coerceAtLeast(2)
                            activeNodeIdx = ((pos.x / size.width.toFloat().coerceAtLeast(1f)) * (count - 1))
                                .roundToInt().coerceIn(0, count - 1)
                        },
                        onDragEnd = {
                            push(nextSpeed = 1f, nextRamp = SpeedRampPreset.NONE, nextCurve = latestPts)
                            activeNodeIdx = -1
                        },
                        onDragCancel = { activeNodeIdx = -1 },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val idx = activeNodeIdx
                            val pts = latestPts.toMutableList()
                            if (idx in pts.indices && size.height > 0) {
                                val norm = (1f - change.position.y / size.height.toFloat()).coerceIn(0.04f, 0.96f)
                                val nextVal = (0.25f + norm * 3.75f).coerceIn(0.25f, 4.0f)
                                pts[idx] = nextVal
                                customPoints = pts
                                ramp = SpeedRampPreset.NONE
                            }
                        },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp)) {
                val guideSpeeds = listOf(0.5f, 1.0f, 2.0f, 3.0f)
                guideSpeeds.forEach { gs ->
                    val norm = ((gs - 0.25f) / 3.75f).coerceIn(0.04f, 0.96f)
                    val gy = size.height - norm * size.height
                    drawLine(
                        color = if (gs == 1.0f) EditorStudioTokens.SelectionGold.copy(alpha = 0.45f) else EditorStudioTokens.Hairline.copy(alpha = 0.6f),
                        start = Offset(0f, gy),
                        end = Offset(size.width, gy),
                        strokeWidth = if (gs == 1.0f) 1.2.dp.toPx() else 0.7.dp.toPx(),
                    )
                }
                val segs = customPoints
                if (segs.size >= 2) {
                    val path = Path()
                    val stepX = size.width / (segs.size - 1)
                    val coords = segs.mapIndexed { idx, v ->
                        val x = idx * stepX
                        val norm = ((v - 0.25f) / 3.75f).coerceIn(0.04f, 0.96f)
                        val y = size.height - norm * size.height
                        Offset(x, y)
                    }
                    coords.forEachIndexed { idx, pt ->
                        if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    drawPath(path, EditorStudioTokens.TrackVideo, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
                    coords.forEachIndexed { idx, pt ->
                        val isHot = idx == activeNodeIdx
                        drawCircle(
                            color = if (isHot) EditorStudioTokens.SelectionGold else Color.White,
                            radius = if (isHot) 5.5.dp.toPx() else 3.8.dp.toPx(),
                            center = pt,
                        )
                        drawCircle(
                            color = EditorStudioTokens.TrackVideo,
                            radius = if (isHot) 3.dp.toPx() else 2.dp.toPx(),
                            center = pt,
                        )
                    }
                }
            }
            Text(
                text = if (activeNodeIdx in customPoints.indices) {
                    String.format(Locale.US, "Point %d: %.2fx", activeNodeIdx + 1, customPoints[activeNodeIdx])
                } else {
                    "Drag curve points to edit speed (1x = gold line)"
                },
                fontSize = 8.sp,
                color = EditorStudioTokens.TextMuted,
                modifier = Modifier.align(Alignment.TopEnd).padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }

        // Piecewise Speed Slider: 0..0.25 maps 0.125x..1.0x (1x at exact 1/4 mark), 0.25..1.0 maps 1.0x..8.0x
        val sliderPos = speedToQuarterSliderPos(speed)
        val speedValueText = if (speed < 0.2f) {
            String.format(Locale.US, "%.3fx", speed)
        } else {
            String.format(Locale.US, "%.2fx", speed)
        }
        CompactMenuSlider(
            label = "Speed (1x @ 1/4)",
            valueText = speedValueText,
            value = sliderPos,
            range = 0f..1f,
            anchorFraction = 0.25f,
            onValueChange = { pos ->
                val mapped = quarterSliderPosToSpeed(pos)
                speed = mapped
                ramp = SpeedRampPreset.NONE
                push(nextSpeed = mapped, nextRamp = SpeedRampPreset.NONE)
            },
        )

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

private data class TransformLayoutTemplate(
    val id: String,
    val label: String,
    val centerX: Float,
    val centerY: Float,
    val widthFrac: Float,
    val heightFrac: Float,
)

private val TRANSFORM_LAYOUT_TEMPLATES = listOf(
    TransformLayoutTemplate("fill", "Full Fill", 0.5f, 0.5f, 1.0f, 1.0f),
    TransformLayoutTemplate("fit", "Fit Center", 0.5f, 0.5f, 0.78f, 0f),
    TransformLayoutTemplate("half_left", "Split Left", 0.25f, 0.5f, 0.5f, 1.0f),
    TransformLayoutTemplate("half_right", "Split Right", 0.75f, 0.5f, 0.5f, 1.0f),
    TransformLayoutTemplate("half_top", "Top Half", 0.5f, 0.25f, 1.0f, 0.5f),
    TransformLayoutTemplate("half_bottom", "Bottom Half", 0.5f, 0.75f, 1.0f, 0.5f),
    TransformLayoutTemplate("pip_tl", "Top-Left PiP", 0.24f, 0.24f, 0.42f, 0.42f),
    TransformLayoutTemplate("pip_tr", "Top-Right PiP", 0.76f, 0.24f, 0.42f, 0.42f),
    TransformLayoutTemplate("pip_br", "Bottom-Right PiP", 0.76f, 0.76f, 0.42f, 0.42f),
)

@Composable
internal fun ContextualTransformSubpage(
    clip: Clip,
    isOverlayTrack: Boolean = false,
    onEvent: (EditorEvent) -> Unit,
    onDraftPreview: (CanvasLiveOverride?) -> Unit = {},
    onRegisterCommit: ((() -> Unit)?) -> Unit = {},
) {
    val initialSignedRot = remember(clip.id) {
        val r = ((clip.rotationDegrees % 360) + 360) % 360
        if (r > 180) (r - 360).toFloat() else r.toFloat()
    }
    var rot by remember(clip.id) { mutableFloatStateOf(initialSignedRot) }
    var flipH by remember(clip.id) { mutableStateOf(clip.flipHorizontal) }
    var flipV by remember(clip.id) { mutableStateOf(clip.flipVertical) }
    var pendingTemplateId by remember(clip.id) { mutableStateOf<String?>(null) }
    var isScrubbingAngle by remember(clip.id) { mutableStateOf(false) }

    LaunchedEffect(clip.rotationDegrees, clip.flipHorizontal, clip.flipVertical) {
        if (!isScrubbingAngle) {
            val r = ((clip.rotationDegrees % 360) + 360) % 360
            rot = if (r > 180) (r - 360).toFloat() else r.toFloat()
            flipH = clip.flipHorizontal
            flipV = clip.flipVertical
        }
    }

    fun pushTransform(angleDeg: Float = rot) {
        val normalized = angleDeg.coerceIn(-180f, 180f)
        if (isOverlayTrack) {
            onDraftPreview(
                CanvasLiveOverride(
                    target = CanvasTransformTarget.OverlayClip(clip.id),
                    centerX = clip.overlayCenterX,
                    centerY = clip.overlayCenterY,
                    sizeValue = clip.overlayWidthFraction,
                    rotationDegrees = normalized,
                    heightFraction = clip.overlayHeightFraction,
                ),
            )
        }
        onEvent(
            EditorEvent.ApplyTransform(
                rotationDegrees = normalized.roundToInt(),
                flipHorizontal = flipH,
                flipVertical = flipV,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 52.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Precision Horizontal Angle Ruler Scroller (-180°..+180° with cardinal snap detents)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Angle Scroller",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorStudioTokens.TextSecondary,
            )
            Text(
                text = "${rot.roundToInt()}°",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = EditorStudioTokens.SelectionGold,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(EditorStudioTokens.ChromeElevated)
                .border(1.dp, EditorStudioTokens.BorderSubtle, RoundedCornerShape(8.dp))
                .pointerInput(clip.id) {
                    detectHorizontalDragGestures(
                        onDragStart = { isScrubbingAngle = true },
                        onDragEnd = {
                            isScrubbingAngle = false
                            val snapped = listOf(-180f, -90f, -45f, 0f, 45f, 90f, 180f)
                                .firstOrNull { kotlin.math.abs(rot - it) <= 2.5f } ?: rot
                            rot = snapped
                            pushTransform(snapped)
                            onDraftPreview(null)
                        },
                        onDragCancel = {
                            isScrubbingAngle = false
                            onDraftPreview(null)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (rot - dragAmount * 0.45f).coerceIn(-180f, 180f)
                            rot = next
                            pushTransform(next)
                        },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width * 0.5f
                val pxPerDeg = 2.6f * density
                val minDeg = (rot - (centerX / pxPerDeg)).toInt().coerceAtLeast(-180)
                val maxDeg = (rot + (centerX / pxPerDeg)).toInt().coerceAtMost(180)
                val startTick = (minDeg / 5) * 5
                var deg = startTick
                while (deg <= maxDeg) {
                    val x = centerX + (deg - rot) * pxPerDeg
                    if (x in 4f..(size.width - 4f)) {
                        val isCardinal = deg % 45 == 0
                        val isMajor = deg % 15 == 0
                        val tickH = when {
                            isCardinal -> size.height * 0.62f
                            isMajor -> size.height * 0.44f
                            else -> size.height * 0.26f
                        }
                        val tickColor = when {
                            deg == 0 -> EditorStudioTokens.SelectionGold
                            isCardinal -> Color.White.copy(alpha = 0.85f)
                            isMajor -> Color.White.copy(alpha = 0.45f)
                            else -> Color.White.copy(alpha = 0.22f)
                        }
                        drawLine(
                            color = tickColor,
                            start = Offset(x, size.height - tickH),
                            end = Offset(x, size.height - 3f),
                            strokeWidth = if (isCardinal) 2f else 1.2f,
                        )
                    }
                    deg += 5
                }
                // Center indicator needle
                drawLine(
                    color = EditorStudioTokens.SelectionGold,
                    start = Offset(centerX, 2f),
                    end = Offset(centerX, size.height - 2f),
                    strokeWidth = 2.4f,
                )
            }
        }
        // Fine slider fallback synchronized with the ruler scroller
        CompactMenuSlider("Fine", "${rot.roundToInt()}°", rot, -180f..180f) {
            rot = it
            pushTransform(it)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (deg in listOf(-90, 0, 90, 180)) {
                val degSelected = kotlin.math.abs(rot - deg) < 2f
                Box(modifier = Modifier.weight(1f)) {
                    MiniPresetChip(
                        label = "${deg}°",
                        selected = degSelected,
                        accent = EditorStudioTokens.SelectionGold,
                        onClick = {
                            rot = deg.toFloat()
                            pushTransform()
                        },
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                MiniPresetChip("Flip H", flipH, EditorStudioTokens.TrackVideo) { flipH = !flipH; pushTransform() }
            }
            Box(modifier = Modifier.weight(1f)) {
                MiniPresetChip("Flip V", flipV, EditorStudioTokens.TrackVideo) { flipV = !flipV; pushTransform() }
            }
        }
        if (isOverlayTrack) {
            Text(
                text = if (pendingTemplateId != null) "Layout Templates · Tap ✓ to Save" else "Layout Templates (Live Preview)",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (pendingTemplateId != null) EditorStudioTokens.AccentConfirmGreen else EditorStudioTokens.TextSecondary,
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxWidth().height(104.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(TRANSFORM_LAYOUT_TEMPLATES, key = { it.id }) { tpl ->
                    val sel = pendingTemplateId == tpl.id
                    MiniPresetChip(
                        label = tpl.label,
                        selected = sel,
                        accent = EditorStudioTokens.AccentConfirmGreen,
                    ) {
                        pendingTemplateId = tpl.id
                        val target = CanvasTransformTarget.OverlayClip(clip.id)
                        onDraftPreview(
                            CanvasLiveOverride(
                                target = target,
                                centerX = tpl.centerX,
                                centerY = tpl.centerY,
                                sizeValue = tpl.widthFrac,
                                rotationDegrees = rot,
                                heightFraction = tpl.heightFrac,
                            ),
                        )
                        onRegisterCommit {
                            onEvent(
                                EditorEvent.ApplyOverlayPosition(
                                    centerX = tpl.centerX,
                                    centerY = tpl.centerY,
                                    widthFraction = tpl.widthFrac,
                                    rotationDegrees = CanvasDirectManipulation.toClipRotationDegrees(rot),
                                    heightFraction = tpl.heightFrac,
                                ),
                            )
                        }
                    }
                }
            }
        }
        SubpageActionRow("Reset Transform", Icons.Rounded.Refresh, EditorStudioTokens.TextSecondary) {
            pendingTemplateId = null
            onDraftPreview(null)
            onRegisterCommit(null)
            rot = 0f; flipH = false; flipV = false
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
internal fun speedToQuarterSliderPos(speed: Float): Float {
    val s = speed.coerceIn(0.125f, 8.0f)
    return if (s <= 1.0f) {
        ((s - 0.125f) / (1.0f - 0.125f)) * 0.25f
    } else {
        0.25f + ((s - 1.0f) / (8.0f - 1.0f)) * 0.75f
    }.coerceIn(0f, 1f)
}

internal fun quarterSliderPosToSpeed(pos: Float): Float {
    val p = pos.coerceIn(0f, 1f)
    if (kotlin.math.abs(p - 0.25f) < 0.015f) return 1.0f
    return if (p <= 0.25f) {
        0.125f + (p / 0.25f) * (1.0f - 0.125f)
    } else {
        1.0f + ((p - 0.25f) / 0.75f) * (8.0f - 1.0f)
    }.coerceIn(0.125f, 8.0f)
}

private fun filterPresetSwatchColors(preset: VideoFilterPreset): Pair<Color, Color> = when (preset) {
    VideoFilterPreset.NONE -> Color(0xFF334155) to Color(0xFF475569)
    VideoFilterPreset.VIVID -> Color(0xFFFF6B6B) to Color(0xFFFFD93D)
    VideoFilterPreset.WARM, VideoFilterPreset.GOLDEN_SUNSET -> Color(0xFFF59E0B) to Color(0xFFEF4444)
    VideoFilterPreset.COOL, VideoFilterPreset.CINEMATIC_COOL -> Color(0xFF0EA5E9) to Color(0xFF6366F1)
    VideoFilterPreset.BW, VideoFilterPreset.FILM_NOIR, VideoFilterPreset.NOIR_PUNCH -> Color(0xFF1E293B) to Color(0xFFCBD5E1)
    VideoFilterPreset.CYBER_NEON, VideoFilterPreset.TOKYO_NIGHT -> Color(0xFFEC4899) to Color(0xFF06B6D4)
    VideoFilterPreset.AURORA_GLOW -> Color(0xFF10B981) to Color(0xFF8B5CF6)
    VideoFilterPreset.RETRO_FILM, VideoFilterPreset.VINTAGE, VideoFilterPreset.SEPIA, VideoFilterPreset.SEPIA_CLASSIC -> Color(0xFFD97706) to Color(0xFF78350F)
    VideoFilterPreset.POSTERIZE -> Color(0xFFDB2777) to Color(0xFF2563EB)
    VideoFilterPreset.NEGATIVE -> Color(0xFF0F172A) to Color(0xFF06B6D4)
    VideoFilterPreset.SOLARIZE -> Color(0xFF7C3AED) to Color(0xFFF97316)
    VideoFilterPreset.DUOTONE_CYBER -> Color(0xFFEC4899) to Color(0xFF22D3EE)
    VideoFilterPreset.DUOTONE_SUNSET -> Color(0xFF4F46E5) to Color(0xFFF59E0B)
    VideoFilterPreset.THERMAL -> Color(0xFF1D4ED8) to Color(0xFFEF4444)
    VideoFilterPreset.XRAY -> Color(0xFF020617) to Color(0xFF38BDF8)
    VideoFilterPreset.POP_ART -> Color(0xFFE11D48) to Color(0xFFFACC15)
    else -> {
        val h = (preset.ordinal * 47) % 360
        Color.hsl(h.toFloat(), 0.62f, 0.45f) to Color.hsl(((h + 38) % 360).toFloat(), 0.68f, 0.32f)
    }
}

@Composable
private fun CompactMenuSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    anchorFraction: Float? = null,
    onValueChange: (Float) -> Unit,
) {
    var isDragging by remember { mutableStateOf(false) }
    var localValue by remember { mutableFloatStateOf(value.coerceIn(range.start, range.endInclusive)) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    val lastEmitMs = remember { longArrayOf(0L) }
    val isBipolar = range.start < 0f && range.endInclusive > 0f
    val markerFrac = anchorFraction ?: if (isBipolar) {
        ((0f - range.start) / (range.endInclusive - range.start).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
    } else {
        null
    }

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
        Box(modifier = Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) {
            if (markerFrac != null) {
                Canvas(modifier = Modifier.fillMaxWidth().height(26.dp).padding(horizontal = 10.dp)) {
                    val x = size.width * markerFrac
                    drawLine(
                        color = EditorStudioTokens.SelectionGold.copy(alpha = 0.85f),
                        start = androidx.compose.ui.geometry.Offset(x, size.height * 0.2f),
                        end = androidx.compose.ui.geometry.Offset(x, size.height * 0.8f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            Slider(
                value = localValue.coerceIn(range.start, range.endInclusive),
                onValueChange = { next ->
                    isDragging = true
                    val span = (range.endInclusive - range.start).coerceAtLeast(1e-4f)
                    val snapped = if (isBipolar && kotlin.math.abs(next) <= span * 0.02f) 0f else next
                    val clamped = snapped.coerceIn(range.start, range.endInclusive)
                    localValue = clamped
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastEmitMs[0] >= 24L) {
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


// =================================================================================================
// TEXT LAYER CONTEXTUAL SUBPAGES
// =================================================================================================

private val TEXT_SWATCH_PALETTE = listOf(
    0xFFFFFFFFL, 0xFF000000L, 0xFFFACC15L, 0xFF38BDF8L, 0xFFFB7185L,
    0xFF34D399L, 0xFFA78BFAL, 0xFFFB923CL, 0xFFEF4444L,
)

@Composable
private fun TextColorSwatchGrid(
    selectedArgb: Long,
    title: String,
    onColorChange: (Long) -> Unit,
    extraSwatches: List<Long> = emptyList(),
) {
    var showWheel by remember { mutableStateOf(false) }
    val swatches = remember(extraSwatches) { (extraSwatches + TEXT_SWATCH_PALETTE).distinct() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StudioCustomColorButton(
            selectedArgb = selectedArgb,
            onClick = { showWheel = true },
            size = 28.dp,
        )
        Text("Custom Color", fontSize = 10.sp, color = EditorStudioTokens.TextSecondary)
    }
    swatches.chunked(3).forEach { row ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { argb ->
                val sel = selectedArgb == argb
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(argb.toInt()))
                        .border(
                            width = if (sel) 2.dp else 1.dp,
                            color = if (sel) EditorStudioTokens.SelectionGold else EditorStudioTokens.Hairline,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .clickable { onColorChange(argb) },
                )
            }
            repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
        }
    }
    if (showWheel) {
        StudioColorWheelDialog(
            title = title,
            initialArgb = selectedArgb,
            onDismiss = { showWheel = false },
            onColorSelected = { argb ->
                showWheel = false
                onColorChange(argb)
            },
        )
    }
}

private fun applyTextStyle(clip: Clip, onEvent: (EditorEvent) -> Unit, transform: (TextOverlayStyle) -> TextOverlayStyle) {
    val current = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    val updated = transform(current).sanitized()
    onEvent(EditorEvent.ApplyText(clip.textContent.orEmpty(), updated, clipId = clip.id))
}

@Composable
internal fun ContextualTextColorSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TextColorSwatchGrid(
            selectedArgb = style.textColorArgb,
            title = "Text Color",
            onColorChange = { argb -> applyTextStyle(clip, onEvent) { it.copy(textColorArgb = argb) } },
        )
    }
}

@Composable
internal fun ContextualTextShadowSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    var enabled by remember(clip.id, style.hasShadow) { mutableStateOf(style.hasShadow) }
    var colorArgb by remember(clip.id, style.shadowColorArgb) { mutableLongStateOf(style.shadowColorArgb) }
    var blur by remember(clip.id, style.shadowBlurRadius) { mutableFloatStateOf(style.shadowBlurRadius) }
    var offsetX by remember(clip.id, style.shadowOffsetX) { mutableFloatStateOf(style.shadowOffsetX) }
    var offsetY by remember(clip.id, style.shadowOffsetY) { mutableFloatStateOf(style.shadowOffsetY) }

    fun push() {
        applyTextStyle(clip, onEvent) {
            it.copy(
                hasShadow = enabled,
                shadowColorArgb = colorArgb,
                shadowBlurRadius = blur,
                shadowOffsetX = offsetX,
                shadowOffsetY = offsetY,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Enable Shadow", fontSize = 11.sp, color = EditorStudioTokens.TextPrimary)
            Switch(checked = enabled, onCheckedChange = { enabled = it; push() })
        }
        if (enabled) {
            TextColorSwatchGrid(
                selectedArgb = colorArgb,
                title = "Shadow Color",
                extraSwatches = listOf(TextOverlayStyle.COLOR_SHADOW_TRANSLUCENT, 0xCC000000L, 0x8038BDF8L),
                onColorChange = { argb -> colorArgb = argb; push() },
            )
            CompactMenuSlider("Blur", "${blur.roundToInt()} px", blur, 0f..24f) { blur = it; push() }
            CompactMenuSlider("Offset X", "${offsetX.roundToInt()} px", offsetX, -16f..16f) { offsetX = it; push() }
            CompactMenuSlider("Offset Y", "${offsetY.roundToInt()} px", offsetY, -16f..16f) { offsetY = it; push() }
        }
    }
}

@Composable
internal fun ContextualTextBackgroundSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    var enabled by remember(clip.id, style.hasBackground) { mutableStateOf(style.hasBackground) }
    var bgColor by remember(clip.id, style.backgroundColorArgb) { mutableLongStateOf(style.backgroundColorArgb) }
    var bgWidth by remember(clip.id, style.backgroundPaddingHFraction) { mutableFloatStateOf(style.backgroundPaddingHFraction) }
    var bgHeight by remember(clip.id, style.backgroundPaddingVFraction) { mutableFloatStateOf(style.backgroundPaddingVFraction) }

    fun push() {
        applyTextStyle(clip, onEvent) {
            it.copy(
                hasBackground = enabled,
                backgroundColorArgb = bgColor,
                backgroundPaddingHFraction = bgWidth,
                backgroundPaddingVFraction = bgHeight,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Enable Background", fontSize = 11.sp, color = EditorStudioTokens.TextPrimary)
            Switch(checked = enabled, onCheckedChange = { enabled = it; push() })
        }
        if (enabled) {
            TextColorSwatchGrid(
                selectedArgb = bgColor,
                title = "Background Color",
                extraSwatches = listOf(TextOverlayStyle.COLOR_BG_DARK_GLASS, 0x99000000L, 0xCC1E293BL),
                onColorChange = { argb -> bgColor = argb; push() },
            )
            CompactMenuSlider("BG Width", "${(bgWidth * 100f).roundToInt()}%", bgWidth, 0f..0.25f) { bgWidth = it; push() }
            CompactMenuSlider("BG Height", "${(bgHeight * 100f).roundToInt()}%", bgHeight, 0f..0.18f) { bgHeight = it; push() }
        }
    }
}

@Composable
internal fun ContextualTextTransformSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    var fontSize by remember(clip.id, style.textSizeFraction) { mutableFloatStateOf(style.fontSizeSp) }
    var locked by remember(clip.id, style.aspectRatioLocked) { mutableStateOf(style.aspectRatioLocked) }
    var scaleX by remember(clip.id, style.scaleX) { mutableFloatStateOf(style.scaleX) }
    var scaleY by remember(clip.id, style.scaleY) { mutableFloatStateOf(style.scaleY) }
    var rotation by remember(clip.id, clip.rotationDegrees) { mutableFloatStateOf(clip.rotationDegrees.toFloat()) }

    fun pushStyle() {
        applyTextStyle(clip, onEvent) {
            it.copy(
                textSizeFraction = (fontSize / 360f).coerceIn(
                    TextOverlayStyle.MIN_TEXT_SIZE_FRACTION,
                    TextOverlayStyle.MAX_TEXT_SIZE_FRACTION,
                ),
                aspectRatioLocked = locked,
                scaleX = scaleX,
                scaleY = scaleY,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CompactMenuSlider("Text Size", "${fontSize.roundToInt()} sp", fontSize, 12f..56f) {
            fontSize = it; pushStyle()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (locked) "Aspect Ratio: Locked" else "Aspect Ratio: Unlocked",
                fontSize = 10.5.sp,
                color = EditorStudioTokens.TextPrimary,
            )
            Switch(
                checked = locked,
                onCheckedChange = { nowLocked ->
                    locked = nowLocked
                    if (nowLocked) {
                        val avg = (scaleX + scaleY) / 2f
                        scaleX = avg
                        scaleY = avg
                    }
                    pushStyle()
                },
            )
        }
        if (locked) {
            CompactMenuSlider("Scale", "${(scaleX * 100f).roundToInt()}%", scaleX, 0.25f..3.0f) {
                scaleX = it; scaleY = it; pushStyle()
            }
        } else {
            CompactMenuSlider("Width Scale", "${(scaleX * 100f).roundToInt()}%", scaleX, 0.25f..3.0f) {
                scaleX = it; pushStyle()
            }
            CompactMenuSlider("Height Scale", "${(scaleY * 100f).roundToInt()}%", scaleY, 0.25f..3.0f) {
                scaleY = it; pushStyle()
            }
        }
        CompactMenuSlider("Rotate", "${rotation.roundToInt()}°", rotation, -180f..180f) { deg ->
            rotation = deg
            onEvent(
                EditorEvent.ApplyTextPosition(
                    centerX = clip.overlayCenterX,
                    centerY = clip.overlayCenterY,
                    widthFraction = clip.overlayWidthFraction,
                    rotationDegrees = deg.roundToInt(),
                ),
            )
        }
        MiniPresetChip(label = "Reset Transform", selected = false, accent = EditorStudioTokens.TextSecondary) {
            fontSize = TextOverlayStyle.DEFAULT_TEXT_SIZE_FRACTION * 360f
            locked = true
            scaleX = 1f
            scaleY = 1f
            rotation = 0f
            pushStyle()
            onEvent(
                EditorEvent.ApplyTextPosition(
                    centerX = 0.5f,
                    centerY = 0.5f,
                    widthFraction = clip.overlayWidthFraction,
                    rotationDegrees = 0,
                ),
            )
        }
    }
}

@Composable
internal fun ContextualTextBorderSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    var strokeFrac by remember(clip.id, style.strokeWidthFraction) { mutableFloatStateOf(style.strokeWidthFraction) }
    var strokeColor by remember(clip.id, style.strokeColorArgb) { mutableLongStateOf(style.strokeColorArgb) }

    fun push() {
        applyTextStyle(clip, onEvent) {
            it.copy(
                strokeWidthFraction = strokeFrac,
                strokeColorArgb = strokeColor,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CompactMenuSlider("Border Width", "${(strokeFrac * 100f).roundToInt()}%", strokeFrac, 0f..0.22f) {
            strokeFrac = it; push()
        }
        if (strokeFrac > 0.001f) {
            TextColorSwatchGrid(
                selectedArgb = strokeColor,
                title = "Border Color",
                onColorChange = { argb -> strokeColor = argb; push() },
            )
        }
    }
}

@Composable
internal fun ContextualTextGlowSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    var tab by remember(clip.id) { mutableIntStateOf(0) } // 0=Outer Glow, 1=Inner Glow
    var outerOn by remember(clip.id, style.outerGlowEnabled) { mutableStateOf(style.outerGlowEnabled) }
    var outerColor by remember(clip.id, style.outerGlowColorArgb) { mutableLongStateOf(style.outerGlowColorArgb) }
    var outerRadius by remember(clip.id, style.outerGlowRadius) { mutableFloatStateOf(style.outerGlowRadius) }
    var outerStrength by remember(clip.id, style.outerGlowStrength) { mutableFloatStateOf(style.outerGlowStrength) }

    var innerOn by remember(clip.id, style.innerGlowEnabled) { mutableStateOf(style.innerGlowEnabled) }
    var innerColor by remember(clip.id, style.innerGlowColorArgb) { mutableLongStateOf(style.innerGlowColorArgb) }
    var innerRadius by remember(clip.id, style.innerGlowRadius) { mutableFloatStateOf(style.innerGlowRadius) }
    var innerStrength by remember(clip.id, style.innerGlowStrength) { mutableFloatStateOf(style.innerGlowStrength) }

    fun push() {
        applyTextStyle(clip, onEvent) {
            it.copy(
                outerGlowEnabled = outerOn,
                outerGlowColorArgb = outerColor,
                outerGlowRadius = outerRadius,
                outerGlowStrength = outerStrength,
                innerGlowEnabled = innerOn,
                innerGlowColorArgb = innerColor,
                innerGlowRadius = innerRadius,
                innerGlowStrength = innerStrength,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Outer Glow" to outerOn, "Inner Glow" to innerOn).forEachIndexed { idx, (lbl, active) ->
                val sel = tab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) EditorStudioTokens.SelectionGold.copy(alpha = 0.24f) else EditorStudioTokens.ChromeElevated)
                        .border(
                            1.dp,
                            when {
                                sel -> EditorStudioTokens.SelectionGold
                                active -> EditorStudioTokens.AccentConfirmGreen.copy(alpha = 0.6f)
                                else -> EditorStudioTokens.Hairline
                            },
                            RoundedCornerShape(6.dp),
                        )
                        .clickable { tab = idx },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(lbl, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = EditorStudioTokens.TextPrimary)
                }
            }
        }
        if (tab == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Outer Glow", fontSize = 11.sp, color = EditorStudioTokens.TextPrimary)
                Switch(checked = outerOn, onCheckedChange = { outerOn = it; push() })
            }
            if (outerOn) {
                TextColorSwatchGrid(
                    selectedArgb = outerColor,
                    title = "Outer Glow Color",
                    onColorChange = { argb -> outerColor = argb; push() },
                )
                CompactMenuSlider("Radius / Spread", "${outerRadius.roundToInt()} px", outerRadius, 1f..32f) {
                    outerRadius = it; push()
                }
                CompactMenuSlider("Strength", "${(outerStrength * 100f).roundToInt()}%", outerStrength, 0f..1f) {
                    outerStrength = it; push()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Inner Glow", fontSize = 11.sp, color = EditorStudioTokens.TextPrimary)
                Switch(checked = innerOn, onCheckedChange = { innerOn = it; push() })
            }
            if (innerOn) {
                TextColorSwatchGrid(
                    selectedArgb = innerColor,
                    title = "Inner Glow Color",
                    onColorChange = { argb -> innerColor = argb; push() },
                )
                CompactMenuSlider("Radius / Spread", "${innerRadius.roundToInt()} px", innerRadius, 1f..24f) {
                    innerRadius = it; push()
                }
                CompactMenuSlider("Strength", "${(innerStrength * 100f).roundToInt()}%", innerStrength, 0f..1f) {
                    innerStrength = it; push()
                }
            }
        }
    }
}

@Composable
internal fun ContextualTextAlignmentSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    var align by remember(clip.id, style.alignment) { mutableStateOf(style.alignment) }
    var spacing by remember(clip.id, style.letterSpacingEm) { mutableFloatStateOf(style.letterSpacingEm) }

    fun push() {
        applyTextStyle(clip, onEvent) {
            it.copy(alignment = align, letterSpacingEm = spacing)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                TextAlignment.LEFT to "Left",
                TextAlignment.CENTER to "Center",
                TextAlignment.RIGHT to "Right",
            ).forEach { (mode, lbl) ->
                Box(modifier = Modifier.weight(1f)) {
                    MiniPresetChip(
                        label = lbl,
                        selected = align == mode,
                        accent = EditorStudioTokens.TrackText,
                    ) { align = mode; push() }
                }
            }
        }
        CompactMenuSlider("Letter Spacing", String.format(Locale.US, "%.2fem", spacing), spacing, 0f..0.25f) {
            spacing = it; push()
        }
    }
}

@Composable
internal fun ContextualText3dSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    var enabled by remember(clip.id, style.is3dEnabled) { mutableStateOf(style.is3dEnabled) }
    var depth by remember(clip.id, style.depth3d) { mutableFloatStateOf(style.depth3d) }
    var angle by remember(clip.id, style.angle3dDegrees) { mutableFloatStateOf(style.angle3dDegrees) }
    var color3d by remember(clip.id, style.color3dArgb) { mutableLongStateOf(style.color3dArgb) }

    fun push() {
        applyTextStyle(clip, onEvent) {
            it.copy(
                is3dEnabled = enabled,
                depth3d = depth,
                angle3dDegrees = angle,
                color3dArgb = color3d,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Enable 3D Text", fontSize = 11.sp, color = EditorStudioTokens.TextPrimary)
            Switch(checked = enabled, onCheckedChange = { enabled = it; push() })
        }
        if (enabled) {
            CompactMenuSlider("Depth", "${depth.roundToInt()} px", depth, 1f..20f) { depth = it; push() }
            CompactMenuSlider("Angle", "${angle.roundToInt()}°", angle, 0f..360f) { angle = it; push() }
            TextColorSwatchGrid(
                selectedArgb = color3d,
                title = "3D Extrusion Color",
                extraSwatches = listOf(TextOverlayStyle.COLOR_DEFAULT_3D, 0xFF0F172AL, 0xFF7C2D12L),
                onColorChange = { argb -> color3d = argb; push() },
            )
        }
    }
}


private val FX_GLOW_SWATCHES: List<Pair<String, Int>> = listOf(
    "Warm Gold" to 0xFFFFE0A3.toInt(),
    "Pure White" to 0xFFFFFFFF.toInt(),
    "Neon Cyan" to 0xFF38BDF8.toInt(),
    "Electric Pink" to 0xFFF472B6.toInt(),
    "Emerald" to 0xFF34D399.toInt(),
    "Crimson" to 0xFFFB7185.toInt(),
    "Amber" to 0xFFF59E0B.toInt(),
    "Violet" to 0xFFA78BFA.toInt(),
)

/**
 * Per-FX-preset adjustment panel shown when an FX layer is selected and the user opens Adjust.
 * Surfaces only the effect-specific parameters (e.g. Glow color/strength/radius/threshold,
 * Motion Blur intensity/angle, Rain Glass density/blur/refraction, Color Isolation target hue, etc.)
 * instead of generic global Brightness/Contrast/Saturation sliders.
 */
@Composable
internal fun ContextualFxAdjustmentsSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val fxId = remember(clip.id, clip.mediaUri) { FloraFxRuntime.fxIdFromClip(clip) ?: "fx_generic" }
    val presetDefault = remember(fxId) { FloraFxRuntime.fxPresetEffects(fxId) }
    var fx by remember(clip.id) { mutableStateOf(clip.visualEffects ?: presetDefault) }

    LaunchedEffect(clip.visualEffects) {
        val incoming = clip.visualEffects
        if (incoming != null && incoming != fx) {
            fx = incoming
        }
    }

    fun emitFx(next: ClipVisualEffects) {
        val clean = next.sanitized()
        fx = clean
        onEvent(EditorEvent.ApplyClipEffects(clean, keepDialogOpen = true))
    }

    val titleLabel = when (fxId) {
        "fx_glow" -> "Glow Controls"
        "fx_sparkle" -> "Sparkle Glow Controls"
        "fx_auto_hdr" -> "Auto HDR Controls"
        "fx_glitch" -> "Glitch Controls"
        "fx_rgb_split" -> "RGB Split Controls"
        "fx_slow" -> "Motion Blur Controls"
        "fx_vignette" -> "Vignette Controls"
        "fx_grain" -> "Film Grain Controls"
        "fx_pixelate" -> "Pixelate Controls"
        "fx_distortion" -> "Distortion & Rain Controls"
        "fx_light_leak" -> "Light Leak Controls"
        "fx_color_iso" -> "Color Isolation Controls"
        else -> "FX Controls"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 52.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(
            text = titleLabel,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = EditorStudioTokens.TrackFx,
        )

        when (fxId) {
            "fx_glow", "fx_sparkle" -> {
                val glow = fx.glow ?: GlowConfig(enabled = true, intensity = 2.6f, scattering = 8f, threshold = 0.35f)
                Text(
                    text = "Glow Color",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorStudioTokens.TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for ((_, argb) in FX_GLOW_SWATCHES) {
                        val isPicked = glow.glowColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (isPicked) 2.dp else 1.dp,
                                    color = if (isPicked) EditorStudioTokens.SelectionGold else Color.White.copy(alpha = 0.35f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    emitFx(fx.copy(glow = glow.copy(enabled = true, glowColorArgb = argb)))
                                },
                        )
                    }
                }
                CompactMenuSlider("Glow Strength", "${(glow.intensity * 10f).roundToInt()}%", glow.intensity.coerceIn(0f, 10f), 0f..10f) { v ->
                    emitFx(fx.copy(glow = glow.copy(enabled = v > 0.01f, intensity = v)))
                }
                CompactMenuSlider("Glow Radius", "${glow.scattering.roundToInt()}px", glow.scattering.coerceIn(0.5f, 15f), 0.5f..15f) { v ->
                    emitFx(fx.copy(glow = glow.copy(enabled = true, scattering = v)))
                }
                CompactMenuSlider("Threshold", "${(glow.threshold * 100f).roundToInt()}%", glow.threshold.coerceIn(0f, 0.95f), 0f..0.95f) { v ->
                    emitFx(fx.copy(glow = glow.copy(enabled = true, threshold = v)))
                }
                if (fxId == "fx_sparkle") {
                    CompactMenuSlider("Sparkle Halo", "${(fx.halation * 100f).roundToInt()}%", fx.halation, 0f..1f) { v ->
                        emitFx(fx.copy(halation = v))
                    }
                } else {
                    CompactMenuSlider("Ambient Lift", "${(fx.brightness * 200f).roundToInt()}", fx.brightness, -0.3f..0.3f) { v ->
                        emitFx(fx.copy(brightness = v))
                    }
                }
            }

            "fx_auto_hdr" -> {
                CompactMenuSlider("HDR Contrast", "${(fx.contrast * 200f).roundToInt()}", fx.contrast, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(contrast = v))
                }
                CompactMenuSlider("Vibrance", "${fx.saturation.roundToInt()}", fx.saturation, -100f..100f) { v ->
                    emitFx(fx.copy(saturation = v))
                }
                CompactMenuSlider("Highlights", "${(fx.highlights * 100f).roundToInt()}", fx.highlights, -1f..1f) { v ->
                    emitFx(fx.copy(highlights = v))
                }
                CompactMenuSlider("Shadows", "${(fx.shadows * 100f).roundToInt()}", fx.shadows, -1f..1f) { v ->
                    emitFx(fx.copy(shadows = v))
                }
                CompactMenuSlider("HDR Detail", "${(fx.sharpen * 100f).roundToInt()}%", fx.sharpen, 0f..1f) { v ->
                    emitFx(fx.copy(sharpen = v))
                }
            }

            "fx_glitch", "fx_rgb_split" -> {
                CompactMenuSlider(
                    label = if (fxId == "fx_rgb_split") "RGB Shift" else "Glitch Tear",
                    valueText = "${(fx.slitScan * 100f).roundToInt()}%",
                    value = fx.slitScan,
                    range = 0f..1f,
                ) { v -> emitFx(fx.copy(slitScan = v)) }
                CompactMenuSlider("CRT Scanlines", "${(fx.crtRetro * 100f).roundToInt()}%", fx.crtRetro, 0f..1f) { v ->
                    emitFx(fx.copy(crtRetro = v))
                }
                CompactMenuSlider("Color Punch", "${(fx.lookIntensity * 100f).roundToInt()}%", fx.lookIntensity, 0f..1f) { v ->
                    emitFx(fx.copy(lookIntensity = v))
                }
                CompactMenuSlider("Chroma Hue", "${fx.hue.roundToInt()}°", fx.hue, -180f..180f) { v ->
                    emitFx(fx.copy(hue = v))
                }
                CompactMenuSlider("Contrast", "${(fx.contrast * 200f).roundToInt()}", fx.contrast, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(contrast = v))
                }
            }

            "fx_slow" -> {
                val mb = fx.motionBlur ?: MotionBlurConfig(intensity = 0.78f, angleDegrees = 0f)
                CompactMenuSlider("Blur Intensity", "${(mb.intensity * 100f).roundToInt()}%", mb.intensity, 0f..1f) { v ->
                    emitFx(fx.copy(motionBlur = mb.copy(intensity = v)))
                }
                CompactMenuSlider("Blur Angle", "${mb.angleDegrees.roundToInt()}°", mb.angleDegrees, -180f..180f) { v ->
                    emitFx(fx.copy(motionBlur = mb.copy(angleDegrees = v)))
                }
            }

            "fx_vignette" -> {
                CompactMenuSlider("Vignette", "${(fx.vignette * 100f).roundToInt()}%", fx.vignette, 0f..1f) { v ->
                    emitFx(fx.copy(vignette = v))
                }
                CompactMenuSlider("Exposure", "${(fx.brightness * 200f).roundToInt()}", fx.brightness, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(brightness = v))
                }
                CompactMenuSlider("Contrast", "${(fx.contrast * 200f).roundToInt()}", fx.contrast, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(contrast = v))
                }
                CompactMenuSlider("Warmth", "${(fx.warmth * 200f).roundToInt()}", fx.warmth, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(warmth = v))
                }
            }

            "fx_grain" -> {
                CompactMenuSlider("Grain Amount", "${(fx.filmGrain * 100f).roundToInt()}%", fx.filmGrain, 0f..1f) { v ->
                    emitFx(fx.copy(filmGrain = v))
                }
                CompactMenuSlider("Film Look", "${(fx.lookIntensity * 100f).roundToInt()}%", fx.lookIntensity, 0f..1f) { v ->
                    emitFx(fx.copy(lookIntensity = v))
                }
                CompactMenuSlider("Contrast", "${(fx.contrast * 200f).roundToInt()}", fx.contrast, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(contrast = v))
                }
                CompactMenuSlider("Warmth", "${(fx.warmth * 200f).roundToInt()}", fx.warmth, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(warmth = v))
                }
            }

            "fx_pixelate" -> {
                CompactMenuSlider("Mosaic / Dots", "${(fx.halftone * 100f).roundToInt()}%", fx.halftone, 0f..1f) { v ->
                    emitFx(fx.copy(halftone = v))
                }
                CompactMenuSlider("Edge Crispness", "${(fx.sharpen * 100f).roundToInt()}%", fx.sharpen, 0f..1f) { v ->
                    emitFx(fx.copy(sharpen = v))
                }
                CompactMenuSlider("Contrast", "${(fx.contrast * 200f).roundToInt()}", fx.contrast, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(contrast = v))
                }
            }

            "fx_distortion" -> {
                val rain = fx.rainGlass ?: RainGlassConfig.forPreset(RainGlassPreset.SOFT_MIST)
                CompactMenuSlider("Warp Strength", "${(fx.flowWarp * 100f).roundToInt()}%", fx.flowWarp, 0f..1f) { v ->
                    emitFx(fx.copy(flowWarp = v))
                }
                CompactMenuSlider("Wave Shift", "${(fx.slitScan * 100f).roundToInt()}%", fx.slitScan, 0f..1f) { v ->
                    emitFx(fx.copy(slitScan = v))
                }
                CompactMenuSlider("Rain Density", "${(rain.density * 100f).roundToInt()}%", rain.density, 0f..1f) { v ->
                    emitFx(fx.copy(rainGlass = rain.copy(enabled = v > 0.01f, density = v)))
                }
                CompactMenuSlider("Glass Blur", "${(rain.fogBlur * 50f).roundToInt()}%", rain.fogBlur.coerceIn(0f, 2f), 0f..2f) { v ->
                    emitFx(fx.copy(rainGlass = rain.copy(enabled = true, fogBlur = v)))
                }
                CompactMenuSlider("Refraction", "${(rain.refraction * 66f).roundToInt()}%", rain.refraction.coerceIn(0f, 1.5f), 0f..1.5f) { v ->
                    emitFx(fx.copy(rainGlass = rain.copy(enabled = true, refraction = v)))
                }
            }

            "fx_light_leak" -> {
                CompactMenuSlider("Leak Strength", "${(fx.halation * 100f).roundToInt()}%", fx.halation, 0f..1f) { v ->
                    emitFx(fx.copy(halation = v))
                }
                CompactMenuSlider("Warmth", "${(fx.warmth * 200f).roundToInt()}", fx.warmth, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(warmth = v))
                }
                CompactMenuSlider("Exposure Glow", "${(fx.brightness * 200f).roundToInt()}", fx.brightness, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(brightness = v))
                }
                CompactMenuSlider("Tint", "${(fx.tint * 200f).roundToInt()}", fx.tint, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(tint = v))
                }
                CompactMenuSlider("Look Mix", "${(fx.lookIntensity * 100f).roundToInt()}%", fx.lookIntensity, 0f..1f) { v ->
                    emitFx(fx.copy(lookIntensity = v))
                }
            }

            "fx_color_iso" -> {
                val targetHue = fx.selectiveHueTarget.coerceIn(0f, 360f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Isolated Color",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EditorStudioTokens.TextSecondary,
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.hsv(targetHue, 0.9f, 0.95f))
                            .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(4.dp)),
                    )
                }
                CompactMenuSlider("Target Hue", "${targetHue.roundToInt()}°", targetHue, 0f..360f) { v ->
                    emitFx(fx.copy(selectiveHueTarget = v))
                }
                CompactMenuSlider("Isolation", "${(fx.selectiveHueStrength * 100f).roundToInt()}%", fx.selectiveHueStrength, 0f..1f) { v ->
                    emitFx(fx.copy(selectiveHueStrength = v))
                }
                CompactMenuSlider("Contrast", "${(fx.contrast * 200f).roundToInt()}", fx.contrast, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(contrast = v))
                }
            }

            else -> {
                CompactMenuSlider("Effect Mix", "${(fx.lookIntensity * 100f).roundToInt()}%", fx.lookIntensity, 0f..1f) { v ->
                    emitFx(fx.copy(lookIntensity = v))
                }
                CompactMenuSlider("Contrast", "${(fx.contrast * 200f).roundToInt()}", fx.contrast, -0.5f..0.5f) { v ->
                    emitFx(fx.copy(contrast = v))
                }
                CompactMenuSlider("Saturation", "${fx.saturation.roundToInt()}", fx.saturation, -100f..100f) { v ->
                    emitFx(fx.copy(saturation = v))
                }
            }
        }

        SubpageActionRow("Reset FX", Icons.Rounded.Refresh, EditorStudioTokens.TextSecondary) {
            emitFx(presetDefault)
        }
    }
}


private val CHROMA_KEY_COMPACT_PRESETS: List<Triple<String, String, Long>> = listOf(
    Triple("Green", "#00FF00", 0xFF00FF00L),
    Triple("Studio", "#00B140", 0xFF00B140L),
    Triple("Blue", "#0047BB", 0xFF0047BBL),
    Triple("Cyan", "#00D4FF", 0xFF00D4FFL),
    Triple("Red", "#E11D48", 0xFFE11D48L),
    Triple("White", "#FFFFFF", 0xFFFFFFFFL),
    Triple("Black", "#000000", 0xFF000000L),
)

private fun parseChromaHexToArgbLong(hex: String): Long {
    val clean = hex.trim().removePrefix("#")
    val rgb = clean.toLongOrNull(16) ?: 0x00FF00L
    return (0xFF000000L or (rgb and 0xFFFFFFL))
}

private fun argbLongToChromaHex(argb: Long): String =
    String.format("#%06X", (argb.toInt() and 0xFFFFFF))

/**
 * Compact studio Chroma Key subpage matching all other contextual tools, featuring
 * live preview, preset swatches, custom HSV color wheel, and direct Preview Eyedropper sampling.
 */
@Composable
internal fun ContextualChromaKeySubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val initial = remember(clip.id) { clip.chromaKey.sanitized() }
    var enabled by remember(clip.id) { mutableStateOf(initial.enabled) }
    var keyColorHex by remember(clip.id) { mutableStateOf(initial.keyColorHex) }
    var similarity by remember(clip.id) { mutableFloatStateOf(initial.similarity) }
    var smoothness by remember(clip.id) { mutableFloatStateOf(initial.smoothness) }
    var spill by remember(clip.id) { mutableFloatStateOf(initial.spillSuppression) }
    var edgeChoke by remember(clip.id) { mutableFloatStateOf(initial.edgeChoke) }
    var edgeFeather by remember(clip.id) { mutableFloatStateOf(initial.edgeFeather) }
    var showCustomWheel by remember(clip.id) { mutableStateOf(false) }

    val previewSampler = LocalPreviewColorSampler.current
    val currentArgb = remember(keyColorHex) { parseChromaHexToArgbLong(keyColorHex) }

    fun emitLiveChroma() {
        onEvent(
            EditorEvent.ApplyChromaKey(
                config = ChromaKeyConfig(
                    enabled = enabled,
                    keyColorHex = keyColorHex,
                    similarity = similarity,
                    smoothness = smoothness,
                    spillSuppression = spill,
                    edgeChoke = edgeChoke,
                    edgeFeather = edgeFeather,
                ),
                keepDialogOpen = true,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 52.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MiniPresetChip(
                    label = if (enabled) "Chroma ON" else "Chroma OFF",
                    selected = enabled,
                    accent = EditorStudioTokens.AccentConfirmGreen,
                ) {
                    enabled = !enabled
                    emitLiveChroma()
                }
                Text(
                    text = keyColorHex.uppercase(),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EditorStudioTokens.TextSecondary,
                )
            }
            if (previewSampler != null) {
                Surface(
                    onClick = {
                        previewSampler(
                            currentArgb,
                            { picked ->
                                keyColorHex = argbLongToChromaHex(picked)
                                enabled = true
                                emitLiveChroma()
                            },
                            {},
                        )
                    },
                    shape = RoundedCornerShape(7.dp),
                    color = EditorStudioTokens.ChromeElevated,
                    modifier = Modifier.border(
                        1.dp,
                        EditorStudioTokens.SelectionGold.copy(alpha = 0.7f),
                        RoundedCornerShape(7.dp),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Colorize,
                            contentDescription = "Pick key color from preview",
                            tint = EditorStudioTokens.SelectionGold,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Pick",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EditorStudioTokens.TextPrimary,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            StudioCustomColorButton(
                selectedArgb = currentArgb,
                onClick = { showCustomWheel = true },
                size = 24.dp,
            )
            for ((_, hexStr, argb) in CHROMA_KEY_COMPACT_PRESETS) {
                val selected = keyColorHex.equals(hexStr, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(argb.toInt()))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) EditorStudioTokens.SelectionGold else Color.White.copy(alpha = 0.3f),
                            shape = CircleShape,
                        )
                        .clickable {
                            keyColorHex = hexStr
                            enabled = true
                            emitLiveChroma()
                        },
                )
            }
        }

        CompactMenuSlider("Similarity", "${(similarity * 100f).roundToInt()}%", similarity, 0.01f..0.85f) { v ->
            similarity = v; enabled = true; emitLiveChroma()
        }
        CompactMenuSlider("Smoothness", "${(smoothness * 100f).roundToInt()}%", smoothness, 0f..0.5f) { v ->
            smoothness = v; enabled = true; emitLiveChroma()
        }
        CompactMenuSlider("Spill Suppress", "${(spill * 100f).roundToInt()}%", spill, 0f..1f) { v ->
            spill = v; enabled = true; emitLiveChroma()
        }
        CompactMenuSlider("Edge Choke", "${(edgeChoke * 100f).roundToInt()}%", edgeChoke, -0.5f..0.5f) { v ->
            edgeChoke = v; enabled = true; emitLiveChroma()
        }
        CompactMenuSlider("Edge Feather", "${(edgeFeather * 100f).roundToInt()}%", edgeFeather, 0f..1f) { v ->
            edgeFeather = v; enabled = true; emitLiveChroma()
        }

        SubpageActionRow("Reset Chroma Key", Icons.Rounded.Refresh, EditorStudioTokens.TextSecondary) {
            val defaults = ChromaKeyConfig(enabled = false)
            enabled = false
            keyColorHex = defaults.keyColorHex
            similarity = defaults.similarity
            smoothness = defaults.smoothness
            spill = defaults.spillSuppression
            edgeChoke = defaults.edgeChoke
            edgeFeather = defaults.edgeFeather
            emitLiveChroma()
        }
    }

    if (showCustomWheel) {
        StudioColorWheelDialog(
            title = "Chroma Key Color",
            initialArgb = currentArgb,
            onDismiss = { showCustomWheel = false },
            onColorSelected = { pickedArgb ->
                keyColorHex = argbLongToChromaHex(pickedArgb)
                enabled = true
                showCustomWheel = false
                emitLiveChroma()
            },
        )
    }
}


@Composable
internal fun ContextualTextFontsSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    var family by remember(clip.id, style.fontFamily) { mutableStateOf(style.fontFamily) }
    var bold by remember(clip.id, style.isBold) { mutableStateOf(style.isBold) }
    var italic by remember(clip.id, style.isItalic) { mutableStateOf(style.isItalic) }
    var spacing by remember(clip.id, style.letterSpacingEm) { mutableFloatStateOf(style.letterSpacingEm) }

    fun push() {
        applyTextStyle(clip, onEvent) {
            it.copy(
                fontFamily = family,
                isBold = bold,
                isItalic = italic,
                letterSpacingEm = spacing,
                customFontPath = null,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Font Family", fontSize = 10.sp, color = EditorStudioTokens.TextMuted)
        val families = listOf(
            TextFontFamily.SANS to "Sans",
            TextFontFamily.SERIF to "Serif",
            TextFontFamily.MONOSPACE to "Mono",
            TextFontFamily.CONDENSED to "Condensed",
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((fam, label) in families) {
                val sel = family == fam
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) EditorStudioTokens.SelectionGold.copy(alpha = 0.22f) else EditorStudioTokens.ChromeElevated)
                        .border(
                            1.dp,
                            if (sel) EditorStudioTokens.SelectionGold else EditorStudioTokens.Hairline,
                            RoundedCornerShape(6.dp),
                        )
                        .clickable { family = fam; push() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        fontSize = 10.sp,
                        color = if (sel) EditorStudioTokens.SelectionGold else EditorStudioTokens.TextPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (bold) EditorStudioTokens.SelectionGold.copy(alpha = 0.22f) else EditorStudioTokens.ChromeElevated)
                    .border(1.dp, if (bold) EditorStudioTokens.SelectionGold else EditorStudioTokens.Hairline, RoundedCornerShape(6.dp))
                    .clickable { bold = !bold; push() },
                contentAlignment = Alignment.Center,
            ) {
                Text("Bold", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (bold) EditorStudioTokens.SelectionGold else EditorStudioTokens.TextPrimary)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (italic) EditorStudioTokens.SelectionGold.copy(alpha = 0.22f) else EditorStudioTokens.ChromeElevated)
                    .border(1.dp, if (italic) EditorStudioTokens.SelectionGold else EditorStudioTokens.Hairline, RoundedCornerShape(6.dp))
                    .clickable { italic = !italic; push() },
                contentAlignment = Alignment.Center,
            ) {
                Text("Italic", fontSize = 11.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = if (italic) EditorStudioTokens.SelectionGold else EditorStudioTokens.TextPrimary)
            }
        }
        CompactMenuSlider(
            label = "Letter Spacing",
            valueText = "${(spacing * 100f).roundToInt()}%",
            value = spacing,
            range = TextOverlayStyle.MIN_LETTER_SPACING_EM..TextOverlayStyle.MAX_LETTER_SPACING_EM,
        ) {
            spacing = it
            push()
        }
    }
}

@Composable
internal fun ContextualTextCurveSubpage(
    clip: Clip,
    onEvent: (EditorEvent) -> Unit,
) {
    val style = clip.textStyle?.sanitized() ?: TextOverlayStyle()
    var enabled by remember(clip.id, style.curveAmount) { mutableStateOf(kotlin.math.abs(style.curveAmount) > 0.01f) }
    var curve by remember(clip.id, style.curveAmount) { mutableFloatStateOf(style.curveAmount) }

    fun push() {
        applyTextStyle(clip, onEvent) {
            it.copy(curveAmount = if (enabled) curve else 0f)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Enable Curve", fontSize = 11.sp, color = EditorStudioTokens.TextPrimary)
            Switch(
                checked = enabled,
                onCheckedChange = { on ->
                    enabled = on
                    if (on && kotlin.math.abs(curve) < 0.05f) curve = 0.35f
                    push()
                },
            )
        }
        if (enabled) {
            CompactMenuSlider(
                label = "Curve Arch",
                valueText = "${(curve * 100f).roundToInt()}%",
                value = curve,
                range = -1f..1f,
            ) {
                curve = it
                push()
            }
        }
    }
}
