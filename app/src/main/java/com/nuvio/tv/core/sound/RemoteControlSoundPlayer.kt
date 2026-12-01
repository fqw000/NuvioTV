package com.nuvio.tv.core.sound

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 遥控器按键音效。用系统 [ToneGenerator] 生成，无需任何音频资源，
 * 在 API 23（MiTV4A）上可直接使用。音效走 STREAM_SYSTEM，与媒体播放互不干扰。
 *
 * 所有 [play*] 方法均从按键派发（主线程）调用；[setEnabled] 可从任意线程调用。
 */
@Singleton
class RemoteControlSoundPlayer @Inject constructor() {

    @Volatile
    private var enabled = true

    private var toneGenerator: ToneGenerator? = null
    private var lastNavigateAtMs = 0L

    fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }

    /** 方向键移动：短促的"滴"声。 */
    fun playNavigate() {
        if (!enabled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastNavigateAtMs < NAVIGATE_DEBOUNCE_MS) return
        lastNavigateAtMs = now
        play(ToneGenerator.TONE_PROP_BEEP, NAVIGATE_DURATION_MS)
    }

    /** OK/确认键：稍长的确认音。 */
    fun playConfirm() {
        if (!enabled) return
        play(ToneGenerator.TONE_PROP_ACK, CONFIRM_DURATION_MS)
    }

    /** 返回键：与方向键一致的短促"滴"声。 */
    fun playBack() {
        if (!enabled) return
        play(ToneGenerator.TONE_PROP_BEEP, BACK_DURATION_MS)
    }

    private fun play(tone: Int, durationMs: Int) {
        val generator = toneGenerator ?: run {
            runCatching { ToneGenerator(AudioManager.STREAM_SYSTEM, VOLUME) }
                .getOrNull()
                ?.also { toneGenerator = it }
                ?: return
        }
        runCatching { generator.startTone(tone, durationMs) }
    }

    private companion object {
        const val VOLUME = 60
        const val NAVIGATE_DURATION_MS = 30
        const val CONFIRM_DURATION_MS = 80
        const val BACK_DURATION_MS = 30
        const val NAVIGATE_DEBOUNCE_MS = 60L
    }
}
