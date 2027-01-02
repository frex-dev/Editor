package com.projectmediapro.app.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectmediapro.app.settings.StudioRadialStyle
import com.projectmediapro.app.settings.StudioUiPreferences
import com.projectmediapro.core.designsystem.theme.MediaProMotionEasing
import com.projectmediapro.core.model.ExportBitrate
import com.projectmediapro.core.model.ExportCodec
import com.projectmediapro.core.model.ExportContainer
import com.projectmediapro.core.model.ExportFrameRate
import com.projectmediapro.core.model.ExportQuality
import com.projectmediapro.core.model.TimelineSanitizer
import com.projectmediapro.core.model.audioClips
import com.projectmediapro.core.model.videoClips
import java.io.File
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Navigation state inside the KineMaster-inspired right-side circular editing menu.
 */
enum class RadialMenuPage(val title: String) {
    MAIN("Tools"),
    LAYER("Layer"),
    FX_LAYERS("FX Effects"),
    AUDIO("Audio"),
    PROJECT("Project"),
    SMART_SIZE("Smart Size"),
}

private data class RadialSubmenuItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * KineMaster-inspired circular radial editing wheel positioned on the right side of the
 * landscape workspace.
 *
 * - Top: **Media** (opens video/photo browser)
 * - Left: **Layer** (Media layer, Text, Effects, Shapes/Stickers, Handwriting/Draw, Captions, News)
 * - Right: **Audio** (Import audio/music/SFX, Beat sync, Volume & mix, Silence cut, Extract audio)
 * - Bottom: **Voice** (Voiceover recording & offline dubbing)
 * - Center: **Project Actions** (Captions, News, Canvas/Ratio, Beats, Snapshot, Template, Export)
 *
 * Every visible button is wired to a real existing editor action; items that require an active
 * video or audio clip automatically select the first eligible clip or show a clear disabled state.
 */
