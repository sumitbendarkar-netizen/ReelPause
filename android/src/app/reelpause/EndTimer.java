package app.reelpause;

import android.app.*;
import android.content.*;

public final class EndTimer extends BroadcastReceiver {
  static void schedule(Context c, long end) {
    PendingIntent op =
        PendingIntent.getBroadcast(
            c,
            2,
            new Intent(c, EndTimer.class),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, op);
  }

  @Override
  public void onReceive(Context context, Intent intent) {
    Plan p = Store.load(context);
    if (!p.finish(System.currentTimeMillis())) return;
    Store.save();
    BloomWidget.refresh(context);
    NotificationManager manager = context.getSystemService(NotificationManager.class);
    if (!manager.areNotificationsEnabled()) return;
    manager.createNotificationChannel(
        new NotificationChannel(
            "timers", "Finished timers", NotificationManager.IMPORTANCE_DEFAULT));
    PendingIntent link =
        PendingIntent.getActivity(
            context, 4, new Intent(context, Home.class), PendingIntent.FLAG_IMMUTABLE);
    try {
      manager.notify(
          12,
          new Notification.Builder(context, "timers")
              .setContentTitle(p.str("finished"))
              .setContentText("Open your focus garden")
              .setSmallIcon(R.drawable.mark)
              .setContentIntent(link)
              .setAutoCancel(true)
              .build());
    } catch (SecurityException ignored) {
    }
  }
}
