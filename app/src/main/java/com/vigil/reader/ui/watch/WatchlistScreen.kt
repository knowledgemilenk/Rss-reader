package com.vigil.reader.ui.watch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.vigil.reader.VigilApp
import com.vigil.reader.data.Keyword
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchlistScreen(nav: NavController) {
    val app = LocalContext.current.applicationContext as VigilApp
    val db = app.db
    val scope = rememberCoroutineScope()
    val keywords by db.misc().observeKeywords().collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var term by remember { mutableStateOf("") }

    fun add() {
        val t = term.trim()
        if (t.isEmpty()) return
        val kind = tab
        term = ""
        scope.launch {
            db.misc().insertKeyword(Keyword(term = t, kind = kind))
            val p = "%$t%"
            if (kind == 0) db.articles().setWatchLike(p, true) else db.articles().setMutedLike(p, true)
        }
    }

    fun remove(k: Keyword) = scope.launch {
        db.misc().deleteKeyword(k)
        val p = "%${k.term}%"
        if (k.kind == 0) db.articles().setWatchLike(p, false) else db.articles().setMutedLike(p, false)
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Watchlist") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Alert") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Mute") })
            }
            OutlinedTextField(
                term, { term = it }, singleLine = true,
                label = { Text(if (tab == 0) "Vendor, product, CVE, actor" else "Word to hide") },
                supportingText = { Text(if (tab == 0) "High-priority notification when it appears" else "Matching articles are hidden") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                trailingIcon = { IconButton(onClick = { add() }) { Icon(Icons.Default.Add, "Add") } },
                modifier = Modifier.fillMaxWidth().padding(20.dp),
            )
            LazyColumn {
                items(keywords.filter { it.kind == tab }, key = { it.id }) { k ->
                    ListItem(
                        headlineContent = { Text(k.term) },
                        trailingContent = { IconButton(onClick = { remove(k) }) { Icon(Icons.Default.Close, "Remove") } },
                    )
                }
            }
        }
    }
}
