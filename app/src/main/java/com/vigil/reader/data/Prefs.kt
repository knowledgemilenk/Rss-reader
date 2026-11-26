package com.vigil.reader.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

data class Settings(
    val onboarded: Boolean = false,
    /** Minutes; 0 = manual only. */
    val baseIntervalMin: Int = 60,
    val adaptive: Boolean = true,
    val wifiOnly: Boolean = false,
    val chargingOnly: Boolean = false,
    val notifications: Boolean = true,
    val quietHours: Boolean = false,
    val quietFrom: Int = 22,
    val quietTo: Int = 7,
    /** 0 system, 1 light, 2 dark, 3 black. */
    val theme: Int = 0,
    val dynamicColor: Boolean = true,
    val compact: Boolean = false,
    val listImages: Boolean = true,
    val markReadOnScroll: Boolean = false,
    val hideDuplicates: Boolean = true,
    /** 0 = keep forever. */
    val retentionDays: Int = 30,
    val kev: Boolean = true,
    val fontSize: Int = 17,
    val serif: Boolean = false,
    val readerImages: Boolean = true,
    val lastSyncAt: Long = 0,
    val lastChecked: Int = 0,
    val lastNotModified: Int = 0,
    val lastNew: Int = 0,
    val lastErrors: Int = 0,
    val lastBytes: Long = 0,
    val lastDurationMs: Long = 0,
    val kevEtag: String = "",
    val kevFetchedAt: Long = 0,
    val cleanupAt: Long = 0,
)

class Prefs(private val context: Context) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val base = intPreferencesKey("base")
        val adaptive = booleanPreferencesKey("adaptive")
        val wifi = booleanPreferencesKey("wifi")
        val charging = booleanPreferencesKey("charging")
        val notif = booleanPreferencesKey("notif")
        val quiet = booleanPreferencesKey("quiet")
        val quietFrom = intPreferencesKey("quietFrom")
        val quietTo = intPreferencesKey("quietTo")
        val theme = intPreferencesKey("theme")
        val dynamic = booleanPreferencesKey("dynamic")
        val compact = booleanPreferencesKey("compact")
        val listImages = booleanPreferencesKey("listImages")
        val markScroll = booleanPreferencesKey("markScroll")
        val hideDup = booleanPreferencesKey("hideDup")
        val retention = intPreferencesKey("retention")
        val kev = booleanPreferencesKey("kev")
        val font = intPreferencesKey("font")
        val serif = booleanPreferencesKey("serif")
        val readerImages = booleanPreferencesKey("readerImages")
        val lastSyncAt = longPreferencesKey("lastSyncAt")
        val lastChecked = intPreferencesKey("lastChecked")
        val lastNotModified = intPreferencesKey("lastNotModified")
        val lastNew = intPreferencesKey("lastNew")
        val lastErrors = intPreferencesKey("lastErrors")
        val lastBytes = longPreferencesKey("lastBytes")
        val lastDuration = longPreferencesKey("lastDuration")
        val kevEtag = stringPreferencesKey("kevEtag")
        val kevAt = longPreferencesKey("kevAt")
        val cleanupAt = longPreferencesKey("cleanupAt")
    }

    val flow: Flow<Settings> = context.store.data.map { it.toSettings() }

    suspend fun current(): Settings = flow.first()

    private fun Preferences.toSettings(): Settings {
        val d = Settings()
        return Settings(
            onboarded = this[K.onboarded] ?: d.onboarded,
            baseIntervalMin = this[K.base] ?: d.baseIntervalMin,
            adaptive = this[K.adaptive] ?: d.adaptive,
            wifiOnly = this[K.wifi] ?: d.wifiOnly,
            chargingOnly = this[K.charging] ?: d.chargingOnly,
            notifications = this[K.notif] ?: d.notifications,
            quietHours = this[K.quiet] ?: d.quietHours,
            quietFrom = this[K.quietFrom] ?: d.quietFrom,
            quietTo = this[K.quietTo] ?: d.quietTo,
            theme = this[K.theme] ?: d.theme,
            dynamicColor = this[K.dynamic] ?: d.dynamicColor,
            compact = this[K.compact] ?: d.compact,
            listImages = this[K.listImages] ?: d.listImages,
            markReadOnScroll = this[K.markScroll] ?: d.markReadOnScroll,
            hideDuplicates = this[K.hideDup] ?: d.hideDuplicates,
            retentionDays = this[K.retention] ?: d.retentionDays,
            kev = this[K.kev] ?: d.kev,
            fontSize = this[K.font] ?: d.fontSize,
            serif = this[K.serif] ?: d.serif,
            readerImages = this[K.readerImages] ?: d.readerImages,
            lastSyncAt = this[K.lastSyncAt] ?: 0,
            lastChecked = this[K.lastChecked] ?: 0,
            lastNotModified = this[K.lastNotModified] ?: 0,
            lastNew = this[K.lastNew] ?: 0,
            lastErrors = this[K.lastErrors] ?: 0,
            lastBytes = this[K.lastBytes] ?: 0,
            lastDurationMs = this[K.lastDuration] ?: 0,
            kevEtag = this[K.kevEtag] ?: "",
            kevFetchedAt = this[K.kevAt] ?: 0,
            cleanupAt = this[K.cleanupAt] ?: 0,
        )
    }

    suspend fun update(block: (Settings) -> Settings) {
        context.store.edit { p ->
            val s = block(p.toSettings())
            p[K.onboarded] = s.onboarded
            p[K.base] = s.baseIntervalMin
            p[K.adaptive] = s.adaptive
            p[K.wifi] = s.wifiOnly
            p[K.charging] = s.chargingOnly
            p[K.notif] = s.notifications
            p[K.quiet] = s.quietHours
            p[K.quietFrom] = s.quietFrom
            p[K.quietTo] = s.quietTo
            p[K.theme] = s.theme
            p[K.dynamic] = s.dynamicColor
            p[K.compact] = s.compact
            p[K.listImages] = s.listImages
            p[K.markScroll] = s.markReadOnScroll
            p[K.hideDup] = s.hideDuplicates
            p[K.retention] = s.retentionDays
            p[K.kev] = s.kev
            p[K.font] = s.fontSize
            p[K.serif] = s.serif
            p[K.readerImages] = s.readerImages
            p[K.lastSyncAt] = s.lastSyncAt
            p[K.lastChecked] = s.lastChecked
            p[K.lastNotModified] = s.lastNotModified
            p[K.lastNew] = s.lastNew
            p[K.lastErrors] = s.lastErrors
            p[K.lastBytes] = s.lastBytes
            p[K.lastDuration] = s.lastDurationMs
            p[K.kevEtag] = s.kevEtag
            p[K.kevAt] = s.kevFetchedAt
            p[K.cleanupAt] = s.cleanupAt
        }
    }
}
