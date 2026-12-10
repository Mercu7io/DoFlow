package com.redpandaium.doflow.desktop

import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Ensures only one interactive DoFlow Desktop instance runs per user session on Windows.
 * If another instance is already active, signals it to bring its window forward and exits cleanly.
 */
class DesktopSingleInstance private constructor(
    private val lockChannel: FileChannel,
    private val lock: FileLock,
    private val serverSocket: ServerSocket,
    private val portFile: File
) {
    private val running = AtomicBoolean(true)
    @Volatile
    private var focusCallback: (() -> Unit)? = null

    init {
        thread(isDaemon = true, name = "DoFlow-SingleInstance-Listener") {
            while (running.get() && !serverSocket.isClosed) {
                try {
                    val client = serverSocket.accept()
                    client.use { sock ->
                        val msg = sock.getInputStream().bufferedReader().readLine()
                        if (msg == "FOCUS") {
                            focusCallback?.invoke()
                        }
                    }
                } catch (_: Exception) {
                    if (!running.get()) break
                }
            }
        }
    }

    fun setOnFocusRequested(callback: () -> Unit) {
        focusCallback = callback
    }

    fun release() {
        running.set(false)
        runCatching { serverSocket.close() }
        runCatching { lock.release() }
        runCatching { lockChannel.close() }
        runCatching { portFile.delete() }
    }

    companion object {
        fun acquireOrSignalExisting(): DesktopSingleInstance? {
            if (System.getProperty("doflow.singleInstance") == "false") {
                val socket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
                val dummyFile = File.createTempFile("doflow_dummy", ".lock")
                val ch = RandomAccessFile(dummyFile, "rw").channel
                val lock = ch.lock()
                return DesktopSingleInstance(ch, lock, socket, dummyFile)
            }

            val baseDir = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "DoFlow")
            baseDir.mkdirs()
            val lockFile = File(baseDir, "instance.lock")
            val portFile = File(baseDir, "instance.port")

            val channel = RandomAccessFile(lockFile, "rw").channel
            val lock = runCatching { channel.tryLock() }.getOrNull()
            if (lock == null) {
                runCatching { channel.close() }
                val port = runCatching { portFile.readText().trim().toIntOrNull() }.getOrNull()
                if (port != null && port in 1..65535) {
                    runCatching {
                        Socket().use { s ->
                            s.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 1_500)
                            s.soTimeout = 1_500
                            s.getOutputStream().write("FOCUS\n".toByteArray())
                            s.getOutputStream().flush()
                        }
                    }
                }
                return null
            }

            return try {
                val server = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
                portFile.writeText(server.localPort.toString())
                DesktopSingleInstance(channel, lock, server, portFile)
            } catch (e: Exception) {
                runCatching { lock.release() }
                runCatching { channel.close() }
                throw e
            }
        }
    }
}