@Composable
fun EditorRadialMenu(
    loaded: EditorUiState.Loaded,
    playheadProvider: () -> Long,
    onEvent: (EditorEvent) -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickOverlay: () -> Unit,
    onSaveAsTemplate: () -> Unit,
    onNavigateBack: () -> Unit = {},
    onToggleFullscreenPreview: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var activePage by rememberSaveable { mutableStateOf(RadialMenuPage.MAIN) }
    val isBusy = loaded.isBusy
    val firstVideoClipId = remember(loaded.project) { loaded.project.videoClips().firstOrNull()?.id }
    val firstAudioClipId = remember(loaded.project) { loaded.project.audioClips().firstOrNull()?.id }
    val hasVideo = firstVideoClipId != null
    val hasAudioOrVideo = firstAudioClipId != null || hasVideo

    val openEffectsForActiveVideo: () -> Unit = {
        val targetId = firstVideoClipId
        if (targetId != null) {
            onEvent(EditorEvent.SelectClip(targetId))
            onEvent(EditorEvent.OpenClipEffects)
        }
    }
    val openVolumeForActiveClip: () -> Unit = {
        val targetId = firstAudioClipId ?: firstVideoClipId
        if (targetId != null) {
            onEvent(EditorEvent.SelectClip(targetId))
            onEvent(EditorEvent.OpenVolume)
        }
    }
    val openSilenceCutForActiveVideo: () -> Unit = {
        val targetId = firstVideoClipId
        if (targetId != null) {
            onEvent(EditorEvent.SelectClip(targetId))
            onEvent(EditorEvent.OpenSilenceCut)
        }
    }
    val extractAudioForActiveVideo: () -> Unit = {
        val targetId = firstVideoClipId
        if (targetId != null) {
            onEvent(EditorEvent.SelectClip(targetId))
            onEvent(EditorEvent.ExtractAudioFromSelected)
        }
    }

    BackHandler(enabled = activePage != RadialMenuPage.MAIN) {
        activePage = when (activePage) {
            RadialMenuPage.FX_LAYERS -> RadialMenuPage.LAYER
            RadialMenuPage.SMART_SIZE -> RadialMenuPage.PROJECT
            else -> RadialMenuPage.MAIN
        }
    }

    Surface(
        color = EditorStudioTokens.ChromePanel,
        modifier = modifier.fillMaxSize(),
    ) {
        AnimatedContent(
            targetState = activePage,
            transitionSpec = {
                val forward = targetState != RadialMenuPage.MAIN
                if (forward) {
                    (slideInHorizontally(tween(220, easing = MediaProMotionEasing.SmoothOut)) { it / 5 } +
                        fadeIn(tween(200, easing = MediaProMotionEasing.SmoothOut)) +
                        scaleIn(initialScale = 0.92f, animationSpec = tween(220, easing = MediaProMotionEasing.SmoothOut))) togetherWith
                        (slideOutHorizontally(tween(160)) { -it / 6 } +
                            fadeOut(tween(140)) +
                            scaleOut(targetScale = 0.94f, animationSpec = tween(160)))
                } else {
                    (slideInHorizontally(tween(200, easing = MediaProMotionEasing.SmoothOut)) { -it / 6 } +
                        fadeIn(tween(180, easing = MediaProMotionEasing.SmoothOut)) +
                        scaleIn(initialScale = 0.94f, animationSpec = tween(200, easing = MediaProMotionEasing.SmoothOut))) togetherWith
                        (slideOutHorizontally(tween(160)) { it / 5 } +
                            fadeOut(tween(140)) +
                            scaleOut(targetScale = 0.92f, animationSpec = tween(160)))
                }
            },
            label = "radial_menu_page",
        ) { page ->
            when (page) {
                RadialMenuPage.MAIN -> {
                    RadialMainWheel(
                        enabled = !isBusy,
                        onMediaClick = onPickVideo,
                        onLayerClick = { activePage = RadialMenuPage.LAYER },
                        onAudioClick = { activePage = RadialMenuPage.AUDIO },
                        onVoiceClick = { onEvent(EditorEvent.OpenVoiceover) },
                        onCenterClick = { activePage = RadialMenuPage.PROJECT },
                    )
                }

                RadialMenuPage.LAYER -> {
                    val items = remember(isBusy, hasVideo, loaded.project) {
                        listOf(
                            RadialSubmenuItem("layer_media", "Media", Icons.Rounded.AddPhotoAlternate, EditorStudioTokens.TrackOverlay, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onPickOverlay()
                            },
                            RadialSubmenuItem("layer_text", "Text", Icons.Rounded.Title, EditorStudioTokens.TrackText, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenAddText)
                            },
                            RadialSubmenuItem("layer_shape", "Shape", Icons.Rounded.CropSquare, EditorStudioTokens.SelectionGold, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.AddDefaultShapeLayer(playheadProvider()))
                            },
                            RadialSubmenuItem("layer_effects", "Effects", Icons.Rounded.AutoFixHigh, EditorStudioTokens.SelectionGold, !isBusy) {
                                activePage = RadialMenuPage.FX_LAYERS
                            },
                            RadialSubmenuItem("layer_sticker", "Stickers", Icons.Rounded.Category, EditorStudioTokens.TrackCaptions, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.AddDefaultShapeLayer(playheadProvider()))
                            },
                            RadialSubmenuItem("layer_draw", "Handwriting", Icons.Rounded.Draw, EditorStudioTokens.TrackVideo, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenAddBrushStroke)
                            },
                            RadialSubmenuItem("layer_captions", "Captions", Icons.Rounded.Subtitles, EditorStudioTokens.TrackCaptions, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenCaptions)
                            },
                            RadialSubmenuItem("layer_news", "News", Icons.Rounded.Newspaper, EditorStudioTokens.TrackNews, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenNewsStudio)
                            },
                        )
                    }
                    RadialSubmenuSheet(
                        title = page.title,
                        accentColor = EditorStudioTokens.TrackOverlay,
                        items = items,
                        onBack = { activePage = RadialMenuPage.MAIN },
                    )
                }

                RadialMenuPage.FX_LAYERS -> {
                    val fxItems = remember(isBusy) {
                        FloraFxCatalog.ALL.map { fx ->
                            RadialSubmenuItem(
                                id = fx.id,
                                label = fx.label,
                                icon = Icons.Rounded.AutoFixHigh,
                                tint = Color(fx.accentArgb.toInt()),
                                enabled = !isBusy,
                            ) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.AddFxEffectLayer(fx.id, fx.label, playheadProvider()))
                            }
                        }
                    }
                    RadialSubmenuSheet(
                        title = page.title,
                        accentColor = EditorStudioTokens.SelectionGold,
                        items = fxItems,
                        onBack = { activePage = RadialMenuPage.LAYER },
                    )
                }

                RadialMenuPage.AUDIO -> {
                    val items = remember(isBusy, hasVideo, hasAudioOrVideo, loaded.project) {
                        listOf(
                            RadialSubmenuItem("audio_import", "Music / SFX", Icons.Rounded.LibraryMusic, EditorStudioTokens.TrackAudio, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onPickAudio()
                            },
                            RadialSubmenuItem("audio_voice", "Voiceover", Icons.Rounded.Mic, EditorStudioTokens.TrackVoice, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenVoiceover)
                            },
                            RadialSubmenuItem("audio_beats", "Beat Sync", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackText, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenBeats)
                            },
                            RadialSubmenuItem("audio_mix", "Volume & EQ", Icons.AutoMirrored.Rounded.VolumeUp, EditorStudioTokens.TrackAudio, !isBusy && hasAudioOrVideo) {
                                activePage = RadialMenuPage.MAIN
                                openVolumeForActiveClip()
                            },
                            RadialSubmenuItem("audio_silence", "Silence Cut", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackVideo, !isBusy && hasVideo) {
                                activePage = RadialMenuPage.MAIN
                                openSilenceCutForActiveVideo()
                            },
                            RadialSubmenuItem("audio_extract", "Extract", Icons.Rounded.AudioFile, EditorStudioTokens.TrackAudio, !isBusy && hasVideo) {
                                activePage = RadialMenuPage.MAIN
                                extractAudioForActiveVideo()
                            },
                        )
                    }
                    RadialSubmenuSheet(
                        title = page.title,
                        accentColor = EditorStudioTokens.TrackAudio,
                        items = items,
                        onBack = { activePage = RadialMenuPage.MAIN },
                    )
                }

                RadialMenuPage.PROJECT -> {
                    val items = remember(isBusy, hasVideo) {
                        listOf(
                            RadialSubmenuItem("proj_back_home", "Back Home", Icons.AutoMirrored.Rounded.ArrowBack, EditorStudioTokens.TextPrimary, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onNavigateBack()
                            },
                            RadialSubmenuItem("proj_preview_fs", "Preview", Icons.Rounded.Fullscreen, EditorStudioTokens.AccentConfirmGreen, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onToggleFullscreenPreview()
                            },
                            RadialSubmenuItem("proj_captions", "Captions", Icons.Rounded.Subtitles, EditorStudioTokens.TrackCaptions, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenCaptions)
                            },
                            RadialSubmenuItem("proj_news", "News", Icons.Rounded.Newspaper, EditorStudioTokens.TrackNews, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenNewsStudio)
                            },
                            RadialSubmenuItem("proj_canvas", "Aspect Ratio", Icons.Rounded.AspectRatio, EditorStudioTokens.TextPrimary, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenCanvas)
                            },
                            RadialSubmenuItem("proj_beats", "Beats", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackText, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenBeats)
                            },
                            RadialSubmenuItem("proj_snapshot", "Snapshot", Icons.Rounded.CameraAlt, EditorStudioTokens.TrackVideo, !isBusy && hasVideo) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.SaveFrameSnapshot(playheadProvider()))
                            },
                            RadialSubmenuItem("proj_template", "Template", Icons.Rounded.DashboardCustomize, EditorStudioTokens.TrackOverlay, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onSaveAsTemplate()
                            },
                            RadialSubmenuItem("proj_smart_size", "Smart Size", Icons.Rounded.DataUsage, EditorStudioTokens.TrackAudio, !isBusy && hasVideo) {
                                activePage = RadialMenuPage.SMART_SIZE
                            },
                            RadialSubmenuItem("proj_export", "Export", Icons.Rounded.FileUpload, EditorStudioTokens.AccentExport, !isBusy) {
                                activePage = RadialMenuPage.MAIN
                                onEvent(EditorEvent.OpenExportQuality)
                            },
                        )
                    }
                    RadialSubmenuSheet(
                        title = page.title,
                        accentColor = EditorStudioTokens.AccentExport,
                        items = items,
                        onBack = { activePage = RadialMenuPage.MAIN },
                    )
                }

                RadialMenuPage.SMART_SIZE -> {
                    RadialSmartSizePanel(
                        loaded = loaded,
                        onBack = { activePage = RadialMenuPage.PROJECT },
                        onStartExport = { quality, fps, videoMbps, audioKbps ->
                            activePage = RadialMenuPage.MAIN
                            onEvent(
                                EditorEvent.StartExport(
                                    quality = quality,
                                    frameRate = fps,
                                    bitrate = ExportBitrate.STANDARD,
                                    container = ExportContainer.MP4,
                                    customVideoBitrateMbps = videoMbps,
                                    audioBitrateKbps = audioKbps,
                                    codec = ExportCodec.H264,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RadialMainWheel(
    enabled: Boolean,
    onMediaClick: () -> Unit,
    onLayerClick: () -> Unit,
    onAudioClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onCenterClick: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val maxCircle = minOf(maxWidth, maxHeight)
        val wheelDiameter = maxCircle.coerceIn(128.dp, 224.dp)
        val centerDiameter = (wheelDiameter * 0.34f).coerceIn(48.dp, 74.dp)
        val quadrantOffset = wheelDiameter * 0.315f
        val quadrantSize = (wheelDiameter * 0.33f).coerceIn(44.dp, 68.dp)
        val compactWheel = wheelDiameter < 168.dp

        val radialStyle = StudioUiPreferences.config.radialStyle
        val neonRingBrush = remember {
            Brush.sweepGradient(
                colors = listOf(
                    Color(0xFF3B82F6),
                    Color(0xFF22C55E),
                    Color(0xFFEF4444),
                    Color(0xFF3B82F6),
                ),
            )
        }
        val wheelBorderModifier = when (radialStyle) {
            StudioRadialStyle.MINIMAL_FLAT -> Modifier.border(
                width = 1.dp,
                color = EditorStudioTokens.BorderSubtle,
                shape = CircleShape,
            )
            StudioRadialStyle.HIGH_CONTRAST -> Modifier.border(
                width = 2.5.dp,
                brush = neonRingBrush,
                shape = CircleShape,
            )
            else -> Modifier.border(
                width = 2.dp,
                brush = neonRingBrush,
                shape = CircleShape,
            )
        }
        Box(
            modifier = Modifier
                .size(wheelDiameter)
                .clip(CircleShape)
                .background(EditorStudioTokens.WheelSurface)
                .then(wheelBorderModifier),
            contentAlignment = Alignment.Center,
        ) {
            // Subtle diagonal divider hairlines matching classic radial NLE wheels
            if (radialStyle != StudioRadialStyle.MINIMAL_FLAT) Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val cx = size.width / 2f
                val cy = size.height / 2f
                val d = r * 0.7071f
                val innerRatio = 0.34f
                drawLine(
                    color = EditorStudioTokens.Hairline,
                    start = Offset(cx - d * innerRatio, cy - d * innerRatio),
                    end = Offset(cx - d, cy - d),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = EditorStudioTokens.Hairline,
                    start = Offset(cx + d * innerRatio, cy - d * innerRatio),
                    end = Offset(cx + d, cy - d),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = EditorStudioTokens.Hairline,
                    start = Offset(cx - d * innerRatio, cy + d * innerRatio),
                    end = Offset(cx - d, cy + d),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = EditorStudioTokens.Hairline,
                    start = Offset(cx + d * innerRatio, cy + d * innerRatio),
                    end = Offset(cx + d, cy + d),
                    strokeWidth = 1.dp.toPx(),
                )
                drawCircle(
                    color = EditorStudioTokens.BorderSubtle,
                    radius = r * 0.39f,
                    center = Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                )
            }

            // Top: Media
            RadialQuadrantButton(
                label = "Media",
                icon = Icons.Rounded.PermMedia,
                iconTint = EditorStudioTokens.TrackVideo,
                enabled = enabled,
                compact = compactWheel,
                size = quadrantSize,
                onClick = onMediaClick,
                modifier = Modifier.offset(y = -quadrantOffset),
            )

            // Left: Layer
            RadialQuadrantButton(
                label = "Layer",
                icon = Icons.Rounded.Layers,
                iconTint = EditorStudioTokens.TrackOverlay,
                enabled = enabled,
                compact = compactWheel,
                size = quadrantSize,
                onClick = onLayerClick,
                modifier = Modifier.offset(x = -quadrantOffset),
            )

            // Right: Audio
            RadialQuadrantButton(
                label = "Audio",
                icon = Icons.Rounded.MusicNote,
                iconTint = EditorStudioTokens.TrackAudio,
                enabled = enabled,
                compact = compactWheel,
                size = quadrantSize,
                onClick = onAudioClick,
                modifier = Modifier.offset(x = quadrantOffset),
            )

            // Bottom: Voice
            RadialQuadrantButton(
                label = "Voice",
                icon = Icons.Rounded.Mic,
                iconTint = EditorStudioTokens.TrackVoice,
                enabled = enabled,
                compact = compactWheel,
                size = quadrantSize,
                onClick = onVoiceClick,
                modifier = Modifier.offset(y = quadrantOffset),
            )

            // Center: Classic Studio Menu Hub (clean solid accent or matte flat)
            val hubBg = when {
                !enabled -> EditorStudioTokens.WheelCenterDisabled
                radialStyle == StudioRadialStyle.MINIMAL_FLAT -> EditorStudioTokens.ChromeElevated
                else -> EditorStudioTokens.WheelCenter
            }
            val hubBorder = when {
                !enabled -> EditorStudioTokens.BorderSubtle
                radialStyle == StudioRadialStyle.MINIMAL_FLAT -> EditorStudioTokens.BorderStrong
                else -> Color.White.copy(alpha = 0.22f)
            }
            val hubBorderModifier = if (enabled && radialStyle != StudioRadialStyle.MINIMAL_FLAT) {
                Modifier.border(1.5.dp, neonRingBrush, CircleShape)
            } else {
                Modifier.border(1.5.dp, hubBorder, CircleShape)
            }
            Box(
                modifier = Modifier
                    .size(centerDiameter)
                    .clip(CircleShape)
                    .background(hubBg)
                    .then(hubBorderModifier)
                    .clickable(
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onCenterClick,
                    )
                    .semantics { contentDescription = "Project menu actions" },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = if (enabled) Color.White else Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(if (compactWheel) 20.dp else 23.dp),
                    )
                    if (!compactWheel) {
                        Text(
                            text = "MENU",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = Color.White.copy(alpha = if (enabled) 0.92f else 0.45f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadialQuadrantButton(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    enabled: Boolean,
    compact: Boolean,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(if (compact) 18.dp else 22.dp),
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = label,
            fontSize = if (compact) 9.sp else 10.sp,
            fontWeight = FontWeight.Medium,
            color = EditorStudioTokens.TextPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun RadialSubmenuSheet(
    title: String,
    accentColor: Color,
    items: List<RadialSubmenuItem>,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(EditorStudioTokens.ChromeBar)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to editing wheel",
                    tint = EditorStudioTokens.TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = EditorStudioTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = EditorStudioTokens.Hairline)
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            items(
                items = items,
                key = { it.id },
            ) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(EditorStudioTokens.ChromeElevated)
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    item.tint.copy(alpha = 0.55f),
                                    Color(0xFF38BDF8).copy(alpha = 0.35f),
                                    Color(0xFF818CF8).copy(alpha = 0.40f),
                                ),
                            ),
                            shape = RoundedCornerShape(6.dp),
                        )
                        .alpha(if (item.enabled) 1f else 0.38f)
                        .clickable(
                            enabled = item.enabled,
                            role = Role.Button,
                            onClick = item.onClick,
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = item.tint,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = EditorStudioTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun RadialSmartSizePanel(
    loaded: EditorUiState.Loaded,
    onBack: () -> Unit,
    onStartExport: (ExportQuality, ExportFrameRate, Float, Int) -> Unit,
) {
    val videoClips = remember(loaded.project) { loaded.project.videoClips() }
    val durationMs = remember(videoClips, loaded.project.durationMs) {
        val mainEnd = videoClips.maxOfOrNull { it.startTimeMs + TimelineSanitizer.effectiveDurationMs(it) } ?: 0L
        (if (mainEnd > 0L) mainEnd else loaded.project.durationMs).coerceAtLeast(1_000L)
    }
    val durationSec = (durationMs / 1000f).coerceAtLeast(1f)

    // Estimate source size from local files when accessible, else 10 Mbps reference baseline
    val sourceSizeMb = remember(videoClips, durationSec) {
        var totalBytes = 0L
        for (c in videoClips) {
            val uri = c.sourceUri
            if (uri.startsWith("/") || uri.startsWith("file://")) {
                val path = uri.removePrefix("file://")
                runCatching {
                    val f = File(path)
                    if (f.exists() && f.isFile) totalBytes += f.length()
                }
            }
        }
        if (totalBytes > 0L) {
            totalBytes / (1024f * 1024f)
        } else {
            (durationSec * 10f / 8f).coerceAtLeast(2f)
        }
    }

    // Hard compression floors: >= 220 kbps video + 48 kbps audio, and max 25x compression vs source
    val minByBitrateMb = ((268f * durationSec) / 8_000f) * 1.06f
    val minByRatioMb = sourceSizeMb / 25f
    val hardMinMb = (ceil(maxOf(minByBitrateMb, minByRatioMb, 1f) * 10f) / 10f)
    val hardMaxMb = maxOf(hardMinMb + 40f, (sourceSizeMb * 1.5f).coerceAtMost(1500f), 250f)

    var targetMb by remember(loaded.project.id, hardMinMb) {
        mutableFloatStateOf(20f.coerceIn(hardMinMb, hardMaxMb))
    }
    var blockedPresetHint by remember(loaded.project.id) { mutableStateOf<String?>(null) }

    // Auto-balanced encoder settings for targetMb (reserve 4% MP4 mux overhead)
    val usableTotalKbps = ((targetMb * 0.96f) * 8_000f) / durationSec
    val audioKbps = when {
        usableTotalKbps < 600f -> 64
        usableTotalKbps < 1_400f -> 96
        usableTotalKbps < 3_500f -> 128
        else -> 192
    }
    val videoKbps = (usableTotalKbps - audioKbps).coerceAtLeast(220f)
    val videoMbps = (videoKbps / 1_000f).coerceIn(0.22f, 50f)
    val (plannedQuality, resLabel, plannedFps, fpsLabel) = when {
        videoKbps < 700f -> QuadSmartSize(ExportQuality.SD_360P, "360p", ExportFrameRate.FPS_30, "30fps")
        videoKbps < 1_500f -> QuadSmartSize(ExportQuality.SD_480P, "480p", ExportFrameRate.FPS_30, "30fps")
        videoKbps < 4_000f -> QuadSmartSize(ExportQuality.HD_720P, "720p", ExportFrameRate.FPS_30, "30fps")
        videoKbps < 9_000f -> QuadSmartSize(ExportQuality.FULL_HD_1080P, "1080p", ExportFrameRate.FPS_30, "30fps")
        else -> QuadSmartSize(ExportQuality.FULL_HD_1080P, "1080p", ExportFrameRate.FPS_60, "60fps")
    }

    val compressionRatio = if (sourceSizeMb > 0.1f) sourceSizeMb / targetMb.coerceAtLeast(0.1f) else 1f
    val heavyLoss = videoKbps < 750f || compressionRatio >= 8f
    val moderateLoss = !heavyLoss && (videoKbps < 1_800f || compressionRatio >= 3.5f)

    val presets = remember {
        listOf(
            "Discord 10M" to 10f,
            "WhatsApp 16M" to 16f,
            "Discord 20M" to 20f,
            "Email 25M" to 25f,
            "Telegram 50M" to 50f,
            "HD 100M" to 100f,
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(EditorStudioTokens.ChromeBar)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Project menu",
                    tint = EditorStudioTokens.TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(EditorStudioTokens.TrackAudio),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Smart Size Export",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = EditorStudioTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = EditorStudioTokens.Hairline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Presets 2x3 grid
            presets.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    rowItems.forEach { (label, mb) ->
                        val allowed = mb >= hardMinMb
                        val selected = allowed && kotlin.math.abs(targetMb - mb) < 0.6f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        selected -> EditorStudioTokens.TrackAudio.copy(alpha = 0.25f)
                                        !allowed -> EditorStudioTokens.ChromeElevated.copy(alpha = 0.45f)
                                        else -> EditorStudioTokens.ChromeElevated
                                    },
                                )
                                .border(
                                    width = if (selected) 1.2.dp else 0.7.dp,
                                    color = if (selected) EditorStudioTokens.TrackAudio else EditorStudioTokens.Hairline,
                                    shape = RoundedCornerShape(6.dp),
                                )
                                .alpha(if (allowed) 1f else 0.45f)
                                .clickable {
                                    if (allowed) {
                                        targetMb = mb.coerceIn(hardMinMb, hardMaxMb)
                                        blockedPresetHint = null
                                    } else {
                                        targetMb = hardMinMb
                                        blockedPresetHint = String.format(
                                            Locale.US,
                                            "%s is below safe limit (min %.1f MB for this video).",
                                            label,
                                            hardMinMb,
                                        )
                                    }
                                }
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 9.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) EditorStudioTokens.TrackAudio else EditorStudioTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Custom target size slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Target Size",
                    fontSize = 9.5.sp,
                    color = EditorStudioTokens.TextSecondary,
                )
                Text(
                    text = String.format(Locale.US, "%.1f MB", targetMb),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = EditorStudioTokens.TrackAudio,
                )
            }
            Slider(
                value = targetMb.coerceIn(hardMinMb, hardMaxMb),
                onValueChange = {
                    targetMb = (it * 10f).roundToInt() / 10f
                    blockedPresetHint = null
                },
                valueRange = hardMinMb..hardMaxMb,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
            )

            // Auto-balanced profile readout
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(EditorStudioTokens.ChromeElevated)
                    .border(0.7.dp, EditorStudioTokens.Hairline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 5.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Auto Profile: $resLabel · $fpsLabel · ${String.format(Locale.US, "%.2f", videoMbps)} Mbps · ${audioKbps}k audio",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EditorStudioTokens.TextPrimary,
                    )
                    Text(
                        text = String.format(Locale.US, "Safe range: %.1f – %.0f MB", hardMinMb, hardMaxMb),
                        fontSize = 8.sp,
                        color = EditorStudioTokens.TextMuted,
                    )
                }
            }

            if (blockedPresetHint != null) {
                Text(
                    text = blockedPresetHint.orEmpty(),
                    fontSize = 8.5.sp,
                    lineHeight = 11.sp,
                    color = EditorStudioTokens.AccentDestructive,
                )
            } else if (heavyLoss) {
                Text(
                    text = "Heavy compression warning: quality & sharpness will drop noticeably.",
                    fontSize = 8.5.sp,
                    lineHeight = 11.sp,
                    color = EditorStudioTokens.AccentDestructive,
                )
            } else if (moderateLoss) {
                Text(
                    text = "Moderate compression: balanced for fast sharing.",
                    fontSize = 8.5.sp,
                    lineHeight = 11.sp,
                    color = EditorStudioTokens.SelectionGold,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(EditorStudioTokens.AccentExport)
                    .clickable(enabled = !loaded.isBusy, role = Role.Button) {
                        onStartExport(plannedQuality, plannedFps, videoMbps, audioKbps)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = String.format(Locale.US, "Export ~%.1f MB", targetMb),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
    }
}

private data class QuadSmartSize(
    val quality: ExportQuality,
    val resLabel: String,
    val fps: ExportFrameRate,
    val fpsLabel: String,
)
