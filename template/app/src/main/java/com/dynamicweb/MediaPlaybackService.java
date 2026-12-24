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
    public static final String ACTION_STOP = "com.dynamicweb.ACTION_STOP";
    public static final String BROADCAST_MEDIA_CMD = "com.dynamicweb.MEDIA_CMD";
    public static final String EXTRA_CMD = "cmd";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_ARTIST = "artist";
    public static final String EXTRA_IS_PLAYING = "isPlaying";

    private MediaSessionCompat mediaSession;
    private String currentTitle = "";
    private String currentArtist = "";
    private boolean isPlaying = false;

    @Override
    public void onCreate() {
        super.onCreate();
        AppNotificationHelper.createChannels(this);

        mediaSession = new MediaSessionCompat(this, "DynamicWebMediaSession");
        mediaSession.setCallback(new MediaSessionCompat.Callback() {
            @Override
            public void onPlay() {
                sendCommandToWeb("play");
                isPlaying = true;
                updateNotificationAndState();
            }

            @Override
            public void onPause() {
                sendCommandToWeb("pause");
                isPlaying = false;
                updateNotificationAndState();
            }

            @Override
            public void onStop() {
                sendCommandToWeb("stop");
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
                sendCommandToWeb("play");
                isPlaying = true;
                updateNotificationAndState();
                break;
            case ACTION_PAUSE:
                sendCommandToWeb("pause");
                isPlaying = false;
                updateNotificationAndState();
                break;
            case ACTION_STOP:
                sendCommandToWeb("stop");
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
                updateNotificationAndState();
                break;
        }
        return START_NOT_STICKY;
    }

    private void sendCommandToWeb(String cmd) {
        Intent broadcast = new Intent(BROADCAST_MEDIA_CMD);
        broadcast.setPackage(getPackageName());
        broadcast.putExtra(EXTRA_CMD, cmd);
        sendBroadcast(broadcast);
    }

    private void updateNotificationAndState() {
        long state = isPlaying ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED;
        mediaSession.setPlaybackState(new PlaybackStateCompat.Builder()
                .setActions(
                        PlaybackStateCompat.ACTION_PLAY |
                        PlaybackStateCompat.ACTION_PAUSE |
                        PlaybackStateCompat.ACTION_PLAY_PAUSE |
                        PlaybackStateCompat.ACTION_STOP
                )
                .setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f)
                .build());

        mediaSession.setMetadata(new MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentArtist)
                .build());

        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, notification);
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 10, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        PendingIntent toggleIntent = PendingIntent.getService(
                this, 11,
                new Intent(this, MediaPlaybackService.class).setAction(isPlaying ? ACTION_PAUSE : ACTION_PLAY),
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
                .addAction(
                        isPlaying ? R.drawable.ic_notif_pause : R.drawable.ic_notif_play,
                        isPlaying ? "השהה" : "נגן",
                        toggleIntent
                )
                .addAction(R.drawable.ic_notif_stop, "עצור", stopIntent)
                .setStyle(new MediaStyle()
                        .setMediaSession(mediaSession.getSessionToken())
                        .setShowActionsInCompactView(0, 1));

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
