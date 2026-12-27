package app.reelpause;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;

public final class Gate extends Screen {
  int index;

  void leave() {
    startActivity(
        new Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    finishAndRemoveTask();
  }

  void resumeTarget(String purpose) {
    long t = now();
    String blocked = p.block(t, true);
    if (!blocked.isEmpty()) {
      display();
      return;
    }
    p.set("permit", index + 1);
    p.set("permitUntil", t + 5000);
    p.add(t, purpose, 1);
    Store.save();
    finishAndRemoveTask();
  }

  @Override
  public void onBackPressed() {
    leave();
  }

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    display();
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    display();
  }

  void display() {
    base();
    index = getIntent().getIntExtra("app", -1);
    if (!p.target(index)) {
      finishAndRemoveTask();
      return;
    }
    String reason = p.block(now(), true);
    if (reason.isEmpty()
        && p.num("until") > now()
        && p.num("skipUntil") <= now()
        && p.num("rescue") <= now()) reason = "Cooldown";
    Garden art = new Garden(this, (int) (p.stat(today(), "focus") / 60000));
    body.addView(art, -1, dp(145));
    text(body, Plan.NAMES[index].toUpperCase(java.util.Locale.ROOT), 12, muted, true, 22);
    if (reason.isEmpty()) {
      heading(
          "What brings you here?",
          "Pick an intention before you open the app. You have "
              + Store.duration(p.remaining(now()))
              + " left today.");
      button(body, "Check a message", false, () -> resumeTarget("message"));
      button(body, "Learn something", false, () -> resumeTarget("learn"));
      button(body, "Take a short break", false, () -> resumeTarget("leisure"));
    } else {
      heading(
          reason,
          "Your limits are protecting this time. Calls, maps, messages and other unselected apps"
              + " are still available.");
      LinearLayout card = panel();
      long until = Math.max(p.num("until"), p.focus(now()) ? p.num("taskEnd") : 0);
      title(card, until > now() ? "Pause until " + Store.deadline(until) : "This app is paused");
      sub(
          card,
          Store.duration(p.stat(today(), "used"))
              + " used today · "
              + p.stat(today(), "opens")
              + " openings");
      if (p.rule("level") == 1 && p.stat(today(), "skips") < 2 && !p.focus(now()))
        button(
            card,
            "Use a 2-minute skip",
            false,
            () -> {
              if (p.skip(now())) resumeTarget("skip");
            });
    }
    button(body, "Return to home screen", true, this::leave);
    button(
        body,
        "Open ScrollBloom",
        false,
        () -> {
          startActivity(new Intent(this, Home.class).setAction("RULES"));
          finishAndRemoveTask();
        });
  }
}
