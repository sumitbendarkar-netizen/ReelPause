package app.reelpause;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

public class BloomWidget extends AppWidgetProvider {
  public static void refresh(Context c) {
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    int[] ids = m.getAppWidgetIds(new ComponentName(c, BloomWidget.class));
    if (ids.length == 0) return;
    Plan p = Store.load(c);
    long now = System.currentTimeMillis();
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
    String status =
        p.armed() && Store.connected(c)
            ? Store.duration(p.remaining(now)) + " left"
            : "Protection off";
    v.setTextViewText(
        R.id.summary,
        "ScrollBloom  ·  "
            + status
            + "\n"
            + p.stat(Plan.day(now), "focus") / 60000
            + " min focused today");
    v.setOnClickPendingIntent(
        R.id.wrap,
        PendingIntent.getActivity(c, 8, new Intent(c, Home.class), PendingIntent.FLAG_IMMUTABLE));
    m.updateAppWidget(ids, v);
  }

  @Override
  public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
    refresh(c);
  }
}
