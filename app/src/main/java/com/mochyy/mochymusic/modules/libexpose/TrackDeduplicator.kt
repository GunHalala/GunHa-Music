package com.gunhalala.gunhamusic.Music

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.Normalizer

object TrackDeduplicator {

    private val noiseRegex = Regex(
        """\b(official|mv|lyrics?|audio|hd|4k|remaster(ed)?|flac|mp3|wav|320kbps|lossless)\b|[\[\]()_.-]+"""
    )

    data class TrackCandidate(
        val id: String,
        val sourceId: String?,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val bitrateKbps: Int,
        val isLossless: Boolean,
        val file: File?
    )

    fun normalizeText(input: String): String {
        val noDiacritics = Normalizer.Form.NFD
            .let { Normalizer.normalize(input.lowercase(), it) }
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return noDiacritics
            .replace(noiseRegex, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun buildNormalizedKey(title: String, artist: String, durationMs: Long): String {
        val t = normalizeText(title)
        val a = normalizeText(artist)
        val bucketSec = (durationMs / 1000L) / 2L // dung sai ~2 giây
        return "$t|$a|$bucketSec"
    }

    fun computeFastFingerprint(file: File): String {
        if (!file.exists() || !file.isFile) return ""
        val chunkSize = 256 * 1024
        val length = file.length()
        val digest = MessageDigest.getInstance("SHA-256")

        FileInputStream(file).use { input ->
            val head = ByteArray(minOf(chunkSize.toLong(), length).toInt())
            val headRead = input.read(head)
            if (headRead > 0) digest.update(head, 0, headRead)

            if (length > chunkSize * 2L) {
                input.channel.position(length - chunkSize)
                val tail = ByteArray(chunkSize)
                val tailRead = input.read(tail)
                if (tailRead > 0) digest.update(tail, 0, tailRead)
            }
        }

        digest.update(length.toString().toByteArray())
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun shouldReplaceExisting(existing: TrackCandidate, incoming: TrackCandidate): Boolean {
        if (incoming.isLossless && !existing.isLossless) return true
        if (incoming.isLossless == existing.isLossless) {
            return incoming.bitrateKbps > existing.bitrateKbps + 32
        }
        return false
    }
}
