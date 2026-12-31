package io.gitlab.marcosfariasdev.tyba.book

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import io.gitlab.marcosfariasdev.tyba.MainActivity
import io.gitlab.marcosfariasdev.tyba.R

internal const val BOOK_SPEECH_NOTIFICATION_ID = 633
internal const val SPEECH_REQUEST_ID = "speech-request-id"
internal const val SPEECH_RESUME = "book-speech-resume"
internal const val SPEECH_PAUSE = "book-speech-pause"
internal const val SPEECH_STOP = "book-speech-stop"

private const val SPEECH_CHANNEL = "book-speech"

internal class BookSpeechNotification(private val service: BookSpeechService) {
    private val manager = service.getSystemService(NotificationManager::class.java)
    private val session = MediaSession(service, SPEECH_CHANNEL)
    private val open = PendingIntent.getActivity(service, 0, Intent(service, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    init {
        manager.createNotificationChannel(NotificationChannel(SPEECH_CHANNEL, service.getString(R.string.book_speech_title), NotificationManager.IMPORTANCE_LOW))
        session.setSessionActivity(open)
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = service.resume()

            override fun onPause() = service.pause()

            override fun onStop() = service.end()

            override fun onCustomAction(action: String, extras: Bundle?) {
                if (action == SPEECH_STOP) onStop()
            }
        })
    }

    /** Not [named], the notification and its media session say only that a book is read aloud, not which. */
    fun build(request: SpeechRequest, named: Boolean, starting: Boolean, paused: Boolean): Notification {
        val aloud = service.getString(R.string.book_speech_title)
        val title = if (named) request.title else aloud
        val playPause = if (paused) SPEECH_RESUME else SPEECH_PAUSE
        val playPauseLabel = if (paused) R.string.book_speech_play else R.string.book_speech_pause
        val playPauseIcon = if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
        val stopLabel = service.getString(R.string.book_speech_stop)
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).build())
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP)
                .addCustomAction(SPEECH_STOP, stopLabel, R.drawable.ic_book_speech_stop)
                .setState(playbackState(starting, paused), PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (paused) 0f else 1f)
                .build(),
        )
        session.isActive = true
        return Notification.Builder(service, SPEECH_CHANNEL)
            .setSmallIcon(R.drawable.ic_book_speech)
            .setContentTitle(title)
            .setContentText(aloud.takeIf { named })
            .setContentIntent(open)
            .setDeleteIntent(command(request, SPEECH_STOP))
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setOngoing(!paused)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(action(request, playPause, playPauseIcon, service.getString(playPauseLabel)))
            .addAction(action(request, SPEECH_STOP, R.drawable.ic_book_speech_stop, stopLabel))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1))
            .build()
    }

    private fun playbackState(starting: Boolean, paused: Boolean): Int = when {
        paused -> PlaybackState.STATE_PAUSED
        starting -> PlaybackState.STATE_BUFFERING
        else -> PlaybackState.STATE_PLAYING
    }

    private fun action(request: SpeechRequest, action: String, icon: Int, label: String): Notification.Action = Notification.Action.Builder(Icon.createWithResource(service, icon), label, command(request, action)).build()

    private fun command(request: SpeechRequest, action: String): PendingIntent = PendingIntent.getService(
        service,
        0,
        Intent(service, BookSpeechService::class.java).setAction(action).setIdentifier(request.id).putExtra(SPEECH_REQUEST_ID, request.id),
        PendingIntent.FLAG_IMMUTABLE,
    )

    fun update(request: SpeechRequest, named: Boolean, paused: Boolean, starting: Boolean = false) {
        manager.notify(BOOK_SPEECH_NOTIFICATION_ID, build(request, named, starting, paused))
    }

    fun clear() {
        session.isActive = false
        manager.cancel(BOOK_SPEECH_NOTIFICATION_ID)
    }

    fun close() {
        session.release()
    }
}
