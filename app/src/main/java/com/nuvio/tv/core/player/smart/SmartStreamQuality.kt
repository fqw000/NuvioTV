package com.nuvio.tv.core.player.smart

import com.nuvio.tv.core.streams.StreamRankingFacts
import com.nuvio.tv.core.streams.StreamReleaseQuality
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamDebridCacheState

/**
 * Turns a Stremio-style [Stream] into the small fact set used by smart auto-play.
 * Parsing reuses the app's existing release-title parser, so TV and Usenet ranking
 * agree on what "2160p / HEVC / Remux / multi" means.
 */
internal object SmartStreamQuality {
    /**
     * Chinese addon labels are normalised to ASCII tokens before the shared release
     * parser runs, so "蓝光原盘" is understood as BLURAY REMUX rather than unknown.
     * Order matters: longer phrases must be replaced before their substrings.
     */
    private val LABEL_REPLACEMENTS = listOf(
        "蓝光原盘" to "BLURAY REMUX",
        "杜比视界" to "DV",
        "主线路" to "PRIMARYLINE",
        "原盘" to "REMUX",
        "蓝光" to "BLURAY",
        "高清" to "HD",
        "超清" to "1080P",
        "官方" to "OFFICIAL",
        "主线" to "PRIMARYLINE",
    )

    private fun tokenPattern(value: String) =
        Regex("(?:^|[^a-z0-9])(?:$value)(?:\\z|[^a-z0-9])", RegexOption.IGNORE_CASE)
    private val primaryLinePattern = tokenPattern("PRIMARYLINE|PRIMARY|MAINLINE|MAIN[ ._-]?LINE")
    private val officialPattern = tokenPattern("OFFICIAL")
    private val hdPattern = tokenPattern("HD")

    private fun normalise(raw: String): String {
        var text = raw
        LABEL_REPLACEMENTS.forEach { (from, to) ->
            text = text.replace(from, to, ignoreCase = false)
        }
        return text
    }

    fun read(stream: Stream): SmartStreamInfo {
        val raw = buildString {
            // Addon name is a label source too (e.g. "官方源"), and is what REGEX_MATCH
            // already searches; keep the two modes seeing the same label vocabulary.
            append(stream.addonName).append(' ')
            append(stream.name.orEmpty()).append(' ')
            append(stream.title.orEmpty()).append(' ')
            append(stream.description.orEmpty()).append(' ')
            stream.badges.forEach { append(it.name).append(' ') }
        }.take(2048)
        val text = normalise(raw)
        val facts = StreamRankingFacts.parse(text)

        val resolution = when {
            facts.resolution >= 2160 -> 2160
            facts.resolution >= 1080 -> 1080
            facts.resolution >= 720 -> 720
            facts.resolution > 0 -> 480
            else -> null
        }
        val hdr = when {
            "HDR_DV" in facts.visual || "DV" in facts.visual -> SmartHdr.DOLBY_VISION
            "HDR10_PLUS" in facts.visual -> SmartHdr.HDR10_PLUS
            "HDR" in facts.visual -> SmartHdr.HDR10
            else -> null
        }
        val source = when (facts.quality) {
            StreamReleaseQuality.REMUX -> SmartSource.REMUX
            StreamReleaseQuality.BLURAY -> SmartSource.BLURAY
            StreamReleaseQuality.WEB_DL -> SmartSource.WEBDL
            StreamReleaseQuality.WEBRIP -> SmartSource.WEBRIP
            StreamReleaseQuality.HDTV -> SmartSource.HDTV
            else -> null
        }
        val instant = readInstant(stream)
        val size = stream.behaviorHints?.videoSize?.takeIf { it > 0 }
        return SmartStreamInfo(
            resolutionLines = resolution,
            hdr = hdr,
            codec = when (facts.codec) {
                "HEVC" -> SmartCodec.HEVC
                "AV1" -> SmartCodec.AV1
                "AVC" -> SmartCodec.H264
                else -> if (facts.codec == "UNKNOWN") null else SmartCodec.OTHER
            },
            source = source,
            sizeBytes = size,
            instant = instant,
            isLowQuality = facts.quality == StreamReleaseQuality.CAM,
            languages = facts.languages,
            audio = facts.audio,
            isPrimaryLine = primaryLinePattern.containsMatchIn(text),
            isOfficial = officialPattern.containsMatchIn(text),
            isHdLabel = hdPattern.containsMatchIn(text) && resolution == null,
        )
    }

    private fun readInstant(stream: Stream): SmartInstant {
        // A direct URL is playable now even when a debrid cache probe says otherwise.
        if (!stream.isExternal() && !stream.isTorrent() && stream.getStreamUrl() != null) {
            return SmartInstant.YES
        }
        when (stream.debridCacheStatus?.state) {
            StreamDebridCacheState.CACHED -> return SmartInstant.YES
            StreamDebridCacheState.NOT_CACHED -> return SmartInstant.NO
            else -> Unit
        }
        if (stream.needsLocalDebridResolve()) return SmartInstant.NO
        return SmartInstant.UNKNOWN
    }
}
