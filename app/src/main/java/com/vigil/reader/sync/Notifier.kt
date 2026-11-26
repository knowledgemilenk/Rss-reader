package com.vigil.reader.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.vigil.reader.MainActivity
import com.vigil.reader.R
import com.vigil.reader.data.Settings
import java.util.Calendar

class Notifier(private val context: Context) {
    companion object {
        const val CH_NEW = "new"
        const val CH_WATCH = "watch"
        const val GROUP = "vigil.new"
        const val EXTRA_ARTICLE = "articleId"
        const val EXTRA_FEED = "feedId"
        private const val SUMMARY_ID = 1
        private const val MAX_FEED_NOTIFS = 8
        private const val MAX_WATCH_NOTIFS = 10
    }

    fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_NEW, "New articles", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_WATCH, "Watchlist alerts", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun allowed(): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun quiet(s: Settings): Boolean {
        if (!s.quietHours) return false
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (s.quietFrom <= s.quietTo) h in s.quietFrom until s.quietTo else h >= s.quietFrom || h < s.quietTo
    }

    private fun openIntent(articleId: Long?, feedId: Long?, code: Int): PendingIntent {
        val i = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            articleId?.let { putExtra(EXTRA_ARTICLE, it) }
            feedId?.let { putExtra(EXTRA_FEED, it) }
        }
        return PendingIntent.getActivity(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(action: String, articleId: Long, notifId: Int): PendingIntent {
        val i = Intent(context, ActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_ARTICLE, articleId)
            putExtra(ActionReceiver.EXTRA_NOTIF, notifId)
        }
        return PendingIntent.getBroadcast(context, (action.hashCode() * 31 + notifId), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @Suppress("MissingPermission")
    fun notifyNew(items: List<NewArticle>, s: Settings) {
        if (!s.notifications || !allowed()) return
        val nm = NotificationManagerCompat.from(context)
        val silent = quiet(s)

        val watch = items.filter { it.watch || it.kev }
        watch.take(MAX_WATCH_NOTIFS).forEach { a ->
            val id = 100_000 + (a.id % 900_000).toInt()
            val n = NotificationCompat.Builder(context, CH_WATCH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(a.title)
                .setContentText(if (a.kev) "KEV · ${a.feedTitle}" else a.feedTitle)
                .setStyle(NotificationCompat.BigTextStyle().bigText(a.title))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setSilent(silent)
                .setContentIntent(openIntent(a.id, null, id))
                .addAction(0, "Mark read", action(ActionReceiver.ACTION_READ, a.id, id))
                .addAction(0, "Star", action(ActionReceiver.ACTION_STAR, a.id, id))
                .build()
            nm.notify(id, n)
        }

        val rest = items.filterNot { it.watch || it.kev }
        if (rest.isEmpty()) return
        val byFeed = rest.groupBy { it.feedId }
        byFeed.entries.sortedByDescending { it.value.size }.take(MAX_FEED_NOTIFS).forEach { (feedId, list) ->
            val id = 10_000 + (feedId % 90_000).toInt()
            val b = NotificationCompat.Builder(context, CH_NEW)
                .setSmallIcon(R.drawable.ic_stat)
                .setGroup(GROUP)
                .setAutoCancel(true)
                .setSilent(silent)
                .setOnlyAlertOnce(true)
            if (list.size == 1) {
                val a = list[0]
                b.setContentTitle(a.title).setContentText(a.feedTitle)
                    .setContentIntent(openIntent(a.id, null, id))
                    .addAction(0, "Mark read", action(ActionReceiver.ACTION_READ, a.id, id))
                    .addAction(0, "Star", action(ActionReceiver.ACTION_STAR, a.id, id))
            } else {
                val style = NotificationCompat.InboxStyle().setBigContentTitle(list[0].feedTitle)
                list.take(6).forEach { style.addLine(it.title) }
                if (list.size > 6) style.setSummaryText("+${list.size - 6}")
                b.setContentTitle(list[0].feedTitle).setContentText("${list.size} new").setNumber(list.size)
                    .setStyle(style).setContentIntent(openIntent(null, feedId, id))
            }
            nm.notify(id, b.build())
        }
        val summary = NotificationCompat.Builder(context, CH_NEW)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("${rest.size} new articles")
            .setContentText("${byFeed.size} sources")
            .setStyle(NotificationCompat.InboxStyle().also { st -> rest.take(6).forEach { st.addLine("${it.feedTitle}: ${it.title}") } })
            .setGroup(GROUP).setGroupSummary(true)
            .setAutoCancel(true).setSilent(silent)
            .setContentIntent(openIntent(null, null, SUMMARY_ID))
            .build()
        nm.notify(SUMMARY_ID, summary)
    }
}
