package app.reelpause;

import java.time.*;
import java.util.*;

/** The same policy is exercised by Android and the JVM tests. Time is injected. */
final class Plan {
  static final long MIN = 60000L, DAY = 86400000L;
  static final String[] LEVELS = {"Easy", "Moderate", "Strict", "Extreme", "Monk"};
  static final String[] NAMES = {
    "Instagram",
    "YouTube",
    "TikTok",
    "Facebook",
    "Reddit",
    "Snapchat",
    "X",
    "Threads",
    "Pinterest",
    "Instagram Lite",
    "Facebook Lite",
    "Twitch"
  };
  static final String[] PACKAGES = {
    "com.instagram.android",
    "com.google.android.youtube",
    "com.zhiliaoapp.musically",
    "com.facebook.katana",
    "com.reddit.frontpage",
    "com.snapchat.android",
    "com.twitter.android",
    "com.instagram.barcelona",
    "com.pinterest",
    "com.instagram.lite",
    "com.facebook.lite",
    "tv.twitch.android.app"
  };
  static final int ALL = (1 << NAMES.length) - 1;
  static final String[] TASKS = {
    "Study",
    "Coding",
    "Reading",
    "Pomodoro",
    "Deep work",
    "Exam",
    "Monk focus",
    "Breathing",
    "Walking",
    "Math",
    "Daily goals",
    "Manual timer"
  };
  static final int[] DURATIONS = {30, 30, 20, 25, 60, 60, 60, 1, 0, 0, 0, 5};
  static final int[] REWARDS = {10, 10, 5, 0, 0, 0, 0, 2, 5, 2, 15, 0};
  static final int[] MAX_CLAIMS = {2, 2, 2, 0, 0, 0, 0, 1, 1, 1, 1, 0};
  static final String[] KEYS = {
    "level",
    "mask",
    "budget",
    "session",
    "swipes",
    "cool",
    "opens",
    "night",
    "wake",
    "morning",
    "ask",
    "early",
    "taper",
    "cap",
    "study",
    "code",
    "examFrom",
    "examTo",
    "studyFrom",
    "studyTo"
  };
  static final int[] PRESET = {
    3, 0, 30, 5, 15, 30, 5, 22, 7, 9, 1, 1, 0, 15, 240, 120, -1, -1, -1, -1
  };
  final Map<String, String> map = new HashMap<>();
  boolean dirty;

  String str(String k) {
    return map.getOrDefault(k, "");
  }

  long num(String k) {
    try {
      return Long.parseLong(str(k));
    } catch (Exception e) {
      return 0;
    }
  }

  int get(String k) {
    return (int) num(k);
  }

  void set(String k, Object value) {
    if (!value.toString().equals(map.put(k, value.toString()))) dirty = true;
  }

  void drop(String k) {
    if (map.remove(k) != null) dirty = true;
  }

  void inc(String k, long d) {
    set(k, num(k) + d);
  }

  int rule(String k) {
    return rule(k, false);
  }

  int rule(String k, boolean edit) {
    if (edit && map.containsKey("next." + k)) return get("next." + k);
    if (map.containsKey("rule." + k)) return get("rule." + k);
    return PRESET[Arrays.asList(KEYS).indexOf(k)];
  }

  static LocalDate date(long now) {
    return Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate();
  }

