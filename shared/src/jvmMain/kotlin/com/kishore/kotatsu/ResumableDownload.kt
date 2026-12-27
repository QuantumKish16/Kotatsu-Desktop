package com.kishore.kotatsu

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

private class PermanentHttpException(code: Int) : IOException("Server returned HTTP $code")

/**
 * Downloads [url] into [part], resuming from the bytes already there and retrying transient
 * failures. [part] is kept on failure so the next call continues where this one stopped.
 *
 * @param expectedSize exact file size, or 0 if unknown.
 */
internal suspend fun downloadResumable(
    url: String,
    part: File,
    expectedSize: Long = 0L,
    maxAttempts: Int = 4,
    shouldStop: () -> Boolean = { false },
    onProgress: (done: Long, total: Long) -> Unit
) {
    var attempt = 1
    while (true) {
        try {
            downloadOnce(url, part, expectedSize, shouldStop, onProgress)
            return
        } catch (e: PermanentHttpException) {
            throw e
        } catch (e: IOException) {
            if (attempt >= maxAttempts) throw e
            delay(2_000L * attempt)
            attempt++
        }
    }
}

private suspend fun downloadOnce(
    url: String,
    part: File,
    expectedSize: Long,
    shouldStop: () -> Boolean,
    onProgress: (done: Long, total: Long) -> Unit
) {
    var have = part.length()
    if (expectedSize > 0) {
        if (have == expectedSize) return
        if (have > expectedSize) {
            part.delete()
            have = 0L
        }
    }

    val connection = URI(url).toURL().openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        connection.setRequestProperty("User-Agent", "KotatsuDesktop")
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (have > 0) connection.setRequestProperty("Range", "bytes=$have-")

        val code = connection.responseCode
        if (code == 416) {
            part.delete()
            throw IOException("Partial file was rejected, restarting")
        }
        if (code != 200 && code != 206) {
            if (code in 400..499 && code != 408 && code != 429) throw PermanentHttpException(code)
            throw IOException("Server returned HTTP $code")
        }
        val append = code == 206
        if (append && connection.getHeaderField("Content-Range")?.startsWith("bytes $have-") != true) {
            part.delete()
            throw IOException("Server resumed at the wrong position, restarting")
        }
        if (!append) have = 0L

        val length = connection.contentLengthLong
        val total = when {
            expectedSize > 0 -> expectedSize
            length > 0 -> have + length
            else -> 0L
        }

        var done = have
        connection.inputStream.use { input ->
            FileOutputStream(part, append).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    if (shouldStop()) throw CancellationException("Download stopped")
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    done += read
                    onProgress(done, total)
                }
            }
        }
        if (total > 0 && done < total) throw IOException("Incomplete download ($done of $total bytes)")
    } finally {
        connection.disconnect()
    }
}

/** Hugging Face sends the SHA-256 of large files in X-Linked-ETag. Null if unavailable. */
internal fun huggingFaceSha256(url: String): String? = runCatching {
    val connection = URI(url).toURL().openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.requestMethod = "HEAD"
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.getHeaderField("X-Linked-ETag")
            ?.trim('"')
            ?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
    } finally {
        connection.disconnect()
    }
}.getOrNull()
