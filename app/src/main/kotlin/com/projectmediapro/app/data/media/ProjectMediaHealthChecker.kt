
package com.projectmediapro.app.data.media

import com.projectmediapro.core.model.Project
import com.projectmediapro.core.model.TimelineSanitizer
import com.projectmediapro.core.model.TrackType
import com.projectmediapro.core.model.timelineDurationMs
import java.io.File

data class MissingMediaIssue(
    val clipId: String,
    val trackType: TrackType,
    val relativePath: String,
)

object ProjectMediaHealthChecker {

    fun isHealthyMediaFile(file: File?): Boolean =
        file != null && file.isFile && file.length() > 0L

    fun findMissingMedia(
        project: Project,
        mediaStorage: ProjectMediaStorage,
    ): List<MissingMediaIssue> {
        val issues = mutableListOf<MissingMediaIssue>()

        for (track in project.tracks) {
            if (track.type == TrackType.TEXT) continue

            for (clip in track.clips) {
                // Virtual procedural layers (FX effects, morph shapes, brush drawings) have no external file.
                if (clip.isFxLayer || clip.isMorphShape || clip.isBrushStroke) continue
                val mediaUri = clip.mediaUri
                if (mediaUri.isBlank()) continue

                // External content URIs are not stored inside project media storage.
                // Keep them as references instead of incorrectly marking them missing.
                if (mediaStorage.isContentUri(mediaUri)) continue

                if (!isHealthyMediaFile(mediaStorage.resolve(mediaUri))) {
                    issues.add(
                        MissingMediaIssue(
                            clipId = clip.id,
                            trackType = track.type,
                            relativePath = mediaUri,
                        ),
                    )
                }
            }
        }

        return issues
    }

    fun hasIssues(
        project: Project,
        mediaStorage: ProjectMediaStorage,
    ): Boolean =
        findMissingMedia(project, mediaStorage).isNotEmpty()

    fun removeMissingClips(
        project: Project,
        missingClipIds: Set<String>,
    ): Project {
        if (missingClipIds.isEmpty()) return project

        val cleanedTracks = project.tracks.map { track ->
            val remaining = track.clips.filterNot { it.id in missingClipIds }

            when (track.type) {
                TrackType.VIDEO ->
                    track.copy(clips = TimelineSanitizer.repositionSequential(remaining))

                TrackType.AUDIO, TrackType.OVERLAY, TrackType.TEXT ->
                    track.copy(clips = remaining.sortedBy { it.startTimeMs })
            }
        }

        val cleaned = project.copy(tracks = cleanedTracks)
        return cleaned.copy(durationMs = cleaned.timelineDurationMs())
    }
}
