package com.nuvio.tv.core.player.smart

import com.nuvio.tv.core.player.StreamAutoPlayPolicy
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamBehaviorHints
import com.nuvio.tv.domain.model.StreamDebridCacheState
import com.nuvio.tv.domain.model.StreamDebridCacheStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartAutoPlaySelectorTest {
    private fun stream(
        name: String,
        url: String? = "https://example.com/video.mkv",
        infoHash: String? = null,
        sizeBytes: Long? = null,
        bingeGroup: String? = null,
        externalUrl: String? = null,
        cacheState: StreamDebridCacheState? = null,
    ) = Stream(
        name = name,
        title = null,
        description = null,
        url = url,
        ytId = null,
        infoHash = infoHash,
        fileIdx = null,
        externalUrl = externalUrl,
        behaviorHints = StreamBehaviorHints(
            notWebReady = null,
            bingeGroup = bingeGroup,
            countryWhitelist = null,
            proxyHeaders = null,
            videoSize = sizeBytes,
        ),
        addonName = "addon",
        addonLogo = null,
        debridCacheStatus = cacheState?.let {
            StreamDebridCacheStatus("rd", "Real-Debrid", it)
        },
    )

    private val device = SmartDeviceProfile(
        hevcHardware = true,
        av1Hardware = false,
        decodes4k = true,
        videoLines = 1080,
        memoryMb = 6000,
        onMeteredNetwork = false,
    )

    @Test
    fun prefersInstantCachedStream() {
        val cached = stream(
            name = "Movie.2024.1080p.WEB-DL.x264",
            cacheState = StreamDebridCacheState.CACHED,
        )
        val notCached = stream(
            name = "Movie.2024.1080p.WEB-DL.x264",
            url = null,
            infoHash = "a".repeat(40),
            cacheState = StreamDebridCacheState.NOT_CACHED,
        )
        assertEquals(
            cached.name,
            SmartAutoPlaySelector.selectBest(
                streams = listOf(notCached, cached),
                device = device,
                isEpisode = false,
                preferredLanguages = emptyList(),
            )?.name,
        )
    }

    @Test
    fun penalizes4kWhenDeviceCannotComfortablyDecodeIt() {
        val limitedDevice = device.copy(decodes4k = false, memoryMb = 2000)
        val heavy4k = stream(
            name = "Movie.2024.2160p.Remux.HEVC.DV",
            sizeBytes = 40L * 1024 * 1024 * 1024,
        )
        val safe1080 = stream(name = "Movie.2024.1080p.WEB-DL.x264")
        assertEquals(
            safe1080.name,
            SmartAutoPlaySelector.selectBest(
                streams = listOf(heavy4k, safe1080),
                device = limitedDevice,
                isEpisode = false,
                preferredLanguages = emptyList(),
            )?.name,
        )
    }

    @Test
    fun prefersPreferredAudioLanguage() {
        val english = stream(name = "Movie.2024.1080p.WEB-DL.English")
        val chinese = stream(name = "Movie.2024.1080p.WEB-DL.Chinese")
        assertEquals(
            english.name,
            SmartAutoPlaySelector.selectBest(
                streams = listOf(chinese, english),
                device = device,
                isEpisode = false,
                preferredLanguages = listOf("en"),
            )?.name,
        )
    }

    @Test
    fun bingeGroupBonusWinsBetweenSimilarStreams() {
        val plain = stream(name = "Show.S02E03.1080p.WEB-DL.x264")
        val sameGroup = stream(
            name = "Show.S02E03.1080p.WEB-DL.x264",
            bingeGroup = "release-group",
        )
        assertEquals(
            sameGroup.name,
            SmartAutoPlaySelector.selectBest(
                streams = listOf(plain, sameGroup),
                device = device,
                isEpisode = true,
                preferredLanguages = emptyList(),
                preferredBingeGroup = "release-group",
            )?.name,
        )
    }

    @Test
    fun ignoresExternalLinkStreams() {
        val external = stream(
            name = "Movie.2024.1080p.WEB-DL.x264",
            url = null,
            externalUrl = "https://example.com/page",
        )
        val playable = stream(name = "Movie.2024.1080p.WEB-DL.x264")
        assertEquals(
            playable.name,
            SmartAutoPlaySelector.selectBest(
                streams = listOf(external, playable),
                device = device,
                isEpisode = false,
                preferredLanguages = emptyList(),
            )?.name,
        )
    }

    @Test
    fun smartModeEnablesAutoPlayWithoutLegacySelector() {
        val settings = PlayerSettings(streamAutoPlayMode = StreamAutoPlayMode.SMART_MATCH)
        assertTrue(StreamAutoPlayPolicy.isEffectivelyEnabled(settings))

        val fallback = settings.copy(streamAutoPlayFallbackOnFailure = true)
        assertTrue(fallback.streamAutoPlayFallbackActive)
        assertFalse(
            fallback.copy(streamAutoPlayMode = StreamAutoPlayMode.MANUAL).streamAutoPlayFallbackActive
        )
    }
}
