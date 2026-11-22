package com.listenin.podcast.playback

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.listenin.podcast.ListenInApp
import com.listenin.podcast.MainActivity
import com.listenin.podcast.R

/**
 * Owns [PlaybackEngine] (and therefore the player) and publishes it as a
 * MediaSession. The service becomes a foreground service automatically when
 * playback starts, using the notification provider configured below.
 */
class PlaybackService : MediaSessionService() {
    private lateinit var engine: PlaybackEngine
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val app = application as ListenInApp
        engine = PlaybackEngine(
            this,
            app.database.episodeDao(),
            app.database.podcastDao(),
            app.settingsManager
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelName(R.string.notification_channel_name)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_stat_podcast)
        setMediaNotificationProvider(notificationProvider)

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, engine.player)
            .setSessionActivity(pendingIntent)
            .setCallback(SessionCallback())
            .setCustomLayout(listOf(
                CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15)
                    .setSessionCommand(SessionCommand(COMMAND_SKIP_BACK, Bundle.EMPTY))
                    .setDisplayName("Back")
                    .build(),
                CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_15)
                    .setSessionCommand(SessionCommand(COMMAND_SKIP_FORWARD, Bundle.EMPTY))
                    .setDisplayName("Forward")
                    .build()
            ))
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        if (::engine.isInitialized) {
            engine.release()
        }
        super.onDestroy()
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(COMMAND_PLAY_EPISODE, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_SKIP_FORWARD, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_SKIP_BACK, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                COMMAND_PLAY_EPISODE -> engine.playEpisodeById(args.getLong(EXTRA_EPISODE_ID, -1L))
                COMMAND_SKIP_FORWARD -> engine.skipForward()
                COMMAND_SKIP_BACK -> engine.skipBack()
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    companion object {
        const val COMMAND_PLAY_EPISODE = "com.listenin.podcast.playback.PLAY_EPISODE"
        const val COMMAND_SKIP_FORWARD = "com.listenin.podcast.playback.SKIP_FORWARD"
        const val COMMAND_SKIP_BACK = "com.listenin.podcast.playback.SKIP_BACK"
        const val EXTRA_EPISODE_ID = "com.listenin.podcast.playback.EXTRA_EPISODE_ID"

        /** Component name used by UI clients to build a SessionToken. */
        fun sessionComponent(context: android.content.Context) =
            ComponentName(context, PlaybackService::class.java)
    }
}
