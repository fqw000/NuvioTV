package com.nuvio.tv.core.player.smart

import com.nuvio.tv.data.local.AudioLanguageOption
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.domain.model.Stream
import java.util.Locale
import kotlin.math.log2
import kotlin.math.min

/**
 * Device-aware stream selection used when "Smart auto-play" is enabled.
 * Pure Kotlin so the ranking can be unit tested without an Android device.
 */
internal object SmartAutoPlaySelector {
    private const val BINGE_GROUP_BONUS = 25.0
    private const val HEAVY_4K_MBPS = 40.0

    internal data class Target(
        val lines: Int,
        val sweetLowMbps: Double,
        val sweetHighMbps: Double,
        val saveData: Boolean,
    )

    internal data class RankedStream(
        val stream: Stream,
        val info: SmartStreamInfo,
        val score: Double,
    )

    /** The audio-language preference the user already set for playback. */
    fun preferredLanguages(settings: PlayerSettings): List<String> = when (settings.preferredAudioLanguage) {
        AudioLanguageOption.DEVICE -> listOf(Locale.getDefault().language.lowercase(Locale.ROOT))
        AudioLanguageOption.DEFAULT, AudioLanguageOption.ORIGINAL -> emptyList()
        else -> listOf(normalizeLanguage(settings.preferredAudioLanguage)).filter { it.isNotBlank() }
    }

    private val ISO3_TO_ISO2 = mapOf(
        "eng" to "en", "jpn" to "ja", "deu" to "de", "ger" to "de", "fra" to "fr", "fre" to "fr",
        "nld" to "nl", "dut" to "nl", "spa" to "es", "ita" to "it", "por" to "pt", "kor" to "ko",
        "zho" to "zh", "chi" to "zh", "hin" to "hi", "rus" to "ru", "ukr" to "uk", "ara" to "ar",
        "pol" to "pl", "tur" to "tr", "ind" to "id", "vie" to "vi", "tha" to "th", "mul" to "multi",
    )

    private fun normalizeLanguage(code: String): String {
        val value = code.trim().lowercase(Locale.ROOT)
        if (value.length == 2) return value
        return ISO3_TO_ISO2[value] ?: value.take(2)
    }

    internal fun target(device: SmartDeviceProfile): Target {
        val capable = if (device.memoryTier == SmartMemoryTier.AMPLE) device.maxComfortableLines else 1080
        val lines = min(device.videoLines, capable).coerceAtLeast(480)
        val saveData = device.onMeteredNetwork
        val low: Double
        val high: Double
        when {
            lines <= 800 -> { low = 1.5; high = 5.0 }
            lines <= 1300 -> { low = 4.0; high = 12.0 }
            lines <= 1700 -> { low = 6.0; high = 25.0 }
            else -> { low = 12.0; high = 40.0 }
        }
        return Target(
            lines = lines,
            sweetLowMbps = if (saveData) min(low, 2.5) else low,
            sweetHighMbps = if (saveData) min(high, 6.0) else high,
            saveData = saveData,
        )
    }

