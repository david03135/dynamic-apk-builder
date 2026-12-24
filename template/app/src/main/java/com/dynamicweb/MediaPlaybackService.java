package com.dynamicweb;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.IBinder;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.media.app.NotificationCompat.MediaStyle;

public class MediaPlaybackService extends Service {
    public static final int NOTIF_ID = 1001;
    public static final String ACTION_UPDATE = "com.dynamicweb.ACTION_UPDATE";
    public static final String ACTION_PLAY = "com.dynamicweb.ACTION_PLAY";
    public static final String ACTION_PAUSE = "com.dynamicweb.ACTION_PAUSE";
    public static final String ACTION_REWIND = "com.dynamicweb.ACTION_REWIND";
    public static final String ACTION_FORWARD = "com.dynamicweb.ACTION_FORWARD";
    public static final String ACTION_STOP = "com.dynamicweb.ACTION_STOP";

    public static final String BROADCAST_MEDIA_CMD = "com.dynamicweb.MEDIA_CMD";
    public static final String EXTRA_CMD = "cmd";
    public static final String EXTRA_POS_MS = "posMs";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_ARTIST = "artist";
    public static final String EXTRA_IS_PLAYING = "isPlaying";
    public static final String EXTRA_DURATION_MS = "durationMs";

    private MediaSessionCompat mediaSession;
    private String currentTitle = "";
    private String currentArtist = "";
    private boolean isPlaying = false;
    private long currentPositionMs = 0L;
    private long currentDurationMs = -1L;

    private String lastNotifTitle = null;
    private String lastNotifArtist = null;
    private boolean lastNotifPlaying = false;
    private long lastNotifDurationMs = -2L;

