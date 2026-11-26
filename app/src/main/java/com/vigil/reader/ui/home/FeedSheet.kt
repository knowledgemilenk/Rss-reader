package com.vigil.reader.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vigil.reader.data.Feed
import com.vigil.reader.data.Folder
import com.vigil.reader.sync.Adaptive
import com.vigil.reader.ui.Fmt
import com.vigil.reader.ui.SwitchRow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedSheet(
    feed: Feed, folders: List<Folder>, base: Int, adaptive: Boolean,
    onDismiss: () -> Unit, onSave: (Feed, String) -> Unit, onDelete: () -> Unit, onMarkRead: () -> Unit, onRefresh: () -> Unit,
) {
    var title by remember { mutableStateOf(feed.title) }
    var folder by remember { mutableStateOf(folders.firstOrNull { it.id == feed.folderId }?.name ?: "") }
    var interval by remember { mutableStateOf(feed.intervalOverrideMin) }
    var priority by remember { mutableStateOf(feed.priority) }
    var notify by remember { mutableStateOf(feed.notify) }
    var fullText by remember { mutableStateOf(feed.fullText) }
    var browser by remember { mutableStateOf(feed.openInBrowser) }
    var confirmDelete by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(folder, { folder = it }, label = { Text("Folder") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (folders.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    folders.filter { it.name != folder }.take(8).forEach { f -> SuggestionChip(onClick = { folder = f.name }, label = { Text(f.name) }) }
                }
                Text("Check frequency", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Auto", 15 to "15m", 30 to "30m", 60 to "1h", 180 to "3h", 360 to "6h", 720 to "12h", 1440 to "24h").forEach { (v, l) ->
                        FilterChip(selected = interval == v, onClick = { interval = v }, label = { Text(l) })
                    }
                }
                val effective = Adaptive.intervalMin(base, adaptive, feed.postIntervalMin, feed.unchangedStreak, feed.ttlMin, interval, priority, feed.errorCount)
                val status = buildList {
                    add("Checked " + Fmt.ago(feed.lastFetchAt))
                    if (feed.postIntervalMin > 0) add("posts every ~" + Fmt.duration(feed.postIntervalMin.toLong()))
                    add("now every " + Fmt.duration(effective.toLong()))
                }.joinToString(" · ")
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                feed.lastError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.height(8.dp))
            SwitchRow("Priority", priority, "Never slowed down by adaptive frequency") { priority = it }
            SwitchRow("Notifications", notify) { notify = it }
            SwitchRow("Load full article", fullText) { fullText = it }
            SwitchRow("Open in browser", browser) { browser = it }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefresh, modifier = Modifier.weight(1f)) { Text("Refresh") }
                OutlinedButton(onClick = onMarkRead, modifier = Modifier.weight(1f)) { Text("Mark read") }
                OutlinedButton(
                    onClick = { confirmDelete = true }, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Remove") }
            }
            Button(
                onClick = {
                    onSave(feed.copy(title = title.trim().ifEmpty { feed.title }, intervalOverrideMin = interval, priority = priority, notify = notify, fullText = fullText, openInBrowser = browser), folder)
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            ) { Text("Save") }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Remove ${feed.title}?") },
        text = { Text("Its articles will be deleted, including starred ones.") },
        confirmButton = { TextButton(onClick = onDelete) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
fun FolderDialog(folder: Folder, onDismiss: () -> Unit, onRename: (String) -> Unit, onDelete: () -> Unit) {
    var name by remember { mutableStateOf(folder.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Folder") },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onRename(name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDelete) { Text("Delete folder", color = MaterialTheme.colorScheme.error) } },
    )
}
