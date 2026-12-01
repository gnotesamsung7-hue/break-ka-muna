package ph.markdave.breakkamuna;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/** Fires when a break is due, even if the app is closed. */
public class BreakAlarm extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
                c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        MainActivity.makeChannel(c);
        String body = c.getSharedPreferences("alarm", Context.MODE_PRIVATE)
                .getString("body", "Stand up, stretch, and breathe slowly.");
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, MainActivity.CHANNEL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("Break ka muna! Time for a break")
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .build();
        c.getSystemService(NotificationManager.class).notify(1, n);
    }
}
