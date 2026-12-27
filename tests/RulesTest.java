package app.reelpause;

import java.time.*;
import java.util.*;

final class RulesTest {
  static long t =
      LocalDate.of(2026, 6, 10)
          .atTime(13, 0)
          .atZone(ZoneId.systemDefault())
          .toInstant()
          .toEpochMilli();
  static long m = 60000, day = Plan.day(t);
  static int count = 0;

  static void check(boolean pass, String reason) {
    if (!pass) throw new AssertionError(reason);
    count++;
  }

  static Plan make(int level) {
    Plan p = new Plan();
    p.change("mask", 3, t);
    p.change("level", level, t);
    p.activate(t);
    return p;
  }

  public static void main(String[] args) {
    Plan p = make(3);
    check(p.target(0) && p.target(1) && !p.target(2) && !p.target(-1), "target scope");
    check(!new Plan().target(0), "off on install");
    check(p.scheduled(22).equals("Bedtime") && p.scheduled(6).equals("Bedtime"), "overnight");
    check(
        p.scheduled(7).equals("Morning protection") && p.scheduled(9).isEmpty(),
        "morning boundary");
    p.open(0, t);
    p.track(0, t + 3 * m, 3 * m);
    p.open(1, t + 3 * m + 1000);
    p.track(1, t + 5 * m, 2 * m);
    check(p.block(t + 5 * m, false).equals("Session limit"), "shared limit");
    check(p.block(t + 34 * m, true).equals("Cooldown"), "cooldown retained");
    check(p.block(t + 35 * m, true).isEmpty(), "cooldown end");
    check(!p.skip(t + 9 * m), "no ordinary skips");
    p = make(2);
    p.open(0, t);
    for (int i = 0; i < 14; i++) p.swipe(t + i * 1000);
    check(p.block(t + 14000, false).isEmpty(), "14 passes");
    p.swipe(t + 15000);
    check(p.block(t + 15000, false).equals("Scroll limit"), "15 blocks");
    p = make(2);
    for (int i = 0; i < 5; i++) p.open(i % 2, t + i * m);
    check(
        p.block(t + 6 * m, true).equals("Opening limit") && p.block(t + 6 * m, false).isEmpty(),
        "sixth open");
    check(p.block(t + Plan.DAY, true).isEmpty(), "next day");
    p = make(3);
    p.change("mask", 1, t);
    p.change("budget", 60, t + m);
    Plan restored = new Plan();
    restored.map.putAll(p.map);
    p = restored;
    p.pending(t + Plan.DAY);
    check(p.rule("mask") == 3 && p.rule("budget") == 30, "late edit restarts delay");
    p.pending(t + Plan.DAY + m);
    check(p.rule("mask") == 1 && p.rule("budget") == 60, "delayed edits applied");
    p.change("budget", 90, t + Plan.DAY * 2);
    p.cancelChanges();
    p.pending(t + Plan.DAY * 4);
    check(p.rule("budget") == 60, "cancellation");
    p = make(1);
    p.track(0, t, 30 * m);
    check(p.block(t, true).equals("Daily time used"), "daily balance");
    check(
        p.skip(t) && p.block(t + m, true).isEmpty() && p.skip(t + 3 * m) && !p.skip(t + 6 * m),
        "two skips only");
    p = make(0);
    p.track(0, t, 50 * m);
    check(p.block(t, true).isEmpty(), "easy reminders");
    p = make(4);
    check(p.block(t, true).equals("Monk mode"), "monk");
    p.set("rescue", t + 5 * m);
    check(p.block(t, true).isEmpty() && !p.block(t + 5 * m, true).isEmpty(), "rescue ends");
    p = make(3);
    p.begin(0, 1800, t);
    check(p.block(t + 1000, true).contains("Study") && !p.finish(t + 29 * m), "focus lock");
    check(
        p.finish(t + 30 * m) && !p.finish(t + 31 * m) && p.stat(day, "earned") == 10,
        "idempotent timer");
    p.begin(1, 1800, t + 31 * m);
    p.finish(t + 61 * m);
    check(p.stat(day, "earned") == 15 && p.remaining(t) == 45 * m, "reward clipped");
    check(p.reward(9, t) == 0 && p.remaining(t + Plan.DAY) == 30 * m, "reset bonus");
    p = make(3);
    check(p.reward(9, t) == 2 && p.reward(9, t) == 0, "once per day");
    p.begin(1, 1800, t);
    p.abort();
    check(!p.finish(t + 40 * m), "cancel earns nothing");
    p = make(3);
    p.set("rule.taper", 1);
    check(
        p.base(t + Plan.DAY * 7) == 29 * m && p.base(t + Plan.DAY * 200) == 10 * m, "taper floor");
    Personal learner = new Personal(p, new double[6], 0);
    for (int k = 0; k <= 80; k++) learner.tick(t + k * 1000, k % 3 == 0);
    check(p.get("labels") == 1 && p.num("weight0") > 0, "personal update after future interval");
    learner.reset();
    learner.tick(t + 100000, false);
    check(learner.seen == 0 && p.get("labels") == 1, "no label leakage across sessions");
    System.out.println(count + " policy checks passed");
  }
}
