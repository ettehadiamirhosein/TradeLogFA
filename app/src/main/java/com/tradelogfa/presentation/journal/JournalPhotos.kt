package com.tradelogfa.presentation.journal

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tradelogfa.R
import com.tradelogfa.domain.model.TradeId
import com.tradelogfa.domain.model.TradeImageId
import com.tradelogfa.domain.repository.TradeImageSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal typealias JournalImageLoader = suspend (TradeId, TradeImageId, Int) -> ImageBitmap?

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JournalPhotoGallery(
    photos: List<DraftPhoto>,
    tradeId: TradeId?,
    loadImage: JournalImageLoader,
    enabled: Boolean = true,
    onRemove: ((DraftPhoto) -> Unit)? = null,
) {
    var preview by remember { mutableStateOf<DraftPhoto?>(null) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEachIndexed { index, photo ->
            key(photo) {
                val label = stringResource(R.string.trade_photo_number, index + 1)
                Column(Modifier.width(140.dp)) {
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
                        PhotoImage(
                            photo, tradeId, loadImage, label, maxEdge = 360,
                            modifier = Modifier.fillMaxWidth().size(140.dp, 104.dp).clickable(
                                enabled = enabled,
                                onClickLabel = stringResource(R.string.trade_photo_open),
                                onClick = { preview = photo },
                            ),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    if (onRemove != null) {
                        val removeLabel = stringResource(R.string.trade_photo_remove_number, index + 1)
                        TextButton(
                            onClick = { onRemove(photo) },
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .semantics { contentDescription = removeLabel },
                        ) { Text(stringResource(R.string.trade_photo_remove)) }
                    }
                }
            }
        }
    }
    val previewIndex = photos.indexOf(preview)
    if (previewIndex >= 0 && preview != null) {
        val label = stringResource(R.string.trade_photo_number, previewIndex + 1)
        JournalTradeModal(onClose = { preview = null }) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(16.dp).semantics { heading() },
            )
            PhotoImage(
                photos[previewIndex], tradeId, loadImage, label, maxEdge = 1920,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                contentScale = ContentScale.Fit,
            )
            TextButton(
                onClick = { preview = null },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.trade_detail_close)) }
        }
    }
}

@Composable
private fun PhotoImage(
    photo: DraftPhoto,
    tradeId: TradeId?,
    loadImage: JournalImageLoader,
    label: String,
    maxEdge: Int,
    modifier: Modifier,
    contentScale: ContentScale,
) = key(photo, tradeId, maxEdge) {
    val rendered by produceState<PhotoRender>(PhotoRender.Loading, loadImage) {
        val bitmap = try {
            when (photo) {
                is DraftPhoto.Picked -> withContext(Dispatchers.IO) { photo.source.sampledBitmap(maxEdge) }
                is DraftPhoto.Saved -> tradeId?.let { loadImage(it, photo.id, maxEdge) }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        value = if (bitmap == null) PhotoRender.Failed else PhotoRender.Ready(bitmap)
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        when (val result = rendered) {
            PhotoRender.Loading -> CircularProgressIndicator(Modifier.size(24.dp))
            PhotoRender.Failed -> Text(
                stringResource(R.string.trade_photo_unreadable),
                modifier = Modifier.padding(8.dp),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            is PhotoRender.Ready -> Image(
                result.bitmap, contentDescription = label,
                modifier = Modifier.fillMaxSize(), contentScale = contentScale,
            )
        }
    }
}

internal fun TradeImageSource.sampledBitmap(maxEdge: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val longestEdge = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (longestEdge.toLong() > maxEdge.toLong() * sample) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return open().use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
}

private sealed interface PhotoRender {
    data object Loading : PhotoRender
    data object Failed : PhotoRender
    data class Ready(val bitmap: ImageBitmap) : PhotoRender
}
