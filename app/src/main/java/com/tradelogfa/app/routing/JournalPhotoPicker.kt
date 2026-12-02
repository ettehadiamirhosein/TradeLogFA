package com.tradelogfa.app.routing

import android.content.ContentResolver
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.tradelogfa.domain.repository.TradeImageSource
import java.io.IOException

internal typealias LaunchJournalPhotoPicker = ((TradeImageSource?) -> Unit) -> Boolean

/** Register above the lock gate, so a picker result can be queued for the original draft after PIN. */
@Composable
internal fun rememberJournalPhotoPicker(
    pending: PendingJournalPhotoResult = remember { PendingJournalPhotoResult() },
): LaunchJournalPhotoPicker {
    val resolver = LocalContext.current.applicationContext.contentResolver
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val deliver = pending.deliver
        pending.deliver = null
        val source = uri?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }?.let {
            TradeImageSource { resolver.openInputStream(it) ?: throw IOException("Photo Picker image unavailable.") }
        }
        deliver?.invoke(source)
    }
    return remember(launcher, pending) {
        { deliver ->
            if (pending.deliver != null) {
                true // A second tap cannot launch another picker over the first.
            } else {
                pending.deliver = deliver
                try {
                    launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    true
                } catch (_: RuntimeException) {
                    pending.deliver = null
                    false
                }
            }
        }
    }
}

internal class PendingJournalPhotoResult(var deliver: ((TradeImageSource?) -> Unit)? = null)
