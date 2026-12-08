package com.nuvio.tv.core.player.smart

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.view.Display
import kotlin.math.min

/** Reads a conservative device snapshot; every probe is guarded for old ROMs. */
internal object SmartDeviceProfileReader {
    fun read(context: Context): SmartDeviceProfile {
        val app = context.applicationContext
        val display = runCatching {
            (app.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
                ?.getDisplay(Display.DEFAULT_DISPLAY)
        }.getOrNull()
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { display?.mode }.getOrNull()
        } else null
        val metrics = app.resources.displayMetrics
        val longSide = mode?.physicalWidth ?: metrics.widthPixels
        val shortSide = mode?.physicalHeight ?: metrics.heightPixels
        val videoLines = minOf(shortSide, longSide * 9 / 16).coerceAtLeast(480)

        val decoders = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter {
                !it.isEncoder && !isSoftwareDecoder(it)
            }
        }.getOrDefault(emptyList())
        val hevc = decoders.filter { it.supports("video/hevc") }
        val av1 = decoders.filter { it.supports("video/av01") }
        val decodes4k = hevc.any { it.decodes4k("video/hevc", CodecProfileLevel.HEVCProfileMain10) } ||
            av1.any { it.decodes4k("video/av01", CodecProfileLevel.AV1ProfileMain10) }
        val dvHardware = decoders.any { it.supports("video/dolby-vision") }

        val hdrFormats = mutableSetOf<SmartHdr>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                display?.hdrCapabilities?.supportedHdrTypes?.forEach { type ->
                    when (type) {
                        Display.HdrCapabilities.HDR_TYPE_HDR10 -> hdrFormats += SmartHdr.HDR10
                        Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> hdrFormats += SmartHdr.HDR10_PLUS
                        Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION ->
                            if (dvHardware) hdrFormats += SmartHdr.DOLBY_VISION
                    }
                }
            }
        }

        val memoryMb = runCatching {
            val manager = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val info = ActivityManager.MemoryInfo().also { manager?.getMemoryInfo(it) }
            (info.totalMem / (1024L * 1024L)).toInt()
        }.getOrDefault(4096)

        val onMeteredNetwork = runCatching {
            val manager = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = manager?.activeNetwork
            val capabilities = network?.let { manager.getNetworkCapabilities(it) }
            capabilities != null && !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }.getOrDefault(false)

        return SmartDeviceProfile(
            hevcHardware = hevc.isNotEmpty(),
            av1Hardware = av1.isNotEmpty(),
            decodes4k = decodes4k,
            hdrFormats = hdrFormats,
            videoLines = videoLines,
            memoryMb = memoryMb,
            onMeteredNetwork = onMeteredNetwork,
        )
    }

    private fun isSoftwareDecoder(info: MediaCodecInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info.isSoftwareOnly) return true
        val name = info.name.lowercase()
        return listOf("omx.google.", "c2.android.", "c2.google.", "omx.ffmpeg.").any(name::startsWith) ||
            name.contains(".sw.")
    }

    private fun MediaCodecInfo.supports(mime: String): Boolean =
        supportedTypes.any { it.equals(mime, ignoreCase = true) }

    private fun MediaCodecInfo.decodes4k(mime: String, main10Profile: Int): Boolean = runCatching {
        val type = supportedTypes.first { it.equals(mime, ignoreCase = true) }
        val capabilities = getCapabilitiesForType(type)
        val video = capabilities.videoCapabilities ?: return@runCatching false
        (video.isSizeSupported(3840, 2160) || video.isSizeSupported(3840, 1600)) &&
            capabilities.profileLevels.any { it.profile == main10Profile }
    }.getOrDefault(false)
}
