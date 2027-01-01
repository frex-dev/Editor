
package com.projectmediapro.app.editor

import com.projectmediapro.app.data.media.ProjectMediaHealthChecker
import com.projectmediapro.app.data.media.ProjectMediaStorage
import com.projectmediapro.app.data.project.ProjectRepository
import com.projectmediapro.core.model.Project
import com.projectmediapro.core.model.audioClips
import com.projectmediapro.core.model.overlayClips
import com.projectmediapro.core.model.videoClips
import com.projectmediapro.feature.captions.CaptionDocument
import com.projectmediapro.feature.captions.CaptionRepository

internal fun repositoryPersistence(repository: ProjectRepository): EditorProjectPersistence =
    object : EditorProjectPersistence {
        override suspend fun load(projectId: String): Project? =
            repository.getProject(projectId)

        override suspend fun save(project: Project) =
            repository.saveProject(project)
    }

/**
 * Produces playback references. Legacy media resolves to an app-owned file path;
 * content:// references remain unchanged for Media3 and ContentResolver.
 */
internal fun storageMediaIndex(storage: ProjectMediaStorage): EditorMediaIndexPort =
    object : EditorMediaIndexPort {
        override fun index(project: Project): EditorMediaIndex {
            val overlayPaths = buildMap {
                for (clip in project.overlayClips()) {
                    if (clip.isMorphShape || clip.isBrushStroke || clip.isFxLayer) continue

                    val mediaReference = if (storage.isContentUri(clip.mediaUri)) {
                        clip.mediaUri
                    } else {
                        val file = if (clip.isVideo) {
                            storage.resolvePreviewFile(clip.mediaUri)
                        } else {
                            storage.resolve(clip.mediaUri)
                        }
                        file?.takeIf { ProjectMediaHealthChecker.isHealthyMediaFile(it) }
                            ?.absolutePath
                    }

                    if (mediaReference != null) put(clip.id, mediaReference)
                }
            }

            val clipPaths = buildMap {
                for (clip in project.videoClips()) {
                    val mediaReference = if (storage.isContentUri(clip.mediaUri)) {
                        clip.mediaUri
                    } else {
                        storage.resolvePreviewFile(clip.mediaUri)
                            ?.takeIf { ProjectMediaHealthChecker.isHealthyMediaFile(it) }
                            ?.absolutePath
                    }
                    if (mediaReference != null) put(clip.id, mediaReference)
                }

                for (clip in project.audioClips()) {
                    val mediaReference = if (storage.isContentUri(clip.mediaUri)) {
                        clip.mediaUri
                    } else {
                        storage.resolve(clip.mediaUri)
                            ?.takeIf { ProjectMediaHealthChecker.isHealthyMediaFile(it) }
                            ?.absolutePath
                    }
                    if (mediaReference != null) put(clip.id, mediaReference)
                }
            }

            val missing = ProjectMediaHealthChecker
                .findMissingMedia(project, storage)
                .map { it.clipId }

            return EditorMediaIndex(
                overlayFilePaths = overlayPaths,
                clipFilePaths = clipPaths,
                missingClipIds = missing,
            )
        }
    }

internal fun captionStoreAdapter(repository: CaptionRepository?): EditorCaptionStore =
    object : EditorCaptionStore {
        override suspend fun load(projectId: String): CaptionDocument? =
            repository?.loadCaptions(projectId)

        override suspend fun save(document: CaptionDocument) {
            repository?.saveCaptions(document)
        }

        override suspend fun delete(projectId: String) {
            repository?.deleteCaptions(projectId)
        }
    }
