package com.amritsanjeev.yt2mp3

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Decoded covers, keyed by file path and modification time. */
private val covers = object : LruCache<String, Cover>(200) {}

private class Cover(val image: ImageBitmap?)

/** The cover art embedded in an MP3, or a music note when it has none. */
@Composable
fun CoverArt(file: File?, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val key = file?.let { "${it.path}:${it.lastModified()}" }
    val image by produceState(covers.get(key ?: "")?.image, key) {
        if (file == null || key == null) {
            value = null
            return@produceState
        }
        covers.get(key)?.let { value = it.image; return@produceState }
        value = withContext(Dispatchers.IO) {
            val bytes = Library.get(context).cover(file)
            val bitmap = bytes?.let {
                // Covers are 360px or more; a thumbnail needs far fewer pixels.
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeByteArray(it, 0, it.size, opts)?.asImageBitmap()
            }
            covers.put(key, Cover(bitmap))
            bitmap
        }
    }

    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val img = image
        if (img != null) {
            Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(
                AppIcons.Note,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(size / 5).fillMaxSize(),
            )
        }
    }
}
