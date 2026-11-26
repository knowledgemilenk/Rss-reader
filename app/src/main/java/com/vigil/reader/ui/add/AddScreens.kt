package com.vigil.reader.ui.add

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.vigil.reader.R
import com.vigil.reader.VigilApp
import com.vigil.reader.data.StarterFeeds
import com.vigil.reader.net.DiscoveredFeed
import com.vigil.reader.net.Discovery
import com.vigil.reader.parse.OpmlFeed
import com.vigil.reader.sync.SyncWorker
import kotlinx.coroutines.launch

private fun goHome(nav: NavController) = nav.navigate("home") { popUpTo(0) { inclusive = true } }

@Composable
private fun rememberOpmlImport(nav: NavController, onBusy: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val app = context.applicationContext as VigilApp
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            onBusy(true)
            val r = runCatching { app.repo.importOpml(uri) }
            onBusy(false)
            r.onSuccess {
                Toast.makeText(context, "${it.added} sources imported" + if (it.skipped > 0) ", ${it.skipped} already present" else "", Toast.LENGTH_LONG).show()
                app.prefs.update { s -> s.copy(onboarded = true) }
                SyncWorker.refreshNow(app)
                goHome(nav)
            }.onFailure { Toast.makeText(context, "Not a valid OPML file", Toast.LENGTH_LONG).show() }
        }
    }
    return { launcher.launch(arrayOf("*/*")) }
}

@Composable
fun OnboardingScreen(nav: NavController) {
    var busy by remember { mutableStateOf(false) }
    val import = rememberOpmlImport(nav) { busy = it }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(140.dp))
        Text("Vigil", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(48.dp))
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 16.dp))
        Button(onClick = import, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(Icons.Default.FileOpen, null); Text("  Import OPML")
        }
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(onClick = { nav.navigate("starter") }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(Icons.Default.Shield, null); Text("  Security starter pack")
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { nav.navigate("add") }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Add a source") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFeedScreen(nav: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as VigilApp
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    val results = remember { mutableStateListOf<DiscoveredFeed>() }
    val added = remember { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf(false) }
    val import = rememberOpmlImport(nav) { busy = it }

    fun search() {
        if (url.isBlank()) return
        scope.launch {
            loading = true; results.clear()
            results.addAll(runCatching { Discovery(app).discover(url) }.getOrDefault(emptyList()))
            loading = false; searched = true
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Add source") },
            navigationIcon = { IconButton(onClick = { if (added.isNotEmpty()) goHome(nav) else nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        url, { url = it }, label = { Text("Website or feed URL") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() }),
                        trailingIcon = { IconButton(onClick = { search() }) { Icon(Icons.Default.Search, "Find feeds") } },
                    )
                    OutlinedTextField(folder, { folder = it }, label = { Text("Folder (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (loading || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (searched && !loading && results.isEmpty()) Text("No feed found", color = MaterialTheme.colorScheme.error)
                }
            }
            items(results, key = { it.url }) { f ->
                val isAdded = f.url in added
                ListItem(
                    headlineContent = { Text(f.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("${f.items} items · ${f.url}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingContent = {
                        if (isAdded) Icon(Icons.Default.Check, "Added", tint = MaterialTheme.colorScheme.primary)
                        else TextButton(onClick = {
                            scope.launch {
                                val id = app.repo.addFeed(f.url, f.title, f.siteUrl, folder)
                                app.prefs.update { it.copy(onboarded = true) }
                                SyncWorker.refreshNow(app, listOf(id))
                                added += f.url
                            }
                        }) { Text("Add") }
                    },
                )
            }
            item {
                HorizontalDivider(Modifier.padding(vertical = 16.dp))
                ListItem(
                    headlineContent = { Text("Import OPML") }, leadingContent = { Icon(Icons.Default.FileOpen, null) },
                    modifier = Modifier.clickable(enabled = !busy, onClick = import),
                )
                ListItem(
                    headlineContent = { Text("Security starter pack") }, leadingContent = { Icon(Icons.Default.Shield, null) },
                    modifier = Modifier.clickable { nav.navigate("starter") },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarterScreen(nav: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as VigilApp
    val scope = rememberCoroutineScope()
    val existing = remember { mutableStateListOf<String>() }
    val selected = remember { mutableStateListOf<String>().apply { addAll(StarterFeeds.all.map { it.url }) } }
    LaunchedEffect(Unit) { existing.addAll(app.db.feeds().all().map { it.url }) }
    val pending = selected.filter { it !in existing }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Starter pack") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) },
        bottomBar = {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                Button(
                    enabled = pending.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp),
                    onClick = {
                        scope.launch {
                            val chosen = StarterFeeds.all.filter { it.url in pending }
                            app.repo.addFeeds(chosen.map { OpmlFeed(it.title, it.url, null, it.folder) }, chosen.filter { it.priority }.map { it.url }.toSet())
                            app.prefs.update { it.copy(onboarded = true) }
                            SyncWorker.refreshNow(app)
                            goHome(nav)
                        }
                    },
                ) { Text(if (pending.isEmpty()) "Add" else "Add ${pending.size}") }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad)) {
            StarterFeeds.all.groupBy { it.folder }.forEach { (folder, list) ->
                item(key = folder) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(folder, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        val all = list.all { it.url in selected }
                        TextButton(onClick = { if (all) selected.removeAll(list.map { it.url }) else list.forEach { if (it.url !in selected) selected += it.url } }) {
                            Text(if (all) "None" else "All")
                        }
                    }
                }
                items(list, key = { it.url }) { f ->
                    val has = f.url in existing
                    ListItem(
                        headlineContent = { Text(f.title) },
                        trailingContent = {
                            Checkbox(checked = has || f.url in selected, enabled = !has, onCheckedChange = { if (it) selected += f.url else selected -= f.url })
                        },
                        modifier = Modifier.clickable(enabled = !has) { if (f.url in selected) selected -= f.url else selected += f.url },
                    )
                }
            }
        }
    }
}
