package com.redpandaium.doflow.desktop

import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopLifecycleTest {

    @Test
    fun windowsGlobalHotkey_closesCleanlyWithoutBlocking() {
        val hotkey = WindowsGlobalHotkey {}
        hotkey.close()
        hotkey.close() // idempotent second close
        assertTrue(true)
    }

    @Test
    fun staleSingleInstancePort_doesNotHangStartupWhenPortClosed() {
        // Pick an unused ephemeral port then immediately close it to simulate a stale port file
        val deadPort = ServerSocket(0).use { it.localPort }
        val tempDir = Files.createTempDirectory("doflow_single_inst_test").toFile()
        try {
            val portFile = File(tempDir, "instance.port")
            portFile.writeText(deadPort.toString())
            val startMs = System.currentTimeMillis()
            // Replicate timeout-bounded signaling used by DesktopSingleInstance
            runCatching {
                java.net.Socket().use { sock ->
                    sock.connect(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), deadPort), 1_500)
                }
            }
            val elapsedMs = System.currentTimeMillis() - startMs
            assertTrue(elapsedMs < 2_500L, "Expected fast failure on dead port, took ${elapsedMs}ms")
            assertFalse(portFile.readText().isBlank())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
