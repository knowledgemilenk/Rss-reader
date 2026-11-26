package com.vigil.reader.ui.reader

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color as AColor
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.vigil.reader.VigilApp
import com.vigil.reader.data.Settings
import com.vigil.reader.parse.Intel
import com.vigil.reader.ui.Fmt
import com.vigil.reader.ui.openUrl
import com.vigil.reader.ui.shareText
import com.vigil.reader.ui.theme.LocalDark
import com.vigil.reader.ui.theme.LocalSignal
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(nav: NavController, vm: ReaderViewModel = viewModel()) {
    val content by vm.content.collectAsStateWithLifecycle()
    val loadingFull by vm.loadingFull.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsState(initial = null)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf(false) }
    var showIocs by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }

    fun go(older: Boolean) = scope.launch {
        val next = vm.neighbor(older)
        if (next == null) snackbar.showSnackbar(if (older) "No older articles" else "No newer articles")
        else nav.navigate("reader/$next") { popUpTo("reader/{id}") { inclusive = true } }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = {},
                actions = {
                    val url = content?.article?.url
                    if (url != null) {
                        IconButton(onClick = { shareText(context, content!!.article.title, url) }) { Icon(Icons.Default.Share, "Share") }
                        IconButton(onClick = { openUrl(context, url) }) { Icon(Icons.Default.OpenInBrowser, "Open in browser") }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Mark unread") }, onClick = { menu = false; vm.markUnread(); nav.popBackStack() })
                            if (url != null) DropdownMenuItem(text = { Text("Copy link") }, onClick = { menu = false; copy(context, url) })
                            DropdownMenuItem(text = { Text("Text") }, onClick = { menu = false; showText = true })
                        }
                    }
                },
            )
        },
        bottomBar = {
            BottomAppBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { go(false) }) { Icon(Icons.Default.KeyboardArrowUp, "Newer") }
                    val starred = content?.article?.isStarred == true
                    IconButton(onClick = { vm.toggleStar() }) {
                        Icon(if (starred) Icons.Default.Star else Icons.Default.StarBorder, if (starred) "Unstar" else "Star", tint = if (starred) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.toggleFull() }, enabled = content?.article?.url != null) {
                        Icon(if (content?.showingFull == true) Icons.AutoMirrored.Filled.Notes else Icons.AutoMirrored.Outlined.Article, if (content?.showingFull == true) "Show feed text" else "Load full article",
                            tint = if (content?.showingFull == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { showIocs = true }) { Icon(Icons.Default.Fingerprint, "Indicators") }
                    IconButton(onClick = { go(true) }) { Icon(Icons.Default.KeyboardArrowDown, "Older") }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(2.dp)) { if (loadingFull) LinearProgressIndicator(Modifier.fillMaxWidth()) }
            val c = content
            val s = settings
            if (c != null && s != null) {
                val html = readerHtml(c, s)
                ArticleWebView(html, c.article.url, s.readerImages) { openUrl(context, it) }
            }
        }
    }

    if (showIocs) IocSheet(remember(content) { vm.iocs() }, onDismiss = { showIocs = false }, context)
    if (showText) settings?.let { TextDialog(it, context) { showText = false } }
}

