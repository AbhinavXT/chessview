package com.abhinavxt.chessview.data.learn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.abhinavxt.chessview.MainActivity
import com.abhinavxt.chessview.R
import com.abhinavxt.chessview.data.database.GameEntity
import com.abhinavxt.chessview.data.insights.outcomeOf

/** Posts the "Focus results" notification; silently does nothing when notifications are not allowed. */
class FocusNotifier(private val context: Context) {
    @android.annotation.SuppressLint("MissingPermission") // areNotificationsEnabled() is checked below
    fun notify(game: GameEntity, owner: String, verdicts: List<ActiveVerdict>, learned: List<LessonId>) {
        val white = game.whiteUsername.equals(owner, true)
        val opponent = if (white) game.blackUsername else game.whiteUsername
        val note = focusNote(opponent, verdicts, outcomeOf(if (white) game.whiteResult else game.blackResult), learned) ?: return
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Focus results", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_URL, game.url).apply { note.ply?.let { putExtra(EXTRA_PLY, it) } }
        val pi = PendingIntent.getActivity(context, game.id.toInt(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(NOTE_BASE + game.id.toInt(), NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_sync).setContentTitle(note.title).setContentText(note.text.lines().first()).setStyle(NotificationCompat.BigTextStyle().bigText(note.text))
            .setContentIntent(pi).setAutoCancel(true).build())
    }

    companion object {
        const val CHANNEL = "focus_results"
        const val EXTRA_URL = "game_url"
        const val EXTRA_PLY = "ply"
        private const val NOTE_BASE = 1000
    }
}
