package com.redpandaium.doflow.data.security

/**
 * Pure-Kotlin RFC 3394 AES Key Wrap / Key Unwrap backed by standard FIPS 197 AES-128/192/256.
 * Used strictly for OpenTodo E2EE KEK <-> DEK key wrapping and unwrapping.
 */
internal object Rfc3394AesKeyWrap {

    private val SBOX = intArrayOf(
        0x63, 0x7c, 0x77, 0x7b, 0xf2, 0x6b, 0x6f, 0xc5, 0x30, 0x01, 0x67, 0x2b, 0xfe, 0xd7, 0xab, 0x76,
        0xca, 0x82, 0xc9, 0x7d, 0xfa, 0x59, 0x47, 0xf0, 0xad, 0xd4, 0xa2, 0xaf, 0x9c, 0xa4, 0x72, 0xc0,
        0xb7, 0xfd, 0x93, 0x26, 0x36, 0x3f, 0xf7, 0xcc, 0x34, 0xa5, 0xe5, 0xf1, 0x71, 0xd8, 0x31, 0x15,
        0x04, 0xc7, 0x23, 0xc3, 0x18, 0x96, 0x05, 0x9a, 0x07, 0x12, 0x80, 0xe2, 0xeb, 0x27, 0xb2, 0x75,
        0x09, 0x83, 0x2c, 0x1a, 0x1b, 0x6e, 0x5a, 0xa0, 0x52, 0x3b, 0xd6, 0xb3, 0x29, 0xe3, 0x2f, 0x84,
        0x53, 0xd1, 0x00, 0xed, 0x20, 0xfc, 0xb1, 0x5b, 0x6a, 0xcb, 0xbe, 0x39, 0x4a, 0x4c, 0x58, 0xcf,
        0xd0, 0xef, 0xaa, 0xfb, 0x43, 0x4d, 0x33, 0x85, 0x45, 0xf9, 0x02, 0x7f, 0x50, 0x3c, 0x9f, 0xa8,
        0x51, 0xa3, 0x40, 0x8f, 0x92, 0x9d, 0x38, 0xf5, 0xbc, 0xb6, 0xda, 0x21, 0x10, 0xff, 0xf3, 0xd2,
        0xcd, 0x0c, 0x13, 0xec, 0x5f, 0x97, 0x44, 0x17, 0xc4, 0xa7, 0x7e, 0x3d, 0x64, 0x5d, 0x19, 0x73,
        0x60, 0x81, 0x4f, 0xdc, 0x22, 0x2a, 0x90, 0x88, 0x46, 0xee, 0xb8, 0x14, 0xde, 0x5e, 0x0b, 0xdb,
        0xe0, 0x32, 0x3a, 0x0a, 0x49, 0x06, 0x24, 0x5c, 0xc2, 0xd3, 0xac, 0x62, 0x91, 0x95, 0xe4, 0x79,
        0xe7, 0xc8, 0x37, 0x6d, 0x8d, 0xd5, 0x4e, 0xa9, 0x6c, 0x56, 0xf4, 0xea, 0x65, 0x7a, 0xae, 0x08,
        0xba, 0x78, 0x25, 0x2e, 0x1c, 0xa6, 0xb4, 0xc6, 0xe8, 0xdd, 0x74, 0x1f, 0x4b, 0xbd, 0x8b, 0x8a,
        0x70, 0x3e, 0xb5, 0x66, 0x48, 0x03, 0xf6, 0x0e, 0x61, 0x35, 0x57, 0xb9, 0x86, 0xc1, 0x1d, 0x9e,
        0xe1, 0xf8, 0x98, 0x11, 0x69, 0xd9, 0x8e, 0x94, 0x9b, 0x1e, 0x87, 0xe9, 0xce, 0x55, 0x28, 0xdf,
        0x8c, 0xa1, 0x89, 0x0d, 0xbf, 0xe6, 0x42, 0x68, 0x41, 0x99, 0x2d, 0x0f, 0xb0, 0x54, 0xbb, 0x16
    )

    private val INV_SBOX = IntArray(256).apply {
        for (i in 0 until 256) {
            this[SBOX[i]] = i
        }
    }

    private val RCON = intArrayOf(0x01, 0x02, 0x04, 0x08, 0x10, 0x20, 0x40, 0x80, 0x1b, 0x36)