@Composable
private fun readerHtml(c: ReaderContent, s: Settings): String {
    val cs = MaterialTheme.colorScheme
    val sig = LocalSignal.current
    val dark = LocalDark.current
    fun hex(color: Color) = String.format("#%06X", 0xFFFFFF and color.toArgb())
    return remember(c, s.fontSize, s.serif, cs, dark) {
        val a = c.article
        val kevIds = c.kev.map { it.cveId }.toSet()
        val chips = buildString {
            a.cves?.split(',')?.forEach { id ->
                val k = id in kevIds
                append("<a class=\"chip${if (k) " kev" else ""}\" href=\"https://nvd.nist.gov/vuln/detail/$id\">$id${if (k) " · KEV" else ""}</a>")
            }
        }
        val kevNotes = c.kev.joinToString("") { "<div class=kevn><b>${esc(it.cveId)}</b> ${esc(it.vendor)} ${esc(it.product)} — ${esc(it.name)} <span>(KEV since ${esc(it.dateAdded)})</span></div>" }
        val meta = listOfNotNull(c.feed?.title, a.author, Fmt.full(a.publishedAt)).joinToString(" · ") { esc(it) }
        val also = if (c.alsoOn.isNotEmpty()) "<div class=m>Also on ${esc(c.alsoOn.distinct().joinToString(", "))}</div>" else ""
        val font = if (s.serif) "Georgia, 'Noto Serif', serif" else "system-ui, -apple-system, Roboto, sans-serif"
        """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<style>
:root{color-scheme:${if (dark) "dark" else "light"}}
html,body{background:${hex(cs.background)}}
body{margin:0;padding:4px 20px 64px;font-family:$font;font-size:${s.fontSize}px;line-height:1.65;color:${hex(cs.onBackground)};overflow-wrap:anywhere;-webkit-text-size-adjust:100%}
a{color:${hex(cs.primary)}}
img,video{max-width:100%;height:auto;border-radius:8px}
figure{margin:1.2em 0}figcaption{font-size:.85em;color:${hex(cs.onSurfaceVariant)}}
pre{overflow-x:auto;background:${hex(cs.surfaceContainerHigh)};padding:12px;border-radius:8px;font-size:.82em;line-height:1.45}
code{font-family:ui-monospace,'Roboto Mono',monospace;background:${hex(cs.surfaceContainerHigh)};padding:1px 4px;border-radius:4px;font-size:.9em}
pre code{padding:0;background:none}
blockquote{margin:1em 0;padding-left:1em;border-left:3px solid ${hex(cs.outlineVariant)};color:${hex(cs.onSurfaceVariant)}}
table{border-collapse:collapse;display:block;overflow-x:auto;font-size:.9em}td,th{border:1px solid ${hex(cs.outlineVariant)};padding:4px 8px}
hr{border:0;border-top:1px solid ${hex(cs.outlineVariant)}}
h1.t{font-family:system-ui,Roboto,sans-serif;font-size:1.55em;line-height:1.28;margin:.3em 0 .4em}
.m{color:${hex(cs.onSurfaceVariant)};font-size:.82em;margin:.2em 0 1em;font-family:system-ui,Roboto,sans-serif}
.chips{margin:0 0 1em}
.chip{display:inline-block;font:600 12px/1 system-ui,Roboto,sans-serif;padding:7px 10px;margin:0 6px 6px 0;border-radius:16px;background:${hex(cs.secondaryContainer)};color:${hex(cs.onSecondaryContainer)};text-decoration:none}
.chip.kev{background:${hex(sig.kev)};color:${hex(sig.onKev)}}
.kevn{font:13px/1.45 system-ui,Roboto,sans-serif;border-left:3px solid ${hex(sig.kev)};padding:4px 10px;margin:0 0 8px}
.kevn span{color:${hex(cs.onSurfaceVariant)}}
</style></head><body>
<h1 class="t">${esc(a.title)}</h1><div class="m">$meta</div>$also
${if (chips.isNotEmpty()) "<div class=chips>$chips</div>" else ""}$kevNotes
${c.body}
</body></html>"""
    }
}

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ArticleWebView(html: String, baseUrl: String?, images: Boolean, onLink: (String) -> Unit) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(AColor.TRANSPARENT)
                settings.apply {
                    // Security-first reader: no scripts, no file or content access.
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    setSupportZoom(false)
                    builtInZoomControls = false
                    loadsImagesAutomatically = true
                    blockNetworkImage = !images
                    mediaPlaybackRequiresUserGesture = true
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        onLink(request.url.toString()); return true
                    }
                }
            }
        },
        update = { wv ->
            wv.settings.blockNetworkImage = !images
            if (wv.tag != html) {
                wv.tag = html
                wv.loadDataWithBaseURL(baseUrl, html, "text/html", "utf-8", null)
            }
        },
    )
}

private fun copy(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("Vigil", text))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IocSheet(iocs: List<Intel.Ioc>, onDismiss: () -> Unit, context: Context) {
    var defanged by remember { mutableStateOf(true) }
    fun fmt(v: String) = if (defanged) Intel.defang(v) else v
    ModalBottomSheet(onDismissRequest = onDismiss) {
        if (iocs.isEmpty()) {
            Text("No indicators found", Modifier.padding(24.dp).fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@ModalBottomSheet
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Defang", Modifier.weight(1f))
            Switch(defanged, { defanged = it })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            OutlinedButton(onClick = { copy(context, iocs.joinToString("\n") { fmt(it.value) }) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.ContentCopy, null); Text("  Copy all ${iocs.size}")
            }
        }
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            iocs.groupBy { it.type }.forEach { (type, list) ->
                item { Text(type.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp)) }
                items(list) { ioc ->
                    Text(
                        fmt(ioc.value), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().clickable { copy(context, fmt(ioc.value)) }.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TextDialog(s: Settings, context: Context, onDismiss: () -> Unit) {
    val prefs = (context.applicationContext as VigilApp).prefs
    val scope = rememberCoroutineScope()
    var size by remember { mutableFloatStateOf(s.fontSize.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Text") },
        text = {
            Column {
                Text("${size.toInt()} px", style = MaterialTheme.typography.labelLarge)
                Slider(size, { size = it }, valueRange = 13f..26f, steps = 12, onValueChangeFinished = { scope.launch { prefs.update { it.copy(fontSize = size.toInt()) } } })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Serif", Modifier.weight(1f))
                    Switch(s.serif, { v -> scope.launch { prefs.update { it.copy(serif = v) } } })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
