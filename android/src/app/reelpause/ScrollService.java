package app.reelpause;

import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.accessibility.AccessibilityEvent;
import java.io.*;
import java.util.*;
import org.json.*;

public final class ScrollService extends AccessibilityService {
  Plan p;
  Personal model;
  double threshold;
  int app = -1;
  long last, swiped, notified, gateAt, flushed;
  final ArrayDeque<Long> recent = new ArrayDeque<>();
  final Handler clock = new Handler(Looper.getMainLooper());
  NotificationManager manager;
  final Runnable pulse =
      new Runnable() {
        public void run() {
          if (app < 0) return;
          long now = System.currentTimeMillis();
          if (!getSystemService(PowerManager.class).isInteractive()
              || getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            leave(now);
            return;
          }
          update(now, false);
          if (app >= 0) clock.postDelayed(this, 1000);
        }
      };

  @Override
  protected void onServiceConnected() {
    p = Store.load(this);
    manager = getSystemService(NotificationManager.class);
    manager.createNotificationChannel(
        new NotificationChannel("breaks", "Break reminders", NotificationManager.IMPORTANCE_HIGH));
    try (InputStream stream = getAssets().open("model.json")) {
      JSONObject obj = new JSONObject(new Scanner(stream, "UTF-8").useDelimiter("\\A").next());
      double[] weights = new double[6];
      for (int i = 0; i < 6; i++) weights[i] = obj.getJSONArray("weights").getDouble(i);
      model = new Personal(p, weights, obj.getDouble("bias"));
      threshold = obj.getDouble("threshold");
    } catch (Exception error) {
      disableSelf();
    }
  }

  public void onInterrupt() {
    leave(System.currentTimeMillis());
  }

  @Override
  public void onDestroy() {
    leave(System.currentTimeMillis());
    super.onDestroy();
  }

  void charge(long now) {
    if (app >= 0 && p.target(app)) {
      long delta = Math.max(0, Math.min(now - last, 2500));
      if (Plan.day(last) != Plan.day(now)) {
        long midnight =
            Plan.date(now)
                .atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli();
        p.track(app, midnight - 1, Math.max(0, delta - (now - midnight)));
        p.prepare(now);
        delta = Math.min(delta, now - midnight);
      }
      p.track(app, now, delta);
    }
    last = now;
  }

  void leave(long now) {
    clock.removeCallbacks(pulse);
    if (app < 0) return;
    charge(now);
    app = -1;
    swiped = 0;
    recent.clear();
    model.reset();
    Store.save();
    BloomWidget.refresh(this);
  }

  void gate(int index, String reason, long now) {
    leave(now);
    if (now - gateAt < 600) return;
    gateAt = now;
    if (!reason.isEmpty()) p.add(now, "blocked", 1);
    Store.save();
    Intent gate =
        new Intent(this, Gate.class)
            .putExtra("app", index)
            .putExtra("reason", reason)
            .setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    try {
      startActivity(gate);
    } catch (RuntimeException denied) {
      notifyUser("Open ScrollBloom to review your limit.", now);
    }
  }

  void notifyUser(String reason, long now) {
    if (now - notified < 120000 || !manager.areNotificationsEnabled()) return;
    PendingIntent open =
        PendingIntent.getActivity(
            this,
            3,
            new Intent(this, Home.class)
                .setAction("REST")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    try {
      manager.notify(
          9,
          new Notification.Builder(this, "breaks")
              .setSmallIcon(R.drawable.mark)
              .setContentTitle(reason)
              .setContentText("Tap for a breathing break.")
              .setAutoCancel(true)
              .setContentIntent(open)
              .build());
      notified = now;
      p.add(now, "alerts", 1);
    } catch (SecurityException ignored) {
    }
  }

  void update(long now, boolean scroll) {
    p.pending(now);
    if (!p.target(app)) {
      leave(now);
      return;
    }
    charge(now);
    boolean accepted = scroll && now - swiped >= 800;
    if (accepted) {
      swiped = now;
      recent.add(now);
      p.swipe(now);
    }
    while (!recent.isEmpty() && recent.peekFirst() <= now - 20000) recent.removeFirst();
    model.tick(now, accepted);
    String reason = p.block(now, false);
    if (!reason.isEmpty()) {
      gate(app, reason, now);
      return;
    }
    if (p.rule("level") == 0
        && (p.num("run") >= p.rule("session") * Plan.MIN
            || p.get("signals") >= p.rule("swipes")
            || p.remaining(now) == 0)) notifyUser("You’ve reached a scrolling limit.", now);
    else if (p.rule("early") == 1) {
      if (recent.size() >= 8) notifyUser("Eight quick scrolls. Pause here?", now);
      else if (model.seen >= 5 && model.probability >= threshold)
        notifyUser("Your scrolling streak may continue.", now);
      else if (accepted
          && p.stat(Plan.day(now), "o" + app) > 2
          && p.stat(Plan.day(now), "h" + Plan.hour(now)) >= 3)
        notifyUser("Several quick returns this hour.", now);
    }
    if (now - flushed >= 5000) {
      Store.save();
      flushed = now;
    }
  }

  @Override
  public void onAccessibilityEvent(AccessibilityEvent event) {
    if (p == null || model == null || !p.armed() || p.get("consent") != 2) return;
    int type = event.getEventType();
    boolean foreground = type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
    if (!foreground && type != AccessibilityEvent.TYPE_VIEW_SCROLLED) return;
    long now = System.currentTimeMillis();
    p.pending(now);
    int index = Arrays.asList(Plan.PACKAGES).indexOf(String.valueOf(event.getPackageName()));
    // Only the index of a chosen app survives this callback.
    if (!p.target(index)) {
      if (foreground) leave(now);
      return;
    }
    if (!foreground && index != app) return;
    if (getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
    if (app != index) {
      leave(now);
      p.prepare(now);
      String reason = p.block(now, true);
      boolean pass = p.get("permit") == index + 1 && p.num("permitUntil") >= now;
      if (!reason.isEmpty() || p.rule("ask") == 1 && !pass && p.num("rescue") <= now) {
        gate(index, reason, now);
        return;
      }
      p.drop("permit");
      app = index;
      last = now;
      p.open(app, now);
      Store.save();
      clock.removeCallbacks(pulse);
      clock.postDelayed(pulse, 1000);
    }
    update(now, !foreground);
  }
}