    fun wrap(kek: ByteArray, key: ByteArray): ByteArray {
        require(key.size >= 16 && key.size % 8 == 0) { "Wrapped key must be >= 16 bytes and a multiple of 8 bytes." }
        val (nr, roundKeys) = expandKey(kek)
        val n = key.size / 8
        val a = ByteArray(8) { 0xA6.toByte() }
        val r = Array(n) { i -> key.copyOfRange(i * 8, (i + 1) * 8) }
        val block = ByteArray(16)

        for (j in 0 until 6) {
            for (i in 1..n) {
                a.copyInto(block, 0)
                r[i - 1].copyInto(block, 8)
                val b = encryptBlock(roundKeys, nr, block)
                val t = (n.toLong() * j.toLong()) + i.toLong()
                for (k in 0 until 8) {
                    val tByte = ((t ushr ((7 - k) * 8)) and 0xFFL).toInt()
                    a[k] = ((b[k].toInt() and 0xFF) xor tByte).toByte()
                    r[i - 1][k] = b[8 + k]
                }
            }
        }

        val out = ByteArray((n + 1) * 8)
        a.copyInto(out, 0)
        for (i in 0 until n) {
            r[i].copyInto(out, (i + 1) * 8)
        }
        return out
    }

    fun unwrap(kek: ByteArray, wrapped: ByteArray): ByteArray? {
        if (wrapped.size < 24 || wrapped.size % 8 != 0) return null
        if (kek.size != 16 && kek.size != 24 && kek.size != 32) return null
        val (nr, roundKeys) = expandKey(kek)
        val n = (wrapped.size / 8) - 1
        val a = wrapped.copyOfRange(0, 8)
        val r = Array(n) { i -> wrapped.copyOfRange((i + 1) * 8, (i + 2) * 8) }
        val block = ByteArray(16)

        for (j in 5 downTo 0) {
            for (i in n downTo 1) {
                val t = (n.toLong() * j.toLong()) + i.toLong()
                for (k in 0 until 8) {
                    val tByte = ((t ushr ((7 - k) * 8)) and 0xFFL).toInt()
                    block[k] = ((a[k].toInt() and 0xFF) xor tByte).toByte()
                }
                r[i - 1].copyInto(block, 8)
                val b = decryptBlock(roundKeys, nr, block)
                b.copyInto(a, 0, 0, 8)
                b.copyInto(r[i - 1], 0, 8, 16)
            }
        }

        var integrityDiff = 0
        for (byte in a) {
            integrityDiff = integrityDiff or ((byte.toInt() and 0xFF) xor 0xA6)
        }
        if (integrityDiff != 0) return null

        val out = ByteArray(n * 8)
        for (i in 0 until n) {
            r[i].copyInto(out, i * 8)
        }
        return out
    }

    private fun expandKey(key: ByteArray): Pair<Int, IntArray> {
        val nk = when (key.size) {
            16 -> 4
            24 -> 6
            32 -> 8
            else -> throw IllegalArgumentException("AES KEK must be 16, 24, or 32 bytes (was ${key.size}).")
        }
        val nr = nk + 6
        val totalBytes = (nr + 1) * 16
        val w = IntArray(totalBytes)
        for (i in key.indices) {
            w[i] = key[i].toInt() and 0xFF
        }
        val temp = IntArray(4)
        var wordIdx = nk
        val totalWords = 4 * (nr + 1)
        while (wordIdx < totalWords) {
            val prevOffset = (wordIdx - 1) * 4
            for (k in 0 until 4) {
                temp[k] = w[prevOffset + k]
            }
            if (wordIdx % nk == 0) {
                val t0 = temp[0]
                temp[0] = SBOX[temp[1]] xor RCON[(wordIdx / nk) - 1]
                temp[1] = SBOX[temp[2]]
                temp[2] = SBOX[temp[3]]
                temp[3] = SBOX[t0]
            } else if (nk == 8 && wordIdx % nk == 4) {
                for (k in 0 until 4) {
                    temp[k] = SBOX[temp[k]]
                }
            }
            val dstOffset = wordIdx * 4
            val srcOffset = (wordIdx - nk) * 4
            for (k in 0 until 4) {
                w[dstOffset + k] = w[srcOffset + k] xor temp[k]
            }
            wordIdx++
        }
        return nr to w
    }

