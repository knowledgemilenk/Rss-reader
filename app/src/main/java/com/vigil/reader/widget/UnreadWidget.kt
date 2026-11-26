package com.vigil.reader.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.vigil.reader.MainActivity
import com.vigil.reader.R
import com.vigil.reader.VigilApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class UnreadWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { render(context, manager, ids) } finally { pending.finish() }
        }
    }

    companion object {
        private val lines = intArrayOf(R.id.w_line1, R.id.w_line2, R.id.w_line3)

        suspend fun refresh(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(ComponentName(context, UnreadWidget::class.java))
            if (ids.isNotEmpty()) render(context, m, ids)
        }

        private suspend fun render(context: Context, m: AppWidgetManager, ids: IntArray) {
            val db = (context.applicationContext as VigilApp).db
            val count = db.articles().unreadCount()
            val titles = db.articles().latestUnreadTitles(3)
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            for (id in ids) {
                val v = RemoteViews(context.packageName, R.layout.widget_unread)
                v.setTextViewText(R.id.w_count, if (count > 9999) "9999+" else count.toString())
                lines.forEachIndexed { i, res ->
                    val t = titles.getOrNull(i)
                    v.setViewVisibility(res, if (t == null) View.GONE else View.VISIBLE)
                    v.setTextViewText(res, t ?: "")
                }
                v.setOnClickPendingIntent(R.id.w_root, open)
                m.updateAppWidget(id, v)
            }
        }
    }
}
