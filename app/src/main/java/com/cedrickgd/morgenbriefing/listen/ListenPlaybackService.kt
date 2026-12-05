package com.cedrickgd.morgenbriefing.listen

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.cedrickgd.morgenbriefing.MorgenbriefingApp
import com.cedrickgd.morgenbriefing.R
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.BriefingStrings
import com.cedrickgd.morgenbriefing.i18n.ListenStrings
import com.cedrickgd.morgenbriefing.notify.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/**
 * Keeps "Zuhören" and "Briefing anhören" reading outside the app: a foreground service of type
 * mediaPlayback with a media session. While something is read or paused it shows the title with
 * play/pause (and previous/next for the briefing) in the notification shade and on the lock
 * screen, answers headset and Bluetooth media buttons, and holds the processor awake between two
 * sentences when the screen is off. It reads nothing itself: [ListenController] does, this
 * service mirrors its [ListenController.state] and hands the buttons back to it.
 *
 * Started by the controller whenever a reading begins ([ensure]); it stops itself when nothing
 * is loaded any more. No library: the platform's MediaSession and Notification.MediaStyle do it.
 */
class ListenPlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: ListenController? = null
    private var session: MediaSession? = null
    private var face: Face? = null
    private var foreground = false
    private var retired = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var wakeArmedAt = 0L

    private val sessionCallback = object : MediaSession.Callback() {
        override fun onPlay() {
            controller?.takeIf { it.state.value.paused }?.pauseOrResume()
        }

        override fun onPause() {
            controller?.takeIf { it.state.value.speaking }?.pauseOrResume()
        }

        override fun onSkipToNext() {
            controller?.next()
        }

        override fun onSkipToPrevious() {
            controller?.previous()
        }

        override fun onStop() {
            controller?.stop()
        }

        override fun onCustomAction(action: String, extras: Bundle?) {
            if (action == ACTION_STOP) controller?.stop()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        current = this
        // Without the app's reader there is nothing to mirror: onStartCommand ends the service.
        val app = application as? MorgenbriefingApp ?: return
        val listen = try {
            app.listen
        } catch (e: RuntimeException) {
            Log.w(TAG, "No reader to mirror", e)
            return
        }
        controller = listen
        session = try {
            MediaSession(this, TAG).apply {
                @Suppress("DEPRECATION") // Needed below Android 8; later versions always handle both.
                setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
                setCallback(sessionCallback)
                openApp()?.let(::setSessionActivity)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "No media session; the notification shows without lock screen controls", e)
            null
        }
        val appName = getString(R.string.app_name)
        val languages = app.container.settings.settings
            .map { it.language }
            .catch { Log.w(TAG, "Settings unavailable; labels in the phone's language", it) }
            .onStart { emit(AppLanguage.system()) }
        scope.launch {
            combine(listen.state, languages) { state, language -> Face.of(state, language, appName) }
                .distinctUntilChanged()
                .collect(::show)
        }
        scope.launch {
            listen.state.collect { state -> keepAwake(state.speaking) }
        }
        scope.launch {
            listen.state.map { it.speaking }.distinctUntilChanged().collect { speaking -> if (speaking) claimMediaButtons() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val listen = controller
        // Started with startForegroundService: going foreground comes first, whatever follows.
        enterForeground(notification(face ?: Face.of(listen?.state?.value ?: ListenState(), AppLanguage.system(), getString(R.string.app_name))))
        when (intent?.action) {
            ACTION_TOGGLE -> listen?.pauseOrResume()
            ACTION_NEXT -> listen?.next()
            ACTION_PREVIOUS -> listen?.previous()
            ACTION_STOP -> listen?.stop()
        }
        if (listen == null || !listen.state.value.active) retire()
        return START_NOT_STICKY
    }

    /** The app was swiped away: a reading goes on (as music would), a paused one is put away. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val listen = controller
        if (listen != null && !listen.state.value.speaking) listen.stop()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        retired = true
        scope.cancel()
        releaseWakeLock()
        leave()
        try {
            session?.release()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not release the media session", e)
        }
        session = null
        super.onDestroy()
    }

    /** Mirrors [next] into the session and the notification; nothing loaded ends the service. */
    private fun show(next: Face) {
        if (retired) return
        face = next
        if (!next.active) return retire()
        session?.let { session ->
            try {
                session.setMetadata(
                    MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, next.title)
                        .putString(MediaMetadata.METADATA_KEY_ARTIST, next.subtitle)
                        .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, next.title)
                        .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, next.subtitle)
                        .build(),
                )
                session.setPlaybackState(playbackState(next))
                if (!session.isActive) session.isActive = true
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not update the media session", e)
            }
        }
        val notification = notification(next)
        if (!foreground) return enterForeground(notification)
        try {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(Notifications.ID_LISTEN, notification)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not update the playback notification", e)
        }
    }

    private fun playbackState(face: Face): PlaybackState {
        val strings = ListenStrings.of(face.language)
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        if (face.briefing) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (face.hasNext) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        // Playing also while a voice is prepared: a button pressed then means "pause", and the
        // system only sends that to a session that says it plays.
        val state = if (face.speaking) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        return PlaybackState.Builder()
            .setActions(actions)
            // No position: a reading has no fixed length, so the system shows no seek bar.
            .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (face.speaking) 1f else 0f, SystemClock.elapsedRealtime())
            .addCustomAction(PlaybackState.CustomAction.Builder(ACTION_STOP, strings.stop, R.drawable.ic_listen_stop).build())
            .build()
    }

    private fun notification(face: Face): Notification {
        val listen = ListenStrings.of(face.language)
        val briefing = BriefingStrings.of(face.language)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, Notifications.CHANNEL_LISTEN)
        } else {
            @Suppress("DEPRECATION") // No channels below Android 8.
            Notification.Builder(this).setPriority(Notification.PRIORITY_LOW)
        }
        builder
            .setSmallIcon(R.drawable.ic_stat_sun)
            .setColor(ContextCompat.getColor(this, R.color.brand))
            .setContentTitle(face.title)
            .setContentText(face.subtitle)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOngoing(face.speaking)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setDeleteIntent(command(ACTION_STOP, 4))
        openApp()?.let(builder::setContentIntent)

        // Previous and next only for the briefing, around play/pause; the last button puts the reading away.
        if (face.briefing) builder.addAction(action(R.drawable.ic_listen_previous, briefing.previous, command(ACTION_PREVIOUS, 1)))
        builder.addAction(
            if (face.speaking) {
                action(R.drawable.ic_listen_pause, listen.pause, command(ACTION_TOGGLE, 2))
            } else {
                action(R.drawable.ic_listen_play, listen.resume, command(ACTION_TOGGLE, 2))
            },
        )
        if (face.hasNext) builder.addAction(action(R.drawable.ic_listen_next, briefing.next, command(ACTION_NEXT, 3)))
        builder.addAction(action(R.drawable.ic_listen_stop, listen.stop, command(ACTION_STOP, 4)))

        val style = Notification.MediaStyle()
        session?.let { style.setMediaSession(it.sessionToken) }
        // An article has play/pause and close; the briefing at least previous, play/pause and one more.
        if (face.briefing) style.setShowActionsInCompactView(0, 1, 2) else style.setShowActionsInCompactView(0, 1)
        builder.setStyle(style)
        return builder.build()
    }

    private fun action(icon: Int, label: String, intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(Icon.createWithResource(this, icon), label, intent).build()

    /** A button of the notification: comes back to [onStartCommand] with [action]. */
    private fun command(action: String, code: Int): PendingIntent {
        val intent = Intent(this, ListenPlaybackService::class.java).setAction(action)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(this, code, intent, flags)
        } else {
            PendingIntent.getService(this, code, intent, flags)
        }
    }

    /** Brings the app to the front as the launcher icon would (no page is forced). */
    private fun openApp(): PendingIntent? {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        return PendingIntent.getActivity(this, Notifications.ID_LISTEN, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun enterForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(Notifications.ID_LISTEN, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(Notifications.ID_LISTEN, notification)
            }
            foreground = true
            if (!retired) controller?.hosted = true
        } catch (e: RuntimeException) {
            // Not allowed right now (started from the background): the reading stays an in-app one.
            Log.w(TAG, "Could not run in the foreground", e)
            foreground = false
            retire()
        }
    }

    /** Nothing is loaded any more (or the service cannot do its job): out of the way. */
    private fun retire() {
        if (retired) return
        retired = true
        scope.cancel()
        releaseWakeLock()
        leave()
        try {
            session?.isActive = false
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not deactivate the media session", e)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        foreground = false
        stopSelf()
    }

    /** This instance no longer hosts the reading; a newer one keeps its claim. */
    private fun leave() {
        if (current === this) current = null
        if (current == null) controller?.hosted = false
    }

    /**
     * Between two sentences nothing plays, and with the screen off the phone may fall asleep
     * before the next one is queued: a partial wake lock while reading, let go at every pause.
     * It ends by itself after [WAKE_MS]; a reading renews it as it moves on.
     */
    private fun keepAwake(speaking: Boolean) {
        if (!speaking) return releaseWakeLock()
        val now = SystemClock.elapsedRealtime()
        if (wakeLock?.isHeld == true && now - wakeArmedAt < WAKE_RENEW_MS) return
        try {
            val lock = wakeLock ?: (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_TAG)
                .apply { setReferenceCounted(false) }
                .also { wakeLock = it }
            lock.acquire(WAKE_MS)
            wakeArmedAt = now
        } catch (e: RuntimeException) {
            Log.w(TAG, "No wake lock; the reading may stop with the screen off", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not release the wake lock", e)
        }
    }

    /**
     * Headset and Bluetooth buttons go to the session of the app that played audio last. The
     * phone's own voice plays in the speech engine's process, not in this one, so the buttons
     * would pass this session by. A quarter of a second of silence played here whenever a
     * reading starts makes this app the one that played last. Nothing is heard.
     */
    private fun claimMediaButtons() {
        val track = try {
            val samples = ShortArray(SILENCE_RATE / 4)
            AudioTrack.Builder()
                .setAudioAttributes(AudioFocus.attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SILENCE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
                .also {
                    it.write(samples, 0, samples.size)
                    it.play()
                }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not claim the media buttons", e)
            return
        }
        scope.launch {
            try {
                delay(SILENCE_HOLD_MS)
            } finally {
                try {
                    track.release()
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Could not release the silent track", e)
                }
            }
        }
    }

    /** What the session and the notification show; changes only when one of these does. */
    private data class Face(
        val active: Boolean,
        val speaking: Boolean,
        val title: String,
        val subtitle: String,
        val briefing: Boolean,
        val hasNext: Boolean,
        val language: AppLanguage,
    ) {
        companion object {
            fun of(state: ListenState, language: AppLanguage, appName: String): Face {
                val position = state.briefing
                val strings = BriefingStrings.of(language)
                return Face(
                    active = state.active,
                    speaking = state.speaking,
                    title = state.title?.takeIf { it.isNotBlank() } ?: appName,
                    subtitle = when {
                        position == null -> appName
                        position.story > 0 -> "${strings.name} · ${strings.storyOf(position.story, position.stories)}"
                        else -> strings.name
                    },
                    briefing = position != null,
                    hasNext = position?.hasNext == true,
                    language = language,
                )
            }
        }
    }

    companion object {
        private const val TAG = "ListenPlayback"
        private const val ACTION_TOGGLE = "com.cedrickgd.morgenbriefing.listen.TOGGLE"
        private const val ACTION_NEXT = "com.cedrickgd.morgenbriefing.listen.NEXT"
        private const val ACTION_PREVIOUS = "com.cedrickgd.morgenbriefing.listen.PREVIOUS"
        private const val ACTION_STOP = "com.cedrickgd.morgenbriefing.listen.STOP"
        private const val WAKE_TAG = "matuta:listen"
        private const val WAKE_MS = 10 * 60_000L
        private const val WAKE_RENEW_MS = 60_000L
        private const val SILENCE_RATE = 22_050
        private const val SILENCE_HOLD_MS = 600L

        /** The instance hosting the reading; null while none runs or the last one is on its way out. */
        @Volatile
        private var current: ListenPlaybackService? = null

        /**
         * Makes sure the service runs for a reading that is starting (main thread, the app in the
         * foreground or the service already running). A phone that refuses leaves the reading as
         * it was before this service: in the app only.
         */
        fun ensure(context: Context) {
            if (current != null) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, ListenPlaybackService::class.java))
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not start the playback service", e)
            }
        }
    }
}
