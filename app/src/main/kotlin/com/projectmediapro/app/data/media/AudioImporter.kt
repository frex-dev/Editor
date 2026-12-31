package com.projectmediapro.app.data.media

import java.util.Locale

data class ImportedAudio(
    val relativePath: String,
    val durationMs: Long,
    val sampleRateHz: Int = 44_100,
    val channelCount: Int = 2,
    val displayName: String = "",
)

interface AudioImporter {
    suspend fun importAudio(
        projectId: String,
        sourceUri: String,
    ): ImportedAudio

    suspend fun importAudio(
        projectId: String,
        sourceUri: String,
        onProgress: (percent: Int) -> Unit,
    ): ImportedAudio = importAudio(projectId, sourceUri)
}

fun audioExtensionFor(mimeType: String?): String {
    val normalized = mimeType
        ?.substringBefore(';')
        ?.trim()
        ?.lowercase(Locale.US)
        .orEmpty()
    return when (normalized) {
        "audio/mpeg", "audio/mp3", "audio/mpeg3", "audio/x-mpeg-3" -> "mp3"
        "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/mp4a-latm" -> "m4a"
        "audio/ogg", "audio/vorbis", "audio/opus", "application/ogg", "application/x-ogg" -> "ogg"
        "audio/wav", "audio/x-wav", "audio/wave", "audio/vnd.wave", "audio/l16", "audio/pcm", "application/wav", "application/x-wav" -> "wav"
        "audio/flac", "audio/x-flac", "application/flac" -> "flac"
        "audio/aac", "audio/aacp", "audio/x-aac", "audio/adts" -> "aac"
        "audio/amr", "audio/amr-wb", "audio/3gpp", "audio/3gpp2" -> "amr"
        "audio/x-ms-wma", "audio/wma" -> "wma"
        "audio/aiff", "audio/x-aiff" -> "aiff"
        "audio/webm", "audio/x-matroska" -> "mka"
        "audio/midi", "audio/x-midi", "audio/sp-midi" -> "mid"
        "audio/mp2" -> "mp2"
        "audio/wavpack" -> "wv"
        else -> "m4a"
    }
}

fun audioMimeFromExtension(extension: String?): String? {
    val ext = extension?.trim()?.lowercase(Locale.US).orEmpty()
    return when (ext) {
        "mp3" -> "audio/mpeg"
        "m4a", "mp4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "wav", "wave" -> "audio/wav"
        "flac" -> "audio/flac"
        "ogg", "oga" -> "audio/ogg"
        "opus" -> "audio/opus"
        "amr", "awb" -> "audio/amr"
        "wma" -> "audio/x-ms-wma"
        "aiff", "aif" -> "audio/aiff"
        "mka", "weba" -> "audio/webm"
        "mid", "midi" -> "audio/midi"
        "mp2" -> "audio/mp2"
        "3gp", "3ga" -> "audio/3gpp"
        "wv" -> "audio/wavpack"
        else -> null
    }
}
