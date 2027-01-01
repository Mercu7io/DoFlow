package com.redpandaium.doflow.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.redpandaium.doflow.util.DeviceDiagnostics
import com.redpandaium.doflow.util.FeedbackFormUrlBuilder
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

actual class SoundEffects {
    private val queued = AtomicBoolean(false)
    private val lastPlayedMs = AtomicLong(0L)

    actual fun playCompletionChime() {
        if (!queued.compareAndSet(false, true)) return
        executor.execute {
            try {
                val now = System.currentTimeMillis()
                val prev = lastPlayedMs.get()
                if (now - prev < MIN_COOLDOWN_MS) return@execute
                lastPlayedMs.set(now)
                runCatching {
                    val format = AudioFormat(SAMPLE_RATE, 16, 1, true, false)
                    val line = AudioSystem.getSourceDataLine(format)
                    try {
                        line.open(format)
                        line.start()
                        line.write(chimePcm, 0, chimePcm.size)
                        line.drain()
                    } finally {
                        runCatching { line.close() }
                    }
                }
            } finally {
                queued.set(false)
            }
        }
    }

    private companion object {
        const val SAMPLE_RATE = 22050f
        const val DURATION_MS = 240
        const val MIN_COOLDOWN_MS = 120L

        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "DoFlow-SoundEffects").apply { isDaemon = true }
        }

        val chimePcm: ByteArray by lazy {
            val count = (SAMPLE_RATE * DURATION_MS / 1000).toInt()
            ByteArray(count * 2).also { pcm ->
                for (i in 0 until count) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val env = exp(-t * 14.0)
                    val tone = 0.6 * sin(2.0 * PI * 880.0 * t) + 0.4 * sin(2.0 * PI * 1318.5 * t)
                    val s = (tone * env * Short.MAX_VALUE * 0.35).toInt().toShort()
                    pcm[i * 2] = (s.toInt() and 0xFF).toByte()
                    pcm[i * 2 + 1] = ((s.toInt() ushr 8) and 0xFF).toByte()
                }
            }
        }
    }
}

actual class ExternalBrowserLauncher {
    actual fun openUrl(url: String): Boolean {
        return try {
            val uri = URI(url.trim())
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https" && scheme != "http") return false
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    actual fun openFeedbackForm(baseUrl: String): Boolean {
        val diagnostics = DeviceDiagnostics(
            appVersionName = System.getProperty("jpackage.app-version")?.takeIf { it.isNotBlank() } ?: "dev",
            appVersionCode = 0L,
            osSummary = "${System.getProperty("os.name").orEmpty()} ${System.getProperty("os.version").orEmpty()}".trim(),
            deviceModel = System.getProperty("os.arch").orEmpty().ifBlank { "x64" },
            languageCode = Locale.getDefault().language.ifBlank { "en" }
        )
        val url = FeedbackFormUrlBuilder.buildPrefilledFormUrl(baseUrl, diagnostics) { raw ->
            URLEncoder.encode(raw, StandardCharsets.UTF_8.name()).replace("+", "%20")
        }
        return openUrl(url)
    }
}

@Composable
actual fun rememberCopyToClipboard(): (text: String) -> Unit {
    return remember {
        { text: String ->
            runCatching {
                val selection = StringSelection(text)
                Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
            }
        }
    }
}
