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
    fun read(stream: Stream): SmartStreamInfo {
        val text = buildString {
            append(stream.name.orEmpty()).append(' ')
            append(stream.title.orEmpty()).append(' ')
            append(stream.description.orEmpty()).append(' ')
            stream.badges.forEach { append(it.name).append(' ') }
        }.take(2048)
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
