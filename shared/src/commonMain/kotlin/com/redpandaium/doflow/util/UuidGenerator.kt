package com.redpandaium.doflow.util

import kotlin.random.Random

object UuidGenerator {
    fun nextUuid(): String {
        val bytes = Random.nextBytes(16)
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        val hex = bytes.joinToString("") { b ->
            val v = b.toInt() and 0xFF
            val hi = HEX_CHARS[v ushr 4]
            val lo = HEX_CHARS[v and 0x0F]
            "$hi$lo"
        }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