  static int hour(long now) {
    return Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).getHour();
  }

  static long day(long now) {
    return date(now).toEpochDay();
  }

  static String key(long d, String k) {
    return "d." + d + "." + k;
  }

  long stat(long d, String k) {
    return num(key(d, k));
  }

  void add(long now, String k, long delta) {
    inc(key(day(now), k), delta);
  }

  boolean armed() {
    return get("armed") == 1;
  }

  boolean target(int i) {
    return armed() && i >= 0 && i < NAMES.length && (rule("mask") & (1 << i)) != 0;
  }

  boolean schedule(int h, int start, int end) {
    return start >= 0
        && end >= 0
        && start != end
        && (start < end ? h >= start && h < end : h >= start || h < end);
  }

  void activate(long now) {
    if (rule("mask") == 0) throw new IllegalStateException("Select apps first");
    set("armed", 1);
    set("since", day(now));
    set("consent", 2);
  }

  void change(String k, int v, long now) {
    if (armed() && rule("level") >= 3) {
      set("next." + k, v);
      // The entire pending set must wait a full day after its last edit.
      set("applyAt", now + DAY);
    } else set("rule." + k, v);
  }

  void pending(long now) {
    if (num("applyAt") > 0 && now >= num("applyAt")) {
      for (String k : KEYS) if (map.containsKey("next." + k)) set("rule." + k, get("next." + k));
      if (get("next.unpin") == 1) {
        drop("pin");
        drop("salt");
        drop("failUntil");
      }
      if (get("next.disarm") == 1) set("armed", 0);
      cancelChanges();
    }
  }

  void cancelChanges() {
    for (String k : new ArrayList<>(map.keySet())) if (k.startsWith("next.")) drop(k);
    drop("applyAt");
  }

  long base(long now) {
    long taper = armed() && rule("taper") == 1 ? Math.max(0, day(now) - num("since")) / 7 : 0;
    return Math.max(Math.min(10, rule("budget")), rule("budget") - taper) * MIN;
  }

  long allowance(long now) {
    return base(now) + Math.min(rule("cap"), stat(day(now), "earned")) * MIN;
  }

  long remaining(long now) {
    return Math.max(0, allowance(now) - stat(day(now), "used"));
  }

  boolean taskRunning(long now) {
    return num("taskEnd") > now;
  }

  boolean focus(long now) {
    return taskRunning(now) && get("task") <= 7;
  }

  String scheduled(int h) {
    if (schedule(h, rule("night"), rule("wake"))) return "Bedtime";
    if (schedule(h, rule("wake"), rule("morning"))) return "Morning protection";
    if (schedule(h, rule("examFrom"), rule("examTo"))) return "Exam schedule";
    if (schedule(h, rule("studyFrom"), rule("studyTo"))) return "Study schedule";
    return "";
  }

  // Applies before granting entry, on every scroll, and once a second during use.
  String block(long now, boolean opening) {
    pending(now);
    if (!armed() || num("rescue") > now) return "";
    if (focus(now)) return TASKS[get("task")] + " in progress";
    int level = rule("level");
    if (level == 0 || level == 1 && num("skipUntil") > now) return "";
    if (level == 4) return "Monk mode";
    String quiet = scheduled(hour(now));
    if (!quiet.isEmpty()) return quiet;
    if (num("until") > now) return "Cooldown";
    if (remaining(now) == 0) return "Daily time used";
    if (opening && stat(day(now), "opens") >= rule("opens")) return "Opening limit";
    if (num("run") >= rule("session") * MIN || get("signals") >= rule("swipes")) {
      String reason = get("signals") >= rule("swipes") ? "Scroll limit" : "Session limit";
      set("until", now + rule("cool") * MIN);
      set("run", 0);
      set("signals", 0);
      add(now, "cooldowns", 1);
      return reason;
    }
    return "";
  }

  void prepare(long now) {
    pending(now);
    if (now - num("away") >= 5 * MIN || num("away") > now || num("runDay") != day(now)) {
      set("run", 0);
      set("signals", 0);
    }
    set("runDay", day(now));
  }

  void open(int app, long now) {
    prepare(now);
    add(now, "opens", 1);
    add(now, "o" + app, 1);
    add(now, "h" + hour(now), 1);
    set("away", now);
  }

  void track(int app, long now, long ms) {
    if (ms <= 0) return;
    add(now, "used", ms);
    add(now, "a" + app, ms);
    inc("run", ms);
    set("away", now);
    int h = hour(now);
    if (h >= 22 || h < 7) add(now, "late", ms);
  }

  void swipe(long now) {
    inc("signals", 1);
    add(now, "scrolls", 1);
    set("away", now);
  }

  boolean skip(long now) {
    if (rule("level") != 1 || focus(now) || stat(day(now), "skips") >= 2) return false;
    set("skipUntil", now + 2 * MIN);
    add(now, "skips", 1);
    return true;
  }

  int reward(int task, long now) {
    long d = day(now);
    if (stat(d, "reward" + task) >= MAX_CLAIMS[task]) return 0;
    int value = Math.max(0, Math.min(REWARDS[task], rule("cap") - (int) stat(d, "earned")));
    if (value > 0) {
      add(now, "earned", value);
      add(now, "reward" + task, 1);
    }
    return value;
  }

  void begin(int task, int seconds, long now) {
    if (num("taskEnd") != 0 || seconds <= 0) return;
    set("task", task);
    set("taskStart", now);
    set("taskEnd", now + seconds * 1000L);
  }

  void abort() {
    drop("taskEnd");
    drop("taskStart");
    drop("task");
  }

  boolean finish(long now) {
    long end = num("taskEnd");
    if (end == 0 || now < end) return false;
    int type = get("task");
    long duration = end - num("taskStart");
    abort();
    long when = end - 1;
    int pay = reward(type, when);
    if (type < 7) {
      add(when, "focus", duration);
      add(when, "f" + type, duration);
      add(when, "sessions", 1);
      if (type == 3) add(when, "f0", duration);
      if (stat(day(when), "f0") >= rule("study") * MIN
          && stat(day(when), "f1") >= rule("code") * MIN) pay += reward(10, when);
    } else if (type == 7) add(when, "breaks", 1);
    else if (type == 11) add(when, "manual", duration);
    add(when, "xp", Math.max(1, duration / MIN));
    set("finished", TASKS[type] + " complete · " + pay + " bonus min");
    return true;
  }

  int streak(long d) {
    int count = 0;
    if (stat(d, "focus") == 0 && stat(d, "breaks") == 0) d--;
    while (count < 90 && (stat(d, "focus") > 0 || stat(d, "breaks") > 0)) {
      count++;
      d--;
    }
    return count;
  }

  void prune(long now) {
    long oldest = day(now) - 89;
    for (String k : new ArrayList<>(map.keySet()))
      if (k.startsWith("d.") && Long.parseLong(k.split("\\.")[1]) < oldest) drop(k);
  }

  // Rank start hours by recorded openings over the past week.
  int peak(long d) {
    long best = 0;
    int slot = -1;
    for (int h = 0; h < 24; h++) {
      long total = 0;
      for (int j = 0; j < 7; j++) total += stat(d - j, "h" + h);
      if (total > best) {
        best = total;
        slot = h;
      }
    }
    return slot;
  }

  int score(long d) {
    long work = stat(d, "focus") / MIN, used = stat(d, "used") / MIN;
    if (work + used == 0) return 0;
    return (int) Math.round(100.0 * work / (work + used));
  }

  String insight(long d) {
    int peak = peak(d);
    if (peak < 0)
      return "Start tracking to learn your busiest hour. A focus session grows your tree.";
    String tip =
        stat(d, "late") > 15 * MIN
            ? "Try protecting your evening with Bedtime."
            : stat(d, "opens") >= 4
                ? "Short, repeated checks add up. Try a 25-minute focus block."
                : "Schedule a focus block just before this hour.";
    return "Most openings this week start around "
        + String.format(Locale.US, "%02d:00", peak)
        + ". "
        + tip;
  }
}
