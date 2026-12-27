package app.reelpause;

import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

abstract class Controls extends Screen {
  abstract void show(int tab);

  void redraw() {
    int y = scroll.getScrollY();
    show(3);
    scroll.post(() -> scroll.scrollTo(0, y));
  }

  static final String DISCLOSURE =
      "When you turn this on, ScrollBloom receives window-change and scroll events across apps to"
          + " detect when you enter or leave a selected app. It immediately discards other app"
          + " names. It counts foreground time, openings and scroll signals, shows an intention or"
          + " blocking screen, and can post break reminders. This covers whole apps, including"
          + " ordinary feeds.\n\n"
          + "No screen text, messages or video content is read. Summaries and the personal forecast"
          + " stay on this phone. Android Accessibility settings can always stop monitoring. Limits"
          + " are best effort. The timer works without access.";

  void access() {
    confirm(
        "Allow app detection?",
        DISCLOSURE,
        "Open Accessibility",
        () -> {
          try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
          } catch (ActivityNotFoundException e) {
            notifyText("Open Accessibility in Android settings");
          }
        });
  }

  void notifications() {
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
      requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 16);
    else
      startActivity(
          new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
              .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
  }

  void activate() {
    if (p.rule("mask") == 0) {
      notifyText("Choose at least one app");
      chooseApps();
      return;
    }
    String strict =
        p.rule("level") >= 3
            ? "\n\n"
                  + "Extreme and Monk delay all rule edits and in-app deactivation by 24 hours"
                  + " after your last edit. Your emergency option and Android settings stay"
                  + " available."
            : "";
    confirm(
        "Start protection?",
        DISCLOSURE + strict,
        "I agree",
        () -> {
          p.activate(now());
          Store.save();
          show(0);
          if (!Store.connected(this)) access();
        });
  }

  void apply(String key, int value) {
    p.change(key, value, now());
    Store.save();
    redraw();
    if (p.num("applyAt") > 0) notifyText("Scheduled for " + Store.deadline(p.num("applyAt")));
  }

  void chooseApps() {
    guarded(
        () -> {
          int mask = p.rule("mask", true);
          boolean[] checks = new boolean[Plan.NAMES.length];
          for (int i = 0; i < checks.length; i++) checks[i] = (mask & (1 << i)) != 0;
          dialog("Apps to restrict")
              .setMultiChoiceItems(Plan.NAMES, checks, (d, i, on) -> checks[i] = on)
              .setPositiveButton(
                  "Save",
                  (d, i) -> {
                    int next = 0;
                    for (int j = 0; j < checks.length; j++) if (checks[j]) next |= 1 << j;
                    if (next == 0 && p.armed()) {
                      notifyText("Keep at least one app or request deactivation");
                      return;
                    }
                    apply("mask", next);
                  })
              .setNegativeButton("Cancel", null)
              .show();
        });
  }

  String selected(int mask) {
    List<String> list = new ArrayList<>();
    for (int i = 0; i < Plan.NAMES.length; i++) if ((mask & (1 << i)) != 0) list.add(Plan.NAMES[i]);
    return list.isEmpty() ? "None selected" : String.join(", ", list);
  }

  void setting(LinearLayout card, String key, String title, int[] values, String unit) {
    String[] items = new String[values.length];
    int index = 0;
    for (int i = 0; i < values.length; i++) {
      int v = values[i];
      if (v == p.rule(key, true)) index = i;
      if (key.equals("level")) items[i] = Plan.LEVELS[v];
      else if (unit.equals("hour"))
        items[i] = v == -1 ? "Off" : String.format(Locale.US, "%02d:00", v);
      else if (unit.equals("toggle")) items[i] = v == 1 ? "On" : "Off";
      else items[i] = v + unit;
    }
    String value = items[index] + (p.map.containsKey("next." + key) ? " *" : "");
    TextView option =
        button(
            card,
            title + "   ·   " + value,
            false,
            () ->
                guarded(
                    () ->
                        dialog(title)
                            .setItems(items, (d, i) -> apply(key, values[i]))
                            .setNegativeButton("Cancel", null)
                            .show()));
    option.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
  }

  void editor() {
    heading(
        "Your rules",
        p.armed()
            ? "Protection configured · "
                + (Store.connected(this) ? "service connected" : "Accessibility is off")
            : "Pick the apps and limits you want. Then activate protection.");
    if (p.num("applyAt") > now()) {
      LinearLayout wait = panel(body, mint);
      title(wait, "Pending until " + Store.deadline(p.num("applyAt")));
      sub(
          wait,
          "Items marked * are pending. Another edit restarts the 24-hour wait."
              + (p.get("next.disarm") == 1 ? " Protection will turn off." : "")
              + (p.get("next.unpin") == 1 ? " PIN removal requested." : ""));
      button(
          wait,
          "Cancel pending changes",
          false,
          () ->
              guarded(
                  () -> {
                    p.cancelChanges();
                    Store.save();
                    redraw();
                  }));
    }
    LinearLayout setup = panel();
    title(setup, "Protected apps");
    sub(setup, selected(p.rule("mask")));
    if (p.map.containsKey("next.mask")) sub(setup, "Next • " + selected(p.rule("mask", true)));
    button(setup, "Choose apps", false, this::chooseApps);
    if (!p.armed()) button(setup, "Activate protection", true, this::activate);
    else
      button(
          setup,
          Store.connected(this) ? "Manage Accessibility" : "Enable Accessibility",
          true,
          this::access);
    button(setup, "Notification settings", false, this::notifications);
    sub(
        setup,
        "Unselected apps always remain available. Neither timers nor focus blocks can stop another"
            + " app without Accessibility.");
    LinearLayout levels = panel();
    title(levels, "How strict?");
    sub(
        levels,
        "Easy reminds you. Moderate allows two 2-minute skips a day. Strict has no normal skips."
            + " Extreme also delays edits for 24 hours. Monk blocks the selected apps all day.");
    setting(levels, "level", "Mode", new int[] {0, 1, 2, 3, 4}, "");
    setting(
        levels, "budget", "Daily limit", new int[] {5, 10, 15, 20, 30, 45, 60, 90, 120}, " min");
    setting(levels, "session", "Per session", new int[] {1, 2, 3, 5, 10, 15, 20, 30}, " min");
    setting(levels, "swipes", "Scroll signals", new int[] {5, 10, 15, 20, 30, 50, 100}, "");
    setting(levels, "cool", "Cooldown", new int[] {1, 5, 10, 15, 20, 30, 45, 60}, " min");
    setting(levels, "opens", "Daily openings", new int[] {1, 2, 3, 5, 8, 10, 15, 30}, "");
    int[] toggle = {0, 1};
    setting(levels, "ask", "Ask my intention", toggle, "toggle");
    setting(levels, "early", "Early reminders", toggle, "toggle");
    setting(levels, "cap", "Max daily bonus", new int[] {0, 5, 10, 15, 20, 30}, " min");
    setting(levels, "taper", "Reduce 1 min per week", toggle, "toggle");
    sub(
        levels,
        "Limits are shared. Five minutes away resets an unfinished session. Gradual reduction"
            + " starts from activation and bottoms out at 10 min or your smaller limit. Set bonus"
            + " to 0 for a hard budget.");
    LinearLayout time = panel();
    title(time, "Quiet hours");
    sub(
        time,
        "Local time. Set matching start and end hours to disable a window. Optional windows need"
            + " both hours.");
    int[] hours = new int[25];
    for (int i = 0; i < 25; i++) hours[i] = i - 1;
    String[] keys = {"night", "wake", "morning", "studyFrom", "studyTo", "examFrom", "examTo"};
    String[] labels = {
      "Bedtime",
      "Wake up",
      "Morning lock ends",
      "Study starts",
      "Study ends",
      "Exam starts",
      "Exam ends"
    };
    for (int i = 0; i < keys.length; i++) setting(time, keys[i], labels[i], hours, "hour");
    LinearLayout targets = panel();
    title(targets, "Daily focus goals");
    setting(targets, "study", "Study", new int[] {25, 30, 60, 90, 120, 180, 240, 300, 360}, " min");
    setting(targets, "code", "Coding", new int[] {30, 60, 90, 120, 180, 240}, " min");
    LinearLayout account = panel();
    title(account, "Accountability");
    if (p.str("pin").isEmpty())
      button(account, "Set a trusted person’s PIN", false, () -> pin(true, this::redraw));
    else {
      sub(account, "A PIN protects changes, early exits from focus and the emergency pass.");
      button(
          account,
          "Request PIN removal in 24h",
          false,
          () ->
              confirm(
                  "Remove PIN after 24 hours?",
                  "Your existing restrictions stay in effect.",
                  "Schedule",
                  () -> {
                    p.set("next.unpin", 1);
                    p.set("applyAt", now() + Plan.DAY);
                    Store.save();
                    redraw();
                  }));
    }
    if (p.armed()) {
      sub(
          account,
          "Recovery grants 5 minutes of access. It is logged. You can always disable the service"
              + " through Android settings.");
      button(account, "Emergency recovery", false, () -> guarded(this::rescue));
      button(
          account,
          "Deactivate protection",
          false,
          () ->
              guarded(
                  () ->
                      confirm(
                          "Deactivate?",
                          p.rule("level") >= 3
                              ? "The change takes effect after 24 hours."
                              : "Limits will stop immediately.",
                          "Confirm",
                          () -> {
                            if (p.rule("level") >= 3) {
                              p.set("next.disarm", 1);
                              p.set("applyAt", now() + Plan.DAY);
                            } else p.set("armed", 0);
                            Store.save();
                            redraw();
                          })));
    }
    LinearLayout appearance = panel();
    title(appearance, "Appearance and data");
    String[] themes = {"System", "Light", "Dark"};
    button(
        appearance,
        "Theme  ·  " + themes[p.get("theme")],
        false,
        () ->
            dialog("Choose appearance")
                .setItems(
                    themes,
                    (d, i) -> {
                      p.set("theme", i);
                      Store.save();
                      redraw();
                    })
                .show());
    sub(
        appearance,
        "Records stay on this phone. Clearing removes past days, the personal model and version 1"
            + " records. Today's limits remain while protection is active.");
    button(
        appearance,
        "Clear local history",
        false,
        () ->
            confirm(
                "Clear saved history?",
                "This cannot be undone. Exported files stay where you saved them.",
                "Clear",
                () -> {
                  for (String k : new ArrayList<>(p.map.keySet())) {
                    if ((k.startsWith("d.") && (!p.armed() || !k.startsWith("d." + today() + ".")))
                        || k.startsWith("weight")
                        || k.startsWith("risk")
                        || k.equals("labels")) p.drop(k);
                  }
                  getSharedPreferences("local", MODE_PRIVATE).edit().clear().apply();
                  Store.save();
                  redraw();
                }));
  }

  void rescue() {
    final long end = android.os.SystemClock.elapsedRealtime() + 30000;
    AlertDialog d =
        dialog("Emergency access")
            .setMessage(
                "Pause for 30 seconds. You can then take a logged five-minute pass. Essential apps"
                    + " are already available.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton(
                "Wait",
                (dlg, i) -> {
                  if (android.os.SystemClock.elapsedRealtime() < end) return;
                  p.set("rescue", now() + 5 * Plan.MIN);
                  p.add(now(), "rescues", 1);
                  Store.save();
                  show(0);
                })
            .show();
    Button ok = d.getButton(AlertDialog.BUTTON_POSITIVE);
    ok.setEnabled(false);
    handler.post(
        new Runnable() {
          public void run() {
            if (!d.isShowing()) return;
            long left = end - android.os.SystemClock.elapsedRealtime();
            if (left <= 0) {
              ok.setText("Use pass");
              ok.setEnabled(true);
            } else {
              ok.setText(Store.clock(left));
              handler.postDelayed(this, 500);
            }
          }
        });
  }
}
