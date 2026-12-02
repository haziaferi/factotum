package com.hazia.factotum.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.hazia.factotum.data.image.MAX_PICKED_BYTES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/**
 * Where an item's picture comes from (SPEC:R220): [take] opens the camera, [pick] the photo picker.
 * No layout: the item page (track B) places what starts them. [take] says false when no camera app
 * is there to open.
 */
class PictureSources internal constructor(val take: () -> Boolean, val pick: () -> Unit)

/**
 * The camera writes into `taken/` in the app's cache, through the app's FileProvider, and the file
 * is deleted once read; the photo picker hands a content URI. Either is read whole off the main
 * thread, refused over [MAX_PICKED_BYTES], and handed to [onPicked] as the bytes the data layer
 * scales (SPEC:R169). The app asks for no camera permission: the camera app takes the photo.
 */
@Composable
fun rememberPictureSources(onPicked: (ByteArray) -> Unit): PictureSources {
    val context = LocalContext.current.applicationContext
    val handOn by rememberUpdatedState(onPicked)
    val scope = rememberCoroutineScope()
    val target = remember { takenFile(context) }
    val uri = remember { FileProvider.getUriForFile(context, "${context.packageName}$AUTHORITY_SUFFIX", target) }
    fun read(from: Uri, after: () -> Unit = {}) = scope.launch {
        val bytes = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(from)?.use { readAtMost(it, MAX_PICKED_BYTES) }
            } catch (e: Exception) {
                Log.w("Factotum", "a picked picture could not be read", e)
                null
            } finally {
                after()
            }
        }
        if (bytes != null) handOn(bytes)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) read(uri) { target.delete() } else target.delete()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked -> picked?.let { read(it) } }
    return remember(camera, picker) {
        PictureSources(
            take = {
                try {
                    camera.launch(uri)
                    true
                } catch (_: ActivityNotFoundException) {
                    false
                }
            },
            pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
    }
}

/** The FileProvider's authority is the package name and this (`AndroidManifest.xml`). */
const val AUTHORITY_SUFFIX = ".pictures"

/** Where the camera writes a photo taken for an item, under the provider's `taken/` path (`res/xml/taken_pictures.xml`). */
fun takenFile(context: Context): File = File(context.cacheDir, "taken").apply { mkdirs() }.let { File(it, "photo.jpg") }

/** All of [input], or null when it holds more than [max] bytes: a picture that large is refused, not cut short. */
fun readAtMost(input: InputStream, max: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) return out.toByteArray()
        if (out.size() + n > max) return null
        out.write(buffer, 0, n)
    }
}
