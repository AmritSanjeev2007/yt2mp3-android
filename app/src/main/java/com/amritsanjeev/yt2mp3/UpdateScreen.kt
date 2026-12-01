package com.amritsanjeev.yt2mp3

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun UpdateScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("yt-dlp downloads the videos. YouTube changes often, and an old yt-dlp then fails with errors like \"HTTP Error 403: Forbidden\".")
        Text("The app checks for a new version once a day when it starts.", style = MaterialTheme.typography.bodyMedium)

        Column {
            Text("Installed version", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(vm.ytDlpVersion ?: "Setting up...", style = MaterialTheme.typography.titleMedium)
        }
        Column {
            Text("Last checked", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (vm.lastUpdateCheck == 0L) "Never" else DateUtils.getRelativeTimeSpanString(vm.lastUpdateCheck).toString(),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = vm::updateYtDlp, enabled = !vm.updating && !vm.downloading) {
                Text("Update now")
            }
            if (vm.updating) {
                Spacer(Modifier.width(12.dp))
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        if (vm.downloading) Text("Wait for the download to finish first.", style = MaterialTheme.typography.bodyMedium)
        vm.updateStatus?.let { Text(it) }
    }
}
