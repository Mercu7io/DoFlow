package com.redpandaium.doflow.platform

import java.awt.Desktop
import java.net.URI
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

actual class SoundEffects {
    actual fun playCompletionChime() {
        thread(isDaemon = true) {
            runCatching {
                val sampleRate = 22050f
                val durationMs = 240
                val count = (sampleRate * durationMs / 1000).toInt()
                val pcm = ByteArray(count * 2)
                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate
                    val env = exp(-t * 14.0)
                    val tone = 0.6 * sin(2.0 * PI * 880.0 * t) + 0.4 * sin(2.0 * PI * 1318.5 * t)
                    val s = (tone * env * Short.MAX_VALUE * 0.35).toInt().toShort()
                    pcm[i * 2] = (s.toInt() and 0xFF).toByte()
                    pcm[i * 2 + 1] = ((s.toInt() ushr 8) and 0xFF).toByte()
                }
                val format = AudioFormat(sampleRate, 16, 1, true, false)
                val line = AudioSystem.getSourceDataLine(format)
                try {
                    line.open(format)
                    line.start()
                    line.write(pcm, 0, pcm.size)
                    line.drain()
                } finally {
                    runCatching { line.close() }
                }
            }
        }
    }
}

actual class ExternalBrowserLauncher {
    actual fun openUrl(url: String) {
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url))
            }
        }
    }
}
