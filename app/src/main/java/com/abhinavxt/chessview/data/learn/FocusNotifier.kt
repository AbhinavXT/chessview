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

    /** "Break reminder" after [losses] straight losses; tapping it opens Stats. */
    @android.annotation.SuppressLint("MissingPermission") // areNotificationsEnabled() is checked below
    fun stopLoss(losses: Int): Boolean {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return false
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(BREAK_CHANNEL, "Break reminder", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(EXTRA_STATS, true)
        val pi = PendingIntent.getActivity(context, BREAK_ID, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(BREAK_ID, NotificationCompat.Builder(context, BREAK_CHANNEL)
            .setSmallIcon(R.drawable.ic_sync).setContentTitle("$losses losses in a row")
            .setContentText("Take a 15-minute break before the next game.").setContentIntent(pi).setAutoCancel(true).build())
        return true
    }

    companion object {
        const val BREAK_CHANNEL = "break_reminder"
        const val EXTRA_STATS = "open_stats"
        private const val BREAK_ID = 2000
        const val CHANNEL = "focus_results"
        const val EXTRA_URL = "game_url"
        const val EXTRA_PLY = "ply"
        private const val NOTE_BASE = 1000
    }
}