    @Override
    public void onCreate() {
        super.onCreate();
        AppNotificationHelper.createChannels(this);

        mediaSession = new MediaSessionCompat(this, "DynamicWebMediaSession");
        mediaSession.setCallback(new MediaSessionCompat.Callback() {
            @Override
            public void onPlay() {
                sendCommandToWeb("play", 0);
                isPlaying = true;
                updateState(true);
            }

            @Override
            public void onPause() {
                sendCommandToWeb("pause", 0);
                isPlaying = false;
                updateState(true);
            }

            @Override
            public void onSeekTo(long pos) {
                currentPositionMs = Math.max(0L, pos);
                sendCommandToWeb("seek", currentPositionMs);
                updateState(false);
            }

            @Override
            public void onRewind() {
                currentPositionMs = Math.max(0L, currentPositionMs - 10000L);
                sendCommandToWeb("rewind", 10000L);
                updateState(false);
            }

            @Override
            public void onFastForward() {
                if (currentDurationMs > 0) {
                    currentPositionMs = Math.min(currentDurationMs, currentPositionMs + 10000L);
                } else {
                    currentPositionMs = currentPositionMs + 10000L;
                }
                sendCommandToWeb("forward", 10000L);
                updateState(false);
            }

            @Override
            public void onStop() {
                sendCommandToWeb("stop", 0);
                stopForeground(true);
                stopSelf();
            }
        });
        mediaSession.setActive(true);
        currentTitle = getString(R.string.app_name);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (action == null) action = ACTION_UPDATE;

        switch (action) {
            case ACTION_PLAY:
                sendCommandToWeb("play", 0);
                isPlaying = true;
                updateState(true);
                break;
            case ACTION_PAUSE:
                sendCommandToWeb("pause", 0);
                isPlaying = false;
                updateState(true);
                break;
            case ACTION_REWIND:
                currentPositionMs = Math.max(0L, currentPositionMs - 10000L);
                sendCommandToWeb("rewind", 10000L);
                updateState(false);
                break;
            case ACTION_FORWARD:
                if (currentDurationMs > 0) {
                    currentPositionMs = Math.min(currentDurationMs, currentPositionMs + 10000L);
                } else {
                    currentPositionMs = currentPositionMs + 10000L;
                }
                sendCommandToWeb("forward", 10000L);
                updateState(false);
                break;
            case ACTION_STOP:
                sendCommandToWeb("stop", 0);
                stopForeground(true);
                stopSelf();
                break;
            case ACTION_UPDATE:
            default:
                String title = intent.getStringExtra(EXTRA_TITLE);
                String artist = intent.getStringExtra(EXTRA_ARTIST);
                if (title != null && !title.isEmpty()) currentTitle = title;
                if (artist != null) currentArtist = artist;
                isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false);
                currentPositionMs = Math.max(0L, intent.getLongExtra(EXTRA_POS_MS, currentPositionMs));
                long dur = intent.getLongExtra(EXTRA_DURATION_MS, -1L);
                if (dur > 0) {
                    currentDurationMs = dur;
                }
                updateState(false);
                break;
        }
        return START_NOT_STICKY;
    }

    private void sendCommandToWeb(String cmd, long posMs) {
        Intent broadcast = new Intent(BROADCAST_MEDIA_CMD);
        broadcast.setPackage(getPackageName());
        broadcast.putExtra(EXTRA_CMD, cmd);
        broadcast.putExtra(EXTRA_POS_MS, posMs);
        sendBroadcast(broadcast);
    }

    private void updateState(boolean forceNotifRefresh) {
        int state = isPlaying ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED;
        long actions = PlaybackStateCompat.ACTION_PLAY
                | PlaybackStateCompat.ACTION_PAUSE
                | PlaybackStateCompat.ACTION_PLAY_PAUSE
                | PlaybackStateCompat.ACTION_STOP
                | PlaybackStateCompat.ACTION_REWIND
                | PlaybackStateCompat.ACTION_FAST_FORWARD;
        if (currentDurationMs > 0) {
            actions |= PlaybackStateCompat.ACTION_SEEK_TO;
        }

        mediaSession.setPlaybackState(new PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(state, currentPositionMs, isPlaying ? 1.0f : 0.0f)
                .build());

        boolean metaChanged = forceNotifRefresh
                || !currentTitle.equals(lastNotifTitle)
                || !currentArtist.equals(lastNotifArtist)
                || isPlaying != lastNotifPlaying
                || currentDurationMs != lastNotifDurationMs;

        if (metaChanged) {
            MediaMetadataCompat.Builder meta = new MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentArtist);
            if (currentDurationMs > 0) {
                meta.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, currentDurationMs);
            }
            mediaSession.setMetadata(meta.build());

            Notification notification = buildNotification();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, notification);
            }

            lastNotifTitle = currentTitle;
            lastNotifArtist = currentArtist;
            lastNotifPlaying = isPlaying;
            lastNotifDurationMs = currentDurationMs;
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 10, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        PendingIntent rewindIntent = PendingIntent.getService(
                this, 13,
                new Intent(this, MediaPlaybackService.class).setAction(ACTION_REWIND),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        PendingIntent toggleIntent = PendingIntent.getService(
                this, 11,
                new Intent(this, MediaPlaybackService.class).setAction(isPlaying ? ACTION_PAUSE : ACTION_PLAY),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        PendingIntent forwardIntent = PendingIntent.getService(
                this, 14,
                new Intent(this, MediaPlaybackService.class).setAction(ACTION_FORWARD),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        PendingIntent stopIntent = PendingIntent.getService(
                this, 12,
                new Intent(this, MediaPlaybackService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, AppNotificationHelper.CHANNEL_MEDIA)
                .setSmallIcon(R.drawable.ic_notif_audio)
                .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.mipmap.ic_launcher))
                .setContentTitle(currentTitle)
                .setContentText(currentArtist.isEmpty() ? getString(R.string.app_name) : currentArtist)
                .setContentIntent(contentIntent)
                .setOngoing(isPlaying)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(R.drawable.ic_notif_rewind, "10- שניות", rewindIntent)
                .addAction(
                        isPlaying ? R.drawable.ic_notif_pause : R.drawable.ic_notif_play,
                        isPlaying ? "השהה" : "נגן",
                        toggleIntent
                )
                .addAction(R.drawable.ic_notif_forward, "10+ שניות", forwardIntent)
                .addAction(R.drawable.ic_notif_stop, "עצור", stopIntent)
                .setStyle(new MediaStyle()
                        .setMediaSession(mediaSession.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));

        return builder.build();
    }

    @Override
    public void onDestroy() {
        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
