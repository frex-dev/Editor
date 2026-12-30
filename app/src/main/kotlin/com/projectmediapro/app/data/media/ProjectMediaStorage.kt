
package com.projectmediapro.app.data.media

import android.net.Uri
import com.projectmediapro.app.data.export.requireEnoughSpace
import com.projectmediapro.app.data.export.usableBytesNear
import java.io.File
import java.io.IOException

class ProjectMediaStorage(
    private val rootDirectory: File,
) {
    private val cachedCanonicalRoot: File by lazy { rootDirectory.canonicalFile }
    private val cachedRootPrefix: String by lazy {
        val rootPath = cachedCanonicalRoot.path
        if (rootPath.endsWith(File.separator)) rootPath else "$rootPath${File.separator}"
    }

    fun rootDirectory(): File = cachedCanonicalRoot

    /** True when the media reference points to an Android-owned content provider URI. */
    fun isContentUri(mediaUri: String): Boolean =
        runCatching { Uri.parse(mediaUri).scheme.equals("content", ignoreCase = true) }
            .getOrDefault(false)

    /** Returns an Android Uri for either content:// media or a legacy project-relative file. */
    fun playbackUri(mediaUri: String): Uri? {
        if (mediaUri.isBlank()) return null
        if (isContentUri(mediaUri)) {
            return runCatching { Uri.parse(mediaUri) }.getOrNull()
        }
        val file = resolve(mediaUri) ?: return null
        return Uri.fromFile(file)
    }

    fun clipRelativePath(projectId: String, clipId: String, extension: String): String {
        require(ID_REGEX.matches(projectId)) { "Invalid projectId: $projectId" }
        require(ID_REGEX.matches(clipId)) { "Invalid clipId: $clipId" }
        val resolvedExtension =
            if (EXT_REGEX.matches(extension.lowercase())) extension.lowercase() else DEFAULT_EXTENSION
        return "$projectId/$clipId.$resolvedExtension"
    }

    fun resolve(relativePath: String): File? {
        if (relativePath.isEmpty() ||
            relativePath.startsWith("/") ||
            relativePath.contains('\\') ||
            relativePath.contains("..") ||
            isContentUri(relativePath)
        ) return null
        if (File(relativePath).isAbsolute) return null
        val segments = relativePath.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
        return try {
            val canonicalTarget = File(cachedCanonicalRoot, relativePath).canonicalFile
            if (canonicalTarget.path.startsWith(cachedRootPrefix)) canonicalTarget else null
        } catch (ignored: IOException) {
            null
        } catch (ignored: SecurityException) {
            null
        }
    }

    fun proxyFileFor(relativePath: String): File? {
        if (isContentUri(relativePath)) return null
        val original = resolve(relativePath) ?: return null
        val parent = original.parentFile ?: return null
        val stem = original.nameWithoutExtension
        if (stem.isEmpty()) return null
        val proxyDir = File(parent, PROXIES_SUBDIR)
        val candidate = try {
            File(proxyDir, "${stem}_proxy.mp4").canonicalFile
        } catch (ignored: IOException) {
            return null
        } catch (ignored: SecurityException) {
            return null
        }
        return if (candidate.path.startsWith(cachedRootPrefix)) candidate else null
    }

    fun resolvePreviewFile(relativePath: String): File? {
        if (isContentUri(relativePath)) return null
        val master = resolve(relativePath) ?: return null
        if (!ProjectMediaHealthChecker.isHealthyMediaFile(master)) return null
        val proxy = proxyFileFor(relativePath)
        if (proxy != null && ProjectMediaHealthChecker.isHealthyMediaFile(proxy)) {
            return proxy
        }
        return master
    }

    /**
     * External content URIs are references, not owned files. Never delete the original source.
     */
    fun deleteClipFile(relativePath: String): Boolean {
        if (isContentUri(relativePath)) return true
        val file = resolve(relativePath) ?: return false
        val masterDeleted = try {
            !file.exists() || file.delete()
        } catch (ignored: SecurityException) {
            false
        }
        val proxy = proxyFileFor(relativePath)
        try {
            if (proxy != null && proxy.isFile) proxy.delete()
        } catch (ignored: SecurityException) {
            // Best-effort proxy cache cleanup.
        }
        return masterDeleted
    }

    fun listMediaFiles(projectId: String): List<File> {
        if (!ID_REGEX.matches(projectId)) return emptyList()
        val dir = resolve(projectId) ?: return emptyList()
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }.orEmpty()
    }

    fun mediaBytesUsed(projectId: String): Long =
        listMediaFiles(projectId).sumOf { it.length() }

    fun copyProjectMedia(sourceProjectId: String, targetProjectId: String) {
        require(ID_REGEX.matches(sourceProjectId)) { "Invalid sourceProjectId: $sourceProjectId" }
        require(ID_REGEX.matches(targetProjectId)) { "Invalid targetProjectId: $targetProjectId" }
        if (sourceProjectId == targetProjectId) return
        val sourceDir = resolve(sourceProjectId) ?: return
        if (!sourceDir.isDirectory) return
        val targetDir = resolve(targetProjectId)
            ?: throw IOException("Could not resolve target media directory for $targetProjectId")
        try {
            if (!targetDir.exists() && !targetDir.mkdirs() && !targetDir.isDirectory) {
                throw IOException("Could not create target media directory: ${targetDir.name}")
            }
            val children = sourceDir.listFiles()
                ?: throw IOException("Could not list source media directory for $sourceProjectId")
            val filesToCopy = children.filter { it.isFile }
            val totalBytes = filesToCopy.fold(0L) { acc, file ->
                val len = file.length().coerceAtLeast(0L)
                if (acc > Long.MAX_VALUE - len) Long.MAX_VALUE else acc + len
            }
            requireEnoughSpace(
                directory = targetDir,
                estimatedWriteBytes = totalBytes,
                operationName = "project duplication",
            )
            for (child in filesToCopy) {
                child.copyTo(File(targetDir, child.name), overwrite = true)
            }
        } catch (io: IOException) {
            deleteProjectMedia(targetProjectId)
            throw io
        } catch (denied: SecurityException) {
            deleteProjectMedia(targetProjectId)
            throw IOException("Media copy was denied", denied)
        }
    }

    fun deleteProjectMedia(projectId: String): Boolean {
        if (!ID_REGEX.matches(projectId)) return false
        val dir = resolve(projectId) ?: return false
        return try {
            if (!dir.exists()) true else dir.deleteRecursively() && !dir.exists()
        } catch (ignored: SecurityException) {
            false
        }
    }

    fun deleteProjectMediaOrThrow(projectId: String) {
        if (!ID_REGEX.matches(projectId)) {
            throw IOException("Invalid project media id: $projectId")
        }
        val dir = resolve(projectId)
            ?: throw IOException("Could not resolve project media directory for $projectId")
        if (!dir.exists()) return
        val deleted = try {
            dir.deleteRecursively() && !dir.exists()
        } catch (denied: SecurityException) {
            throw IOException("Permission denied while deleting media for $projectId", denied)
        }
        if (!deleted) {
            throw IOException("Could not completely delete project media directory for $projectId")
        }
    }

    fun orphanedProjectIds(knownProjectIds: Set<String>): List<String> {
        if (!cachedCanonicalRoot.isDirectory) return emptyList()
        return cachedCanonicalRoot.listFiles()
            ?.filter { it.isDirectory && ID_REGEX.matches(it.name) && it.name !in knownProjectIds }
            ?.map { it.name }
            .orEmpty()
    }

    fun availableBytes(): Long = usableBytesNear(rootDirectory)

    companion object {
        const val DEFAULT_EXTENSION = "mp4"
        private const val PROXIES_SUBDIR = "proxies"
        private val ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
        private val EXT_REGEX = Regex("^[a-z0-9]{1,5}$")
    }
}
