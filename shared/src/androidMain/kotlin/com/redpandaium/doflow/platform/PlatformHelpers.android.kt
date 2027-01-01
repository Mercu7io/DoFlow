package com.redpandaium.doflow.platform

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.pm.PackageInfoCompat
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import com.redpandaium.doflow.util.DeviceDiagnostics
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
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
                playSamples(chimeSamples)
            } finally {
                queued.set(false)
            }
        }
    }

    private fun playSamples(samples: ShortArray) {
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
            try {
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(DURATION_MS.toLong() + 40L)
            } finally {
                runCatching { track.release() }
            }
        }
    }

    private companion object {
        const val SAMPLE_RATE = 22050
        const val DURATION_MS = 240
        const val MIN_COOLDOWN_MS = 120L

        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "DoFlow-SoundEffects").apply { isDaemon = true }
        }

        val chimeSamples: ShortArray by lazy {
            val count = SAMPLE_RATE * DURATION_MS / 1000
            ShortArray(count) { i ->
                val t = i.toDouble() / SAMPLE_RATE
                val env = exp(-t * 14.0)
                val tone = 0.6 * sin(2.0 * PI * 880.0 * t) + 0.4 * sin(2.0 * PI * 1318.5 * t)
                (tone * env * Short.MAX_VALUE * 0.35).toInt().toShort()
            }
        }
    }
}

actual class ExternalBrowserLauncher(private val context: Context) {
    actual fun openUrl(url: String): Boolean {
        return try {
            val uri = Uri.parse(url.trim())
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https" && scheme != "http") return false
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    actual fun openFeedbackForm(baseUrl: String): Boolean {
        return try {
            val parsed = Uri.parse(baseUrl.trim())
            val scheme = parsed.scheme?.lowercase()
            if (scheme != "https" && scheme != "http") return false
            val diagnostics = readDeviceDiagnostics()
            val encodedPrefill = Uri.encode(diagnostics.toPrefillValue())
            val queryNames = parsed.queryParameterNames
            val encodedQuery = buildList {
                for (name in queryNames) {
                    if (name.startsWith("entry.")) {
                        add("${Uri.encode(name)}=$encodedPrefill")
                    } else {
                        for (value in parsed.getQueryParameters(name)) {
                            add("${Uri.encode(name)}=${Uri.encode(value)}")
                        }
                    }
                }
            }.joinToString("&")
            val finalUri = parsed.buildUpon()
                .encodedQuery(encodedQuery.ifEmpty { null })
                .build()
            val intent = Intent(Intent.ACTION_VIEW, finalUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun readDeviceDiagnostics(): DeviceDiagnostics {
        val pkgInfo = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val versionName = pkgInfo?.versionName?.takeIf { it.isNotBlank() } ?: "unknown"
        val versionCode = pkgInfo?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0L
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val deviceModel = listOf(manufacturer, model)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .ifEmpty { "Android" }
        return DeviceDiagnostics(
            appVersionName = versionName,
            appVersionCode = versionCode,
            osSummary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            deviceModel = deviceModel,
            languageCode = Locale.getDefault().language.ifBlank { "en" }
        )
    }
}

@Composable
actual fun rememberCopyToClipboard(): (text: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { text: String ->
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("DoFlow", text))
            }
        }
    }
}
