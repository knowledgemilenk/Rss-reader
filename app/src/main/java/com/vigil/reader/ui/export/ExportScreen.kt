package com.vigil.reader.ui.export

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.vigil.reader.VigilApp
import com.vigil.reader.data.ExportFormat
import com.vigil.reader.data.ListFilter
import com.vigil.reader.data.Mode
import com.vigil.reader.data.Queries
import com.vigil.reader.ui.Fmt
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportScreen(nav: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as VigilApp
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    fun startOf(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()

    var preset by remember { mutableIntStateOf(7) }
    var from by remember { mutableLongStateOf(startOf(today.minusDays(6))) }
    var to by remember { mutableLongStateOf(startOf(today.plusDays(1))) }
    var mode by remember { mutableStateOf(Mode.ALL) }
    var format by remember { mutableStateOf(ExportFormat.MARKDOWN) }
    var count by remember { mutableIntStateOf(0) }
    var picker by remember { mutableStateOf(false) }

    val filter = ListFilter(mode = mode, from = from, to = to)
    LaunchedEffect(filter) { count = app.db.articles().count(Queries.count(filter, true)) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri ->
        if (uri != null) scope.launch {
            val n = runCatching { app.repo.exportArticles(uri, filter, format) }.getOrNull()
            Toast.makeText(context, if (n != null) "$n articles exported" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Export") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Dates", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "Today", 7 to "7 days", 30 to "30 days").forEach { (d, l) ->
                    FilterChip(preset == d, onClick = { preset = d; from = startOf(today.minusDays(d - 1L)); to = startOf(today.plusDays(1)) }, label = { Text(l) })
                }
                FilterChip(preset == 0, onClick = { picker = true }, label = { Text(if (preset == 0) "${Fmt.short(from)} – ${Fmt.short(to - 1)}" else "Custom") })
            }
            Text("Articles", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Mode.ALL to "All", Mode.UNREAD to "Unread", Mode.STARRED to "Starred", Mode.WATCH to "Watchlist", Mode.CVE to "CVE").forEach { (m, l) ->
                    FilterChip(mode == m, onClick = { mode = m }, label = { Text(l) })
                }
            }
            Text("Format", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val all = ExportFormat.entries
                all.forEachIndexed { i, f ->
                    SegmentedButton(selected = format == f, onClick = { format = f }, shape = SegmentedButtonDefaults.itemShape(i, all.size)) {
                        Text(if (f == ExportFormat.MARKDOWN) "MD" else f.name)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("$count articles", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Button(
                enabled = count > 0, modifier = Modifier.fillMaxWidth().height(52.dp),
                onClick = {
                    val name = "vigil_${Instant.ofEpochMilli(from).atZone(zone).toLocalDate()}_${Instant.ofEpochMilli(to - 1).atZone(zone).toLocalDate()}.${format.ext}"
                    launcher.launch(name)
                },
            ) { Text("Export") }
        }
    }

    if (picker) {
        val state = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { picker = false },
            confirmButton = {
                TextButton(enabled = state.selectedStartDateMillis != null, onClick = {
                    val a = Instant.ofEpochMilli(state.selectedStartDateMillis!!).atZone(ZoneOffset.UTC).toLocalDate()
                    val b = Instant.ofEpochMilli(state.selectedEndDateMillis ?: state.selectedStartDateMillis!!).atZone(ZoneOffset.UTC).toLocalDate()
                    from = startOf(a); to = startOf(b.plusDays(1)); preset = 0; picker = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { picker = false }) { Text("Cancel") } },
        ) { DateRangePicker(state, Modifier.weight(1f), title = null) }
    }
}
