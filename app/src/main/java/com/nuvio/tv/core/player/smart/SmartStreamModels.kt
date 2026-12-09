package com.nuvio.tv.core.player.smart

/** Pure data describing a stream, independent of Android APIs. */
internal enum class SmartInstant { YES, NO, UNKNOWN }

internal enum class SmartCodec { HEVC, H264, AV1, OTHER }

internal enum class SmartHdr(val rank: Int) {
    HDR10(1),
    HDR10_PLUS(2),
    DOLBY_VISION(3),
}

internal enum class SmartSource(val rank: Int) {
    HDTV(1),
    WEBRIP(2),
    WEBDL(3),
    BLURAY(4),
    REMUX(5),
}

internal enum class SmartMemoryTier { LOW, LIMITED, AMPLE }

internal data class SmartStreamInfo(
    val resolutionLines: Int?,
    val hdr: SmartHdr?,
    val codec: SmartCodec?,
    val source: SmartSource?,
    val sizeBytes: Long?,
    val instant: SmartInstant,
    val isLowQuality: Boolean,
    val languages: Set<String>,
    val audio: Set<String>,
    /** Chinese addon labels: 主线路/官方/HD, normalised to ASCII before parsing. */
    val isPrimaryLine: Boolean = false,
    val isOfficial: Boolean = false,
    val isHdLabel: Boolean = false,
)

/**
 * Device snapshot used for ranking. Every field has a safe fallback so a missing
 * Android capability degrades to conservative scoring instead of crashing.
 */
internal data class SmartDeviceProfile(
    val hevcHardware: Boolean = true,
    val av1Hardware: Boolean = false,
    val decodes4k: Boolean = false,
    val hdrFormats: Set<SmartHdr> = emptySet(),
    val videoLines: Int = 1080,
    val memoryMb: Int = 4096,
    val onMeteredNetwork: Boolean = false,
) {
    val memoryTier: SmartMemoryTier
        get() = when {
            memoryMb < LOW_MEMORY_MB -> SmartMemoryTier.LOW
            memoryMb < AMPLE_MEMORY_MB -> SmartMemoryTier.LIMITED
            else -> SmartMemoryTier.AMPLE
        }

    val maxComfortableLines: Int
        get() = if (!decodes4k || memoryTier == SmartMemoryTier.LOW) 1080 else 2160

    companion object {
        const val LOW_MEMORY_MB = 3000
        const val AMPLE_MEMORY_MB = 5500
    }
}
