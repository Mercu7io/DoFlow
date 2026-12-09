package com.redpandaium.doflow.desktop

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinUser
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Registers a Windows system-wide hotkey (Ctrl + Shift + Space) via Win32 RegisterHotKey
 * to summon or dismiss the DoFlow Floating Mini-Widget from any application.
 */
class WindowsGlobalHotkey(
    private val onTriggered: () -> Unit
) {
    private val active = AtomicBoolean(true)
    @Volatile
    private var nativeThreadId: Int = 0

    init {
        val os = System.getProperty("os.name").orEmpty()
        if (os.contains("Windows", ignoreCase = true)) {
            thread(isDaemon = true, name = "DoFlow-GlobalHotkey") {
                val user32 = User32.INSTANCE
                nativeThreadId = Kernel32.INSTANCE.GetCurrentThreadId()
                // MOD_CONTROL (0x0002) | MOD_SHIFT (0x0004) | MOD_NOREPEAT (0x4000), VK_SPACE (0x20)
                val modifiers = 0x0002 or 0x0004 or 0x4000
                val vkSpace = 0x20
                val registered = runCatching {
                    user32.RegisterHotKey(null, HOTKEY_ID, modifiers, vkSpace)
                }.getOrDefault(false)
                if (registered) {
                    try {
                        val msg = WinUser.MSG()
                        while (active.get() && user32.GetMessage(msg, null, 0, 0) != 0) {
                            if (msg.message == WinUser.WM_HOTKEY && msg.wParam.toInt() == HOTKEY_ID) {
                                onTriggered()
                            }
                        }
                    } catch (_: Exception) {
                        // Ignore clean shutdown errors
                    } finally {
                        runCatching { user32.UnregisterHotKey(null, HOTKEY_ID) }
                    }
                }
            }
        }
    }

    fun close() {
        if (!active.compareAndSet(true, false)) return
        val tid = nativeThreadId
        if (tid != 0) {
            runCatching {
                User32.INSTANCE.PostThreadMessage(tid, WinUser.WM_QUIT, null, null)
            }
        }
    }

    private companion object {
        const val HOTKEY_ID = 0x4446 // 'DF'
    }
}
