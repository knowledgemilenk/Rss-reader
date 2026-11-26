package com.vigil.reader.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.vigil.reader.VigilApp
import com.vigil.reader.widget.UnreadWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_READ = "com.vigil.reader.READ"
        const val ACTION_STAR = "com.vigil.reader.STAR"
        const val EXTRA_NOTIF = "notifId"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(Notifier.EXTRA_ARTICLE, -1)
        val notif = intent.getIntExtra(EXTRA_NOTIF, 0)
        if (id < 0) return
        val pending = goAsync()
        val db = (context.applicationContext as VigilApp).db
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_READ -> db.articles().setRead(listOf(id), true)
                    ACTION_STAR -> { db.articles().setStarred(id, true); db.articles().setRead(listOf(id), true) }
                }
                NotificationManagerCompat.from(context).cancel(notif)
                UnreadWidget.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }
}
