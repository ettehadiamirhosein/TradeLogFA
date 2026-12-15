package com.tradelogfa.data.local

import android.content.Context
import android.graphics.BitmapFactory
import com.tradelogfa.domain.model.TradeDetails
import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.repository.TradeImageSource
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID

/** Immutable, opaque attachments in a private directory specific to one database. */
internal class TradeImageFiles private constructor(private val directory: File) {
    fun copy(source: TradeImageSource, checkActive: () -> Unit): TradeImageId {
        val id = TradeImageId(UUID.randomUUID().toString())
        publish(id, source, checkActive)
        return id
    }

    fun source(id: TradeImageId): TradeImageSource = TradeImageSource { file(id).inputStream() }

    /** Returns true only if this import created a new file, so rollback never removes an older copy. */
    fun copyFrom(other: TradeImageFiles, id: TradeImageId): Boolean {
        if (file(id).exists()) {
            if (!matches(other, id)) throw IOException("Trade image ID conflicts with an existing file.")
            return false
        }
        publish(id, other.source(id))
        return true
    }

    fun matches(other: TradeImageFiles, id: TradeImageId): Boolean {
        val ours = file(id)
        val theirs = other.file(id)
        return ours.isFile && theirs.isFile && ours.length() == theirs.length() &&
            ours.sha256().contentEquals(theirs.sha256())
    }

    fun deleteIfPresent(id: TradeImageId) {
        // Never make a confirmed Room write look as though it failed because cleanup failed.
        runCatching { file(id).delete() }
    }

    private fun file(id: TradeImageId): File = File(directory, id.value)

    private fun publish(id: TradeImageId, source: TradeImageSource, checkActive: () -> Unit = {}) {
        Files.createDirectories(directory.toPath())
        val pending = File.createTempFile(".image-", ".tmp", directory)
        try {
            copyValidatedTradeImage(source, pending, checkActive)
            // Move within the same directory, without replace; a partial copy is never referenced by Room.
            Files.move(pending.toPath(), file(id).toPath())
        } finally {
            runCatching { pending.delete() }
        }
    }

    companion object {
        fun forDatabase(context: Context, name: String): TradeImageFiles {
            require(name.matches(Regex("[A-Za-z0-9_.-]+\\.db"))) { "Invalid journal database name." }
            return TradeImageFiles(File(context.noBackupFilesDir, "trade-images/$name"))
        }
    }
}

internal fun copyValidatedTradeImage(source: TradeImageSource, destination: File, checkActive: () -> Unit): String? {
    val maxBytes = TradeDetails.MAX_IMAGE_MIB * 1024L * 1024L
    source.open().use { input ->
        FileOutputStream(destination).use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                checkActive()
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) throw IOException("Trade image is too large.")
                output.write(buffer, 0, count)
            }
            output.fd.sync()
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(destination.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Unreadable trade image.")
    checkActive()
    return bounds.outMimeType
}

private fun File.sha256(): ByteArray = inputStream().use { input ->
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
    }
    digest.digest()
}