    internal fun score(
        info: SmartStreamInfo,
        device: SmartDeviceProfile,
        target: Target,
        runtimeSeconds: Int,
        preferred: List<String> = emptyList(),
    ): Double {
        var score = when (info.instant) {
            SmartInstant.YES -> 40.0
            SmartInstant.UNKNOWN -> 15.0
            SmartInstant.NO -> 0.0
        }

        val lines = info.resolutionLines
        score += if (lines == null) 15.0 else 30.0 * min(lines, target.lines).toDouble() / target.lines
        if (lines != null && lines > device.maxComfortableLines) score -= 60.0

        val mbps = info.sizeBytes?.let { it * 8.0 / runtimeSeconds / 1_000_000.0 }
        score += when {
            mbps == null -> 4.0
            mbps < target.sweetLowMbps -> 10.0 * mbps / target.sweetLowMbps
            mbps <= target.sweetHighMbps -> 10.0
            else -> {
                val perDoubling = if (target.saveData) 20.0 else 10.0
                10.0 - min(40.0, perDoubling * log2(mbps / target.sweetHighMbps))
            }
        }

        score += when (info.codec) {
            SmartCodec.AV1 -> when {
                device.av1Hardware -> 6.0
                lines != null && lines >= 2160 -> -50.0
                else -> -30.0
            }
            SmartCodec.HEVC -> if (device.hevcHardware) 6.0 else -30.0
            SmartCodec.H264 -> 4.0
            SmartCodec.OTHER -> -5.0
            null -> 0.0
        }

        if (info.hdr != null && device.hdrFormats.isNotEmpty()) {
            if (info.hdr in device.hdrFormats) {
                val bonus = 10.0 + 4.0 * info.hdr.rank
                score += if (target.saveData) bonus / 2 else bonus
            } else if (info.hdr == SmartHdr.DOLBY_VISION) {
                score -= 10.0
            } else {
                score += 4.0
            }
        }

        if (device.memoryTier != SmartMemoryTier.AMPLE && lines != null && lines >= 2160) {
            val heavy = info.source == SmartSource.REMUX || (mbps != null && mbps > HEAVY_4K_MBPS)
            if (heavy) score -= 20.0
        }

        score += when (info.source) {
            SmartSource.REMUX, SmartSource.BLURAY, SmartSource.WEBDL -> 6.0
            SmartSource.WEBRIP -> 3.0
            SmartSource.HDTV -> 1.0
            null -> 2.0
        }
        score += when {
            "ATMOS" in info.audio || "DDP" in info.audio -> 3.0
            info.audio.isNotEmpty() -> 1.0
            else -> 0.0
        }

        score += languageScore(info.languages, preferred)
        if (info.isLowQuality) score -= 100.0
        return score
    }

    private fun languageScore(languages: Set<String>, preferred: List<String>): Double {
        val primary = preferred.firstOrNull() ?: return 0.0
        val secondary = preferred.drop(1).toSet()
        return when {
            primary in languages -> 30.0
            languages.any { it in secondary } -> 20.0
            languages.isNotEmpty() -> -25.0
            else -> 0.0
        }
    }

    internal fun ranked(
        streams: List<Stream>,
        device: SmartDeviceProfile,
        isEpisode: Boolean,
        preferredLanguages: List<String>,
        preferredBingeGroup: String? = null,
    ): List<RankedStream> {
        val runtimeSeconds = if (isEpisode) 45 * 60 else 120 * 60
        val target = target(device)
        val bingeGroup = preferredBingeGroup?.trim()?.takeIf { it.isNotEmpty() }
        val playable = streams.filter { stream ->
            !stream.isExternal() && (
                stream.getStreamUrl() != null ||
                    stream.serverTarget != null ||
                    stream.isTorrent() ||
                    stream.isDirectDebrid() ||
                    stream.isUsenet()
                )
        }
        val infos = playable.map { it to SmartStreamQuality.read(it) }
        val candidates = infos.filter { it.second.instant != SmartInstant.NO }.ifEmpty { infos }
        return candidates.map { (stream, info) ->
            val bingeBonus = if (bingeGroup != null &&
                stream.behaviorHints?.bingeGroup == bingeGroup
            ) BINGE_GROUP_BONUS else 0.0
            RankedStream(stream, info, score(info, device, target, runtimeSeconds, preferredLanguages) + bingeBonus)
        }.sortedByDescending { it.score }
    }

    fun selectBest(
        streams: List<Stream>,
        device: SmartDeviceProfile,
        isEpisode: Boolean,
        preferredLanguages: List<String>,
        preferredBingeGroup: String? = null,
    ): Stream? = ranked(
        streams = streams,
        device = device,
        isEpisode = isEpisode,
        preferredLanguages = preferredLanguages,
        preferredBingeGroup = preferredBingeGroup,
    ).firstOrNull()?.stream
}
