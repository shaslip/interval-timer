package org.secuso.privacyfriendlyintervaltimer;

import android.app.Application;


import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import androidx.appcompat.app.AppCompatDelegate;


public class IntervalTimerApp extends Application {

    public static final String CHANNEL_ID = "intervaltimer.0";
    public static final String POPUP_CHANNEL_ID = "intervaltimer.phase_popup";

    public static void createNotificationChannels(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager notificationManager =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager != null) {
                // channels
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "Default", NotificationManager.IMPORTANCE_LOW);
                notificationManager.createNotificationChannel(channel);

                NotificationChannel popupChannel = new NotificationChannel(
                        POPUP_CHANNEL_ID, "Workout Phase Alerts", NotificationManager.IMPORTANCE_HIGH);
                popupChannel.setSound(null, null);
                popupChannel.enableVibration(false);
                notificationManager.createNotificationChannel(popupChannel);
            }
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setCompatVectorFromResourcesEnabled(true);
        createNotificationChannels(this);
    }

}
