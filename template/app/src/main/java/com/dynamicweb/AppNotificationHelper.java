package com.dynamicweb;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import androidx.core.app.NotificationCompat;

public class AppNotificationHelper {
    public static final String CHANNEL_MEDIA = "media_playback_channel";
    public static final String CHANNEL_ALERTS = "web_alerts_channel";
    private static int alertCounter = 2000;

    public static void createChannels(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null) return;

            NotificationChannel mediaChannel = new NotificationChannel(
                    CHANNEL_MEDIA,
                    "נגן שמע",
                    NotificationManager.IMPORTANCE_LOW
            );
            mediaChannel.setDescription("פקדי ניגון שמע ברקע בחלונית ההתראות");
            mediaChannel.setShowBadge(false);
            manager.createNotificationChannel(mediaChannel);

            NotificationChannel alertsChannel = new NotificationChannel(
                    CHANNEL_ALERTS,
                    "התראות אפליקציה",
                    NotificationManager.IMPORTANCE_HIGH
            );
            alertsChannel.setDescription("התראות מהאתר והודעות חשובות");
            manager.createNotificationChannel(alertsChannel);
        }
    }

    public static void showWebNotification(Context context, String title, String body) {
        if (!BuildConfig.ENABLE_NOTIFICATIONS) return;
        createChannels(context);

        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_notif_audio)
                .setContentTitle(title != null && !title.isEmpty() ? title : context.getString(R.string.app_name))
                .setContentText(body != null ? body : "")
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body != null ? body : ""))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(alertCounter++, builder.build());
        }
    }
}
