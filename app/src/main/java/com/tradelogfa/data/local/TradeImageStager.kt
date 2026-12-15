package com.tradelogfa.data.local

import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.repository.TradeImageSource
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class StagedTradeImage(val id: TradeImageId, val file: File, val mimeType: String)

internal interface TradeImageStager {
    suspend fun <T> withStagedImages(
        sources: List<TradeImageSource>,
        useImages: suspend (List<StagedTradeImage>) -> T,
    ): T
}

internal class AndroidTradeImageStager(private val cacheDirectory: File) : TradeImageStager {
    override suspend fun <T> withStagedImages(
        sources: List<TradeImageSource>,
        useImages: suspend (List<StagedTradeImage>) -> T,
    ): T {
        val files = mutableListOf<File>()
        try {
            val staged = withContext(Dispatchers.IO) {
                val context = currentCoroutineContext()
                sources.map { source ->
                    val file = File.createTempFile("trade-image-", ".tmp", cacheDirectory).also(files::add)
                    val mimeType = copyValidatedTradeImage(source, file, context::ensureActive)
                        ?.takeIf { it.startsWith("image/") } ?: throw IOException("Unsupported trade image type.")
                    StagedTradeImage(TradeImageId(UUID.randomUUID().toString()), file, mimeType)
                }
            }
            return useImages(staged)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { files.forEach { runCatching { it.delete() } } }
        }
    }
}
