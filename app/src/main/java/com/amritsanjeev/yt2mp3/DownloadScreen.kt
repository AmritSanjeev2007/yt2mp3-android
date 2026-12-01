package com.amritsanjeev.yt2mp3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** The PC app's window: link box, preview, Download button and status. */
@Composable
fun DownloadScreen(vm: MainViewModel, onOpenLibrary: () -> Unit, modifier: Modifier = Modifier) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = vm.url,
            onValueChange = vm::onUrlChange,
            label = { Text("Video link") },
            placeholder = { Text("https://www.youtube.com/watch?v=...") },
            singleLine = true,
            enabled = !vm.downloading,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { vm.download() }),
            trailingIcon = {
                TextButton(
                    enabled = !vm.downloading,
                    onClick = { clipboard.getText()?.text?.let { vm.onUrlChange(findLink(it) ?: it.trim()) } },
                ) { Text("Paste") }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Preview(vm)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = vm::download, enabled = !vm.downloading && vm.url.isNotBlank()) {
                Text("Download")
            }
            if (vm.downloading) {
                Spacer(Modifier.width(12.dp))
                OutlinedButton(onClick = vm::cancel) { Text("Cancel") }
            }
        }

        if (vm.downloading) {
            val p = vm.progress
            if (p == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            }
        }

        HorizontalDivider()
        Text(vm.status, style = MaterialTheme.typography.bodyMedium)
        if (vm.lastDownload != null && !vm.downloading) {
            TextButton(onClick = onOpenLibrary) { Text("Open library") }
        }
    }
}

@Composable
private fun Preview(vm: MainViewModel) {
    if (vm.loadingInfo) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text("Loading video info...")
        }
        return
    }
    val info = vm.info ?: return

    Card(Modifier.fillMaxWidth()) {
        info.thumbnail?.let {
            AsyncImage(
                model = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
            )
        }
        Column(Modifier.padding(12.dp)) {
            Text(info.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            info.channel?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Spacer(Modifier.height(8.dp))
            Stat("Length", info.duration?.let(::formatDuration))
            Stat("Views", info.viewCount?.let(::formatCount))
            Stat("Likes", info.likeCount?.let(::formatCount))
            Stat("Uploaded", info.uploadDate)
        }
    }
}

@Composable
private fun Stat(name: String, value: String?) {
    value ?: return
    Row {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
