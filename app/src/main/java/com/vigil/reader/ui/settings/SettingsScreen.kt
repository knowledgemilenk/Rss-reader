package com.vigil.reader.ui.settings

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import com.vigil.reader.BuildConfig
import com.vigil.reader.VigilApp
import com.vigil.reader.data.Settings
import com.vigil.reader.sync.Adaptive
import com.vigil.reader.sync.SyncEngine
import com.vigil.reader.sync.SyncWorker
import com.vigil.reader.ui.ChoiceRow
import com.vigil.reader.ui.Fmt
import com.vigil.reader.ui.SectionHeader
import com.vigil.reader.ui.SettingRow
import com.vigil.reader.ui.SwitchRow
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(nav: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as VigilApp
    val scope = rememberCoroutineScope()
    val settings by app.prefs.flow.collectAsState(initial = null)
    val s = settings ?: return
    val feedCount by app.db.feeds().observeCount().collectAsState(initial = 0)
    var checksPerHour by remember { mutableStateOf(0.0) }
    LaunchedEffect(s.baseIntervalMin, s.adaptive, feedCount) {
        checksPerHour = Adaptive.checksPerHour(s.baseIntervalMin, s.adaptive, app.db.feeds().scheduleInputs())
    }
    fun set(block: (Settings) -> Settings) = scope.launch { app.prefs.update(block) }
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val importOpml = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { app.repo.importOpml(uri) }
                .onSuccess { toast("${it.added} sources imported"); SyncWorker.refreshNow(app) }
                .onFailure { toast("Not a valid OPML file") }
        }
    }
    val exportOpml = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-opml")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { runCatching { app.repo.exportOpml(uri) }.onSuccess { toast("Exported") }.onFailure { toast("Export failed") } }
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { runCatching { app.repo.backup(uri) }.onSuccess { toast("Backup saved") }.onFailure { toast("Backup failed") } }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { app.repo.restore(uri) }.onSuccess { toast("$it sources restored"); SyncWorker.refreshNow(app) }.onFailure { toast("Not a Vigil backup") }
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Settings") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                SectionHeader("Sync")
                ChoiceRow(
                    "Check frequency",
                    listOf(0 to "Manual only", 15 to "Every 15 minutes", 30 to "Every 30 minutes", 60 to "Every hour", 120 to "Every 2 hours",
                        180 to "Every 3 hours", 360 to "Every 6 hours", 720 to "Every 12 hours", 1440 to "Once a day"),
                    s.baseIntervalMin,
                ) { v -> set { it.copy(baseIntervalMin = v) } }
                SwitchRow("Adaptive frequency", s.adaptive, "Sources are checked as often as they actually post") { v -> set { it.copy(adaptive = v) } }
                SwitchRow("Wi-Fi only", s.wifiOnly) { v -> set { it.copy(wifiOnly = v) } }
                SwitchRow("Only while charging", s.chargingOnly) { v -> set { it.copy(chargingOnly = v) } }

                val perCheck = if (s.lastChecked > 0) s.lastBytes / s.lastChecked else 3_000L
                val daily = (checksPerHour * 24 * perCheck).toLong()
                val base = if (s.baseIntervalMin > 0) s.baseIntervalMin else 60
                val perRun = checksPerHour * base / 60.0
                // Measured throughput of one run, or a conservative 6 checks/s, within the run time budget.
                val rate = if (s.lastChecked > 0 && s.lastDurationMs > 0) s.lastChecked * 1000.0 / s.lastDurationMs else 6.0
                val capacity = rate * SyncEngine.TIME_BUDGET_MS / 1000.0
                val overloaded = s.baseIntervalMin > 0 && perRun > capacity
                SettingRow(
                    "Load",
                    "$feedCount sources · ~${checksPerHour.toInt()} checks/hour · ~${Fmt.bytes(daily)}/day" +
                        if (overloaded) "\nMore than one run can handle — remaining checks roll over to the next run" else "",
                    subtitleColor = if (overloaded) MaterialTheme.colorScheme.error else null,
                )
                if (s.lastSyncAt > 0) SettingRow(
                    "Last sync " + Fmt.ago(s.lastSyncAt),
                    "${s.lastChecked} checked · ${s.lastNotModified} unchanged · ${s.lastNew} new · ${s.lastErrors} failed · ${Fmt.bytes(s.lastBytes)} · ${s.lastDurationMs / 1000}s",
                )
            }
            item {
                SectionHeader("Notifications")
                SwitchRow("New articles", s.notifications) { v ->
                    if (v && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    set { it.copy(notifications = v) }
                }
                SwitchRow("Quiet hours", s.quietHours, if (s.quietHours) "%02d:00 – %02d:00, delivered silently".format(s.quietFrom, s.quietTo) else null, enabled = s.notifications) { v -> set { it.copy(quietHours = v) } }
                if (s.quietHours) {
                    val hours = (0..23).map { it to "%02d:00".format(it) }
                    ChoiceRow("From", hours, s.quietFrom) { v -> set { it.copy(quietFrom = v) } }
                    ChoiceRow("To", hours, s.quietTo) { v -> set { it.copy(quietTo = v) } }
                }
                SettingRow("Watchlist & mute", onClick = { nav.navigate("watch") })
            }
            item {
                SectionHeader("Security")
                SwitchRow("CISA KEV badges", s.kev, "Flag CVEs that are known to be exploited") { v ->
                    set { it.copy(kev = v) }
                    if (v) app.appScope.launch { app.engine.refreshKev(null) }
                }
            }
            item {
                SectionHeader("Appearance")
                ChoiceRow("Theme", listOf(0 to "System", 1 to "Light", 2 to "Dark", 3 to "Black"), s.theme) { v -> set { it.copy(theme = v) } }
                if (Build.VERSION.SDK_INT >= 31) SwitchRow("Wallpaper colors", s.dynamicColor) { v -> set { it.copy(dynamicColor = v) } }
                SwitchRow("Compact list", s.compact) { v -> set { it.copy(compact = v) } }
                SwitchRow("Thumbnails", s.listImages) { v -> set { it.copy(listImages = v) } }
            }
            item {
                SectionHeader("Reading")
                ChoiceRow("Text size", (13..26).map { it to "$it px" }, s.fontSize) { v -> set { it.copy(fontSize = v) } }
                SwitchRow("Serif font", s.serif) { v -> set { it.copy(serif = v) } }
                SwitchRow("Images in articles", s.readerImages) { v -> set { it.copy(readerImages = v) } }
                SwitchRow("Mark read while scrolling", s.markReadOnScroll) { v -> set { it.copy(markReadOnScroll = v) } }
                SwitchRow("Collapse duplicate stories", s.hideDuplicates) { v -> set { it.copy(hideDuplicates = v) } }
            }
            item {
                SectionHeader("Storage")
                ChoiceRow("Keep read articles", listOf(7 to "1 week", 30 to "1 month", 90 to "3 months", 365 to "1 year", 0 to "Forever"), s.retentionDays) { v ->
                    set { it.copy(retentionDays = v, cleanupAt = 0) }
                }
                SettingRow("Mark older than a week as read", onClick = {
                    scope.launch {
                        val n = app.db.articles().markOlderRead(LocalDate.now().minusDays(7).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
                        toast("$n marked read")
                    }
                })
            }
            item {
                SectionHeader("Data")
                SettingRow("Import OPML", onClick = { importOpml.launch(arrayOf("*/*")) })
                SettingRow("Export OPML", onClick = { exportOpml.launch("vigil-subscriptions.opml") })
                SettingRow("Back up", "Sources, folders, watchlist and starred articles", onClick = { backup.launch("vigil-backup-${LocalDate.now()}.json") })
                SettingRow("Restore", onClick = { restore.launch(arrayOf("application/json", "*/*")) })
                SettingRow("Vigil ${BuildConfig.VERSION_NAME}")
            }
        }
    }
}