    private fun encryptBlock(roundKeys: IntArray, nr: Int, input: ByteArray): ByteArray {
        val s = IntArray(16) { input[it].toInt() and 0xFF }
        addRoundKey(s, roundKeys, 0)
        for (round in 1 until nr) {
            subBytes(s, SBOX)
            shiftRows(s)
            mixColumns(s)
            addRoundKey(s, roundKeys, round * 16)
        }
        subBytes(s, SBOX)
        shiftRows(s)
        addRoundKey(s, roundKeys, nr * 16)
        return ByteArray(16) { s[it].toByte() }
    }

    private fun decryptBlock(roundKeys: IntArray, nr: Int, input: ByteArray): ByteArray {
        val s = IntArray(16) { input[it].toInt() and 0xFF }
        addRoundKey(s, roundKeys, nr * 16)
        for (round in (nr - 1) downTo 1) {
            invShiftRows(s)
            subBytes(s, INV_SBOX)
            addRoundKey(s, roundKeys, round * 16)
            invMixColumns(s)
        }
        invShiftRows(s)
        subBytes(s, INV_SBOX)
        addRoundKey(s, roundKeys, 0)
        return ByteArray(16) { s[it].toByte() }
    }

    private fun addRoundKey(s: IntArray, roundKeys: IntArray, offset: Int) {
        for (i in 0 until 16) {
            s[i] = s[i] xor roundKeys[offset + i]
        }
    }

    private fun subBytes(s: IntArray, table: IntArray) {
        for (i in 0 until 16) {
            s[i] = table[s[i]]
        }
    }

    private fun shiftRows(s: IntArray) {
        // Row 1: shift left 1
        val r1 = s[1]; s[1] = s[5]; s[5] = s[9]; s[9] = s[13]; s[13] = r1
        // Row 2: shift left 2
        val r2a = s[2]; val r2b = s[6]; s[2] = s[10]; s[6] = s[14]; s[10] = r2a; s[14] = r2b
        // Row 3: shift left 3 (right 1)
        val r3 = s[15]; s[15] = s[11]; s[11] = s[7]; s[7] = s[3]; s[3] = r3
    }

    private fun invShiftRows(s: IntArray) {
        // Row 1: shift right 1
        val r1 = s[13]; s[13] = s[9]; s[9] = s[5]; s[5] = s[1]; s[1] = r1
        // Row 2: shift right 2
        val r2a = s[2]; val r2b = s[6]; s[2] = s[10]; s[6] = s[14]; s[10] = r2a; s[14] = r2b
        // Row 3: shift right 3 (left 1)
        val r3 = s[3]; s[3] = s[7]; s[7] = s[11]; s[11] = s[15]; s[15] = r3
    }

    private fun mixColumns(s: IntArray) {
        for (c in 0 until 4) {
            val base = c * 4
            val s0 = s[base]
            val s1 = s[base + 1]
            val s2 = s[base + 2]
            val s3 = s[base + 3]
            val t = s0 xor s1 xor s2 xor s3
            s[base] = s0 xor t xor xtime(s0 xor s1)
            s[base + 1] = s1 xor t xor xtime(s1 xor s2)
            s[base + 2] = s2 xor t xor xtime(s2 xor s3)
            s[base + 3] = s3 xor t xor xtime(s3 xor s0)
        }
    }

    private fun invMixColumns(s: IntArray) {
        for (c in 0 until 4) {
            val base = c * 4
            val s0 = s[base]
            val s1 = s[base + 1]
            val s2 = s[base + 2]
            val s3 = s[base + 3]
            s[base] = gfMul(0x0e, s0) xor gfMul(0x0b, s1) xor gfMul(0x0d, s2) xor gfMul(0x09, s3)
            s[base + 1] = gfMul(0x09, s0) xor gfMul(0x0e, s1) xor gfMul(0x0b, s2) xor gfMul(0x0d, s3)
            s[base + 2] = gfMul(0x0d, s0) xor gfMul(0x09, s1) xor gfMul(0x0e, s2) xor gfMul(0x0b, s3)
            s[base + 3] = gfMul(0x0b, s0) xor gfMul(0x0d, s1) xor gfMul(0x09, s2) xor gfMul(0x0e, s3)
        }
    }

    private fun xtime(b: Int): Int {
        val shifted = b shl 1
        return if ((b and 0x80) != 0) (shifted xor 0x1b) and 0xFF else shifted and 0xFF
    }

    private fun gfMul(a: Int, b: Int): Int {
        var x = a
        var y = b
        var res = 0
        repeat(8) {
            if ((y and 1) != 0) res = res xor x
            x = xtime(x)
            y = y ushr 1
        }
        return res
    }
}
