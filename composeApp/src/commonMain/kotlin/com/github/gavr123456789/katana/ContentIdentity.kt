package com.github.gavr123456789.katana

internal class ContentSha256 {
    private val state = intArrayOf(
        0x6a09e667,
        0xbb67ae85.toInt(),
        0x3c6ef372,
        0xa54ff53a.toInt(),
        0x510e527f,
        0x9b05688c.toInt(),
        0x1f83d9ab,
        0x5be0cd19
    )
    private val buffer = ByteArray(64)
    private var bufferedBytes = 0
    private var totalBytes = 0L

    fun update(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset) {
        require(offset >= 0 && length >= 0 && offset + length <= bytes.size)
        totalBytes += length
        var cursor = offset
        var remaining = length

        if (bufferedBytes > 0) {
            val copied = minOf(64 - bufferedBytes, remaining)
            bytes.copyInto(buffer, bufferedBytes, cursor, cursor + copied)
            bufferedBytes += copied
            cursor += copied
            remaining -= copied
            if (bufferedBytes == 64) {
                processBlock(buffer, 0)
                bufferedBytes = 0
            }
        }

        while (remaining >= 64) {
            processBlock(bytes, cursor)
            cursor += 64
            remaining -= 64
        }

        if (remaining > 0) {
            bytes.copyInto(buffer, 0, cursor, cursor + remaining)
            bufferedBytes = remaining
        }
    }

    fun digest(): ByteArray {
        val tail = ByteArray(if (bufferedBytes < 56) 64 else 128)
        buffer.copyInto(tail, 0, 0, bufferedBytes)
        tail[bufferedBytes] = 0x80.toByte()
        val bitLength = totalBytes * 8L
        for (index in 0 until 8) {
            tail[tail.size - 1 - index] = (bitLength ushr (index * 8)).toByte()
        }
        var offset = 0
        while (offset < tail.size) {
            processBlock(tail, offset)
            offset += 64
        }

        val result = ByteArray(32)
        state.forEachIndexed { index, word ->
            result[index * 4] = (word ushr 24).toByte()
            result[index * 4 + 1] = (word ushr 16).toByte()
            result[index * 4 + 2] = (word ushr 8).toByte()
            result[index * 4 + 3] = word.toByte()
        }
        return result
    }

    private fun processBlock(bytes: ByteArray, offset: Int) {
        val words = IntArray(64)
        for (index in 0 until 16) {
            val start = offset + index * 4
            words[index] = ((bytes[start].toInt() and 0xff) shl 24) or
                ((bytes[start + 1].toInt() and 0xff) shl 16) or
                ((bytes[start + 2].toInt() and 0xff) shl 8) or
                (bytes[start + 3].toInt() and 0xff)
        }
        for (index in 16 until 64) {
            val x = words[index - 15]
            val y = words[index - 2]
            val s0 = rotateRight(x, 7) xor rotateRight(x, 18) xor (x ushr 3)
            val s1 = rotateRight(y, 17) xor rotateRight(y, 19) xor (y ushr 10)
            words[index] = words[index - 16] + s0 + words[index - 7] + s1
        }

        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]

        for (index in 0 until 64) {
            val sum1 = rotateRight(e, 6) xor rotateRight(e, 11) xor rotateRight(e, 25)
            val choice = (e and f) xor (e.inv() and g)
            val temp1 = h + sum1 + choice + ROUND_CONSTANTS[index] + words[index]
            val sum0 = rotateRight(a, 2) xor rotateRight(a, 13) xor rotateRight(a, 22)
            val majority = (a and b) xor (a and c) xor (b and c)
            val temp2 = sum0 + majority
            h = g
            g = f
            f = e
            e = d + temp1
            d = c
            c = b
            b = a
            a = temp1 + temp2
        }

        state[0] += a
        state[1] += b
        state[2] += c
        state[3] += d
        state[4] += e
        state[5] += f
        state[6] += g
        state[7] += h
    }

    private fun rotateRight(value: Int, count: Int): Int =
        (value ushr count) or (value shl (32 - count))

    private companion object {
        val ROUND_CONSTANTS = intArrayOf(
            0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(),
            0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
            0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3,
            0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
            0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc,
            0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(),
            0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
            0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
            0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
            0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(),
            0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5,
            0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
            0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(),
            0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt()
        )
    }
}

internal fun contentIdentity(bytes: ByteArray): String = contentIdentityFromDigest(
    ContentSha256().apply { update(bytes) }.digest()
)

internal fun contentIdentityFromDigest(digest: ByteArray): String = buildString(71) {
    append("sha256:")
    digest.forEach { byte ->
        val value = byte.toInt() and 0xff
        append(HEX[value ushr 4])
        append(HEX[value and 0x0f])
    }
}

private const val HEX = "0123456789abcdef"
