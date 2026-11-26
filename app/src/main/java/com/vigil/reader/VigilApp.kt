package com.vigil.reader

import android.app.Application
import com.vigil.reader.data.AppDatabase
import com.vigil.reader.data.Prefs
import com.vigil.reader.data.Repository
import com.vigil.reader.sync.Notifier
import com.vigil.reader.sync.SyncEngine
import com.vigil.reader.sync.SyncWorker
import com.vigil.reader.data.ListFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

class VigilApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db by lazy { AppDatabase.build(this) }
    val prefs by lazy { Prefs(this) }
    val notifier by lazy { Notifier(this) }
    val engine by lazy { SyncEngine(this, db, prefs, notifier) }
    val repo by lazy { Repository(this, db, prefs) }

    /** Filter of the visible list, used by the reader for previous / next. */
    val currentFilter = MutableStateFlow(ListFilter())

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        appScope.launch {
            prefs.flow.distinctUntilChangedBy { listOf(it.baseIntervalMin, it.wifiOnly, it.chargingOnly) }
                .collect { SyncWorker.schedule(this@VigilApp, it) }
        }
    }
}
