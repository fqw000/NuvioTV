package com.nuvio.tv.core.player.smart

import com.nuvio.tv.domain.model.Stream

/**
 * Hard codec gate shared by smart and non-smart selection.
 *
 * The smart selector already applies a soft score penalty for codecs without a matching hardware
 * decoder; this drops such streams outright so FIRST_STREAM / REGEX_MATCH and source fallback never
 * pick a stream the device will predictably fail to decode. Kept intentionally narrow: only 4K AV1
 * on a device without a hardware AV1 decoder, where software (libgav1) decode is not viable.
 */
internal fun filterDeviceDecodableStreams(
    streams: List<Stream>,
    device: SmartDeviceProfile?,
): List<Stream> {
    if (device == null) return streams
    return streams.filter { SmartStreamQuality.read(it).isDeviceDecodable(device) }
}

/** True when [device] can realistically decode this stream's video codec. */
internal fun SmartStreamInfo.isDeviceDecodable(device: SmartDeviceProfile): Boolean =
    !(codec == SmartCodec.AV1 && (resolutionLines ?: 0) >= 2160 && !device.av1Hardware)
