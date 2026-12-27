package app.reelpause;

import android.app.*;
import android.content.*;
import android.hardware.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class Home extends Insights implements SensorEventListener {
  int tab;
  TextView countdown;
  int startSteps = -1;
  SensorManager sensors;
  final Runnable tick =
      new Runnable() {
        public void run() {
          if (p.finish(now())) {
            Store.save();
            show(tab);
            notifyText(p.str("finished"));
          }
          if (countdown != null && p.taskRunning(now())) {
            long elapsed = now() - p.num("taskStart");
            countdown.setText(
                Store.clock(p.num("taskEnd") - now())
                    + (p.get("task") == 7
                        ? (elapsed % 10000 < 4000 ? "   Inhale" : "   Exhale")
                        : ""));
          }
          handler.postDelayed(this, 400);
        }
      };

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    p = Store.load(this);
    sensors = getSystemService(SensorManager.class);
    if (state != null) tab = state.getInt("tab");
    else handle(getIntent());
  }

  @Override
  public void onSaveInstanceState(Bundle state) {
    state.putInt("tab", tab);
    super.onSaveInstanceState(state);
  }

  @Override
  public void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    handle(intent);
    show(tab);
  }

  void handle(Intent intent) {
    if ("RULES".equals(intent.getAction())) tab = 3;
    if ("REST".equals(intent.getAction())) tab = 1;
  }

  @Override
  public void onResume() {
    super.onResume();
    p.finish(now());
    p.prune(now());
    show(tab);
    handler.removeCallbacks(tick);
    handler.post(tick);
  }

  @Override
  public void onPause() {
    handler.removeCallbacks(tick);
    sensors.unregisterListener(this);
    BloomWidget.refresh(this);
    super.onPause();
  }

  @Override
  public void onBackPressed() {
    if (tab != 0) show(0);
    else super.onBackPressed();
  }

  void show(int page) {
    tab = page;
    countdown = null;
    base();
    if (tab == 0) todayPage();
    else if (tab == 1) focusPage();
    else if (tab == 2) insights();
    else editor();
    LinearLayout nav = row(root, 0);
    nav.setBackgroundColor(card);
    pad(nav, 8, 7);
    String[] pages = {"Today", "Focus", "Insights", "Rules"};
    for (int i = 0; i < pages.length; i++) {
      int id = i;
      TextView b = text(nav, pages[i], 13, i == tab ? accent : muted, true, 0);
      b.setGravity(Gravity.CENTER);
      b.setMinHeight(dp(46));
      b.setFocusable(true);
      b.setSelected(i == tab);
      if (i == tab) b.setBackground(shape(mint, 18));
      b.setOnClickListener(v -> show(id));
    }
    Store.save();
  }

  void todayPage() {
    long t = now(), d = today();
    boolean active = p.armed() && Store.connected(this);
    text(body, "Your daily balance", 27, ink, true, 1);
    sub(
        body,
        active
            ? "Protection active   ·   " + Plan.LEVELS[p.rule("level")]
            : "Protection off   ·   Set up your limits below");
    FrameLayout art = add(body, new FrameLayout(this), 17);
    art.addView(
        new Garden(this, (int) (p.stat(d, "focus") / Plan.MIN)),
        new FrameLayout.LayoutParams(-1, dp(174)));
    LinearLayout fg = layout(false);
    pad(fg, 18, 18);
    text(fg, "TIME LEFT TODAY", 11, 0xff34604e, true, 0);
    text(fg, Store.duration(p.remaining(t)), 34, 0xff133b2e, true, 3);
    text(
        fg,
        "of " + p.allowance(t) / Plan.MIN + " min  ·  " + p.stat(d, "earned") + " bonus",
        13,
        0xff345642,
        false,
        0);
    text(fg, p.streak(d) + " day streak", 14, 0xff183529, true, 20);
    art.addView(fg, -1, -2);
    if (!active) button(body, "Set up protection", true, () -> show(3));
    if (p.num("rescue") > now())
      sub(body, "Emergency pass ends " + Store.deadline(p.num("rescue")));
    if (p.armed() && p.num("until") > now())
      sub(body, "Cooldown ends " + Store.deadline(p.num("until")));
    if (p.num("applyAt") > now())
      sub(body, "Rule changes scheduled for " + Store.deadline(p.num("applyAt")));
    if (p.taskRunning(t)) running();
    else {
      LinearLayout actions = row(body, 2);
      button(actions, "Start focus", true, () -> show(1));
      button(actions, "Take a break", false, () -> begin(7, 30));
    }
    LinearLayout summary = panel();
    LinearLayout metrics = row(summary, 0);
    stats(metrics, p.stat(d, "opens") + "/" + p.rule("opens"), "Openings");
    stats(metrics, "" + p.stat(d, "scrolls"), "Signals");
    stats(metrics, p.stat(d, "focus") / Plan.MIN + "m", "Focused");
    sub(
        summary,
        "Session limits   ·   "
            + p.rule("session")
            + " minutes or "
            + p.rule("swipes")
            + " signals");
    LinearLayout growth = panel(body, mint);
    title(growth, "Grow your tree");
    sub(growth, "Every 8 minutes of focus adds a blossom. " + p.stat(d, "xp") + " XP today.");
    sub(
        growth,
        "Study   "
            + p.stat(d, "f0") / Plan.MIN
            + " / "
            + p.rule("study")
            + " min     ·     Code   "
            + p.stat(d, "f1") / Plan.MIN
            + " / "
            + p.rule("code")
            + " min");
    String[] quotes = {
      "Start with five minutes of undivided attention.",
      "The feed will wait. Give your next idea some space.",
      "Choose what deserves your next ten minutes.",
      "A short walk counts as a fresh start."
    };
    sub(growth, quotes[(int) (d % quotes.length)]);
    LinearLayout insight = panel();
    title(insight, "Scrolling forecast");
    sub(insight, risk());
    sub(insight, p.insight(d));
    button(insight, "View patterns", false, () -> show(2));
    button(body, "Try the scroll detector", false, this::practice);
    sub(body, "Private on this device  ·  ScrollBloom 2.0");
  }

  void running() {
    LinearLayout v = panel(body, mint);
    title(v, Plan.TASKS[p.get("task")] + " in progress");
    if (p.get("task") == 7) {
      Garden breath = new Garden(this, 0);
      breath.breathing = true;
      breath.start = p.num("taskStart");
      v.addView(breath, -1, dp(142));
    }
    countdown = text(v, Store.clock(p.num("taskEnd") - now()), 27, ink, true, 7);
    if (p.get("task") <= 6 && p.armed() && p.rule("level") >= 2) {
      sub(
          v,
          "Selected apps stay paused until the timer ends. The emergency option is under Rules.");
    } else
      button(
          v,
          "End without reward",
          false,
          () ->
              guarded(
                  () -> {
                    p.abort();
                    Store.save();
                    show(tab);
                  }));
  }

  void begin(int type, int seconds) {
    if (p.taskRunning(now())) {
      notifyText("Finish the current timer first");
      return;
    }
    Runnable start =
        () -> {
          long t = now();
          p.finish(t);
          p.drop("finished");
          p.begin(type, seconds, t);
          Store.save();
          EndTimer.schedule(this, p.num("taskEnd"));
          show(1);
        };
    if (type < 7)
      confirm(
          Plan.TASKS[type] + " · " + seconds / 60 + " min",
          p.armed() && Store.connected(this)
              ? "All selected apps will pause for this session. Other apps are allowed. Strict and"
                    + " stronger modes have no everyday skip."
              : "This timer works by itself. Turn on protection in Rules to block selected apps.",
          "Start",
          start);
    else start.run();
  }

  void focusPage() {
    heading(
        "Focus garden",
        "Plant some time for what matters. Bonuses add minutes only to your daily allowance.");
    if (p.taskRunning(now())) running();
    else if (!p.str("finished").isEmpty()) {
      LinearLayout done = panel(body, mint);
      title(done, p.str("finished"));
      if (p.str("finished").startsWith("Pomodoro"))
        button(done, "5-minute Pomodoro rest", false, () -> begin(7, 300));
    }
    if (!p.taskRunning(now())) {
      LinearLayout quick = panel();
      title(quick, "Focus timers");
      button(quick, "Study   ·   30 min    /    +10", true, () -> begin(0, 1800));
      button(quick, "Coding   ·   30 min    /    +10", false, () -> begin(1, 1800));
      button(quick, "Reading   ·   20 min    /    +5", false, () -> begin(2, 1200));
      button(quick, "Pomodoro   ·   25 + 5 min", false, () -> begin(3, 1500));
      for (int task = 4; task <= 6; task++) {
        int type = task;
        button(
            quick,
            Plan.TASKS[type] + "   ·   1 to 4 hours",
            false,
            () ->
                dialog(Plan.TASKS[type])
                    .setItems(
                        new String[] {"1 hour", "2 hours", "3 hours", "4 hours"},
                        (d, i) -> begin(type, (i + 1) * 3600))
                    .show());
      }
      LinearLayout shortTasks = panel();
      title(shortTasks, "Short sessions");
      button(
          shortTasks,
          "Breathing break   ·   +2",
          false,
          () ->
              dialog("Length")
                  .setItems(
                      new String[] {"10 seconds", "30 seconds", "1 minute", "2 minutes"},
                      (d, i) -> begin(7, new int[] {10, 30, 60, 120}[i]))
                  .show());
      button(
          shortTasks,
          "Manual timer   ·   " + p.rule("session") + " min",
          false,
          () -> begin(11, p.rule("session") * 60));
    }
    LinearLayout rewards = panel(body, mint);
    title(rewards, p.stat(today(), "earned") + " / " + p.rule("cap") + " bonus min today");
    sub(
        rewards,
        "Study, coding and reading can earn twice each. Walking, math and breathing can earn once"
            + " each. Meeting both daily goals earns up to 15 min. All share the cap. Completing a"
            + " timer does not verify your work.");
    sub(rewards, "Pomodoro counts toward study. You can take a five-minute rest after each block.");
    button(rewards, "Mental math   ·   +2", false, this::math);
    button(rewards, "Walk 1,000 steps   ·   +5", false, this::walk);
  }

  void math() {
    java.security.SecureRandom rand = new java.security.SecureRandom();
    int a = rand.nextInt(18) + 6, b = rand.nextInt(13) + 3, c = rand.nextInt(47) + 10;
    EditText answer = new EditText(this);
    answer.setInputType(2);
    pad(answer, 24, 14);
    answer.setTextColor(ink);
    dialog(a + " × " + b + " + " + c + " = ?")
        .setView(answer)
        .setPositiveButton(
            "Check",
            (d, i) -> {
              if (answer.getText().toString().equals("" + (a * b + c))) {
                int gain = p.reward(9, now());
                notifyText("Correct · " + gain + " bonus min");
                Store.save();
                show(1);
              } else notifyText("Try the next question");
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void walk() {
    if (sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) == null) {
      notifyText("No step counter available");
      return;
    }
    if (Build.VERSION.SDK_INT >= 29
        && checkSelfPermission("android.permission.ACTIVITY_RECOGNITION") != 0) {
      confirm(
          "Count steps?",
          "Only counter differences on this phone are used. Return after permission is granted to"
              + " start.",
          "Request",
          () -> requestPermissions(new String[] {"android.permission.ACTIVITY_RECOGNITION"}, 17));
      return;
    }
    startSteps = -1;
    if (!sensors.registerListener(
        this,
        sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER),
        SensorManager.SENSOR_DELAY_NORMAL)) notifyText("Step counter unavailable");
    else notifyText("Waiting for a step count. Walk a few steps.");
  }

  @Override
  public void onAccuracyChanged(Sensor sensor, int value) {}

  @Override
  public void onSensorChanged(SensorEvent event) {
    int current = (int) event.values[0];
    if (p.num("walkDay") != today() || p.get("walkBase") > current) {
      p.set("walkBase", current);
      p.set("walkDay", today());
    }
    int steps = current - p.get("walkBase");
    if (startSteps < 0) {
      notifyText(steps + " / 1000 steps. Tap Walk later to check again.");
      startSteps = current;
    }
    if (steps >= 1000) {
      sensors.unregisterListener(this);
      int gain = p.reward(8, now());
      notifyText("Walk complete · " + gain + " bonus min");
      show(1);
    }
    Store.save();
  }

  void practice() {
    Button next = new Button(this);
    next.setText("Next  ·  0 of 8");
    AlertDialog demo =
        dialog("Practice feed")
            .setMessage(
                "Tap eight times in 20 seconds. Practice events are not counted in your limits.")
            .setView(next)
            .setNegativeButton("Close", null)
            .show();
    ArrayDeque<Long> taps = new ArrayDeque<>();
    next.setOnClickListener(
        v -> {
          long t = now();
          while (!taps.isEmpty() && t - taps.peekFirst() >= 20000) taps.removeFirst();
          taps.add(t);
          next.setText("Next  ·  " + taps.size() + " of 8");
          if (taps.size() >= 8) {
            demo.dismiss();
            confirm(
                "Quick streak detected",
                "Take 30 seconds away from the feed?",
                "Breathe",
                () -> begin(7, 30));
          }
        });
  }
}
