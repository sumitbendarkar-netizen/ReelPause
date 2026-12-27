package app.reelpause;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import java.util.*;

abstract class Insights extends Controls {
  int span = 7;

  long sum(int days, int offset, String field) {
    long n = 0, d = today() - offset;
    for (int i = 0; i < days; i++) n += p.stat(d - i, field);
    return n;
  }

  String period() {
    long current = sum(span, 0, "used"), prior = sum(span, span, "used");
    if (prior == 0) return "A comparison appears after the previous period has tracked time.";
    if (current == prior) return "Same recorded time as the prior period.";
    return Store.duration(Math.abs(current - prior))
        + (current > prior ? " more" : " less")
        + " than the previous "
        + span
        + " days of recorded time.";
  }

  void insights() {
    heading("Your patterns", "Only your selected apps contribute to screen-time estimates.");
    LinearLayout tabs = row(body, 0);
    for (int days : new int[] {1, 7, 30})
      button(
          tabs,
          days == 1 ? "1 day" : days + " days",
          span == days,
          () -> {
            span = days;
            show(2);
          });
    LinearLayout summary = panel();
    LinearLayout head = row(summary, 0);
    stats(head, Store.duration(sum(span, 0, "used")), "Tracked");
    stats(head, "" + sum(span, 0, "opens"), "Opens");
    stats(head, "" + sum(span, 0, "scrolls"), "Signals");
    sub(summary, period());
    sub(
        summary,
        "10 pm to 7 am  ·  "
            + Store.duration(sum(span, 0, "late"))
            + "\nBlocks  ·  "
            + sum(span, 0, "blocked")
            + "      Recovery passes  ·  "
            + sum(span, 0, "rescues"));
    LinearLayout apps = panel();
    title(apps, "By app");
    boolean any = false;
    for (int i = 0; i < Plan.NAMES.length; i++) {
      long used = sum(span, 0, "a" + i), opens = sum(span, 0, "o" + i);
      if (used == 0 && opens == 0) continue;
      any = true;
      sub(apps, Plan.NAMES[i] + "  ·  " + Store.duration(used) + "  ·  " + opens + " opens");
      ProgressBar bar =
          add(apps, new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal), 4);
      bar.setMax(100);
      bar.setProgress((int) (100 * used / Math.max(1, sum(span, 0, "used"))));
    }
    if (!any) sub(apps, "No selected app has opened in this period.");
    LinearLayout local = panel(body, mint);
    title(local, "Weekly coach");
    sub(local, p.insight(today()));
    int score = p.score(today());
    sub(
        local,
        "Focus share today   " + score + "%\nFocus minutes divided by focus plus tracked minutes.");
    sub(local, "Personal updates   " + p.get("labels") + "\nLast 30-second forecast   " + risk());
    sub(
        local,
        "Scroll signals are a proxy for feed movement. Reels, regular posts and other scrolling can"
            + " all count. Predictions are experimental.");
    LinearLayout calendar = panel();
    title(calendar, "Your last four weeks");
    int streak = p.streak(today());
    long best = 0, xp = 0;
    for (int i = 0; i < 90; i++) {
      best = Math.max(best, p.stat(today() - i, "focus"));
      xp += p.stat(today() - i, "xp");
    }
    for (int week = 0; week < 4; week++) {
      LinearLayout r = row(calendar, 8);
      for (int i = 0; i < 7; i++) {
        long d = today() - 27 + week * 7 + i;
        boolean done = p.stat(d, "focus") > 0 || p.stat(d, "breaks") > 0;
        TextView v =
            text(
                r, "" + LocalDate.ofEpochDay(d).getDayOfMonth(), 12, done ? paper : muted, true, 0);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(32));
        v.setBackground(shape(done ? accent : soft, 9));
      }
    }
    sub(calendar, "Filled days include a focus session or breathing break.");
    sub(
        calendar,
        "Streak   "
            + streak
            + " days    ·    "
            + xp
            + " XP in 90 days\nBest focus day   "
            + Store.duration(best));
    title(
        panel(body, mint),
        streak >= 30
            ? "Canopy badge  ·  30-day challenge"
            : streak >= 7
                ? "Sapling badge  ·  " + streak + "/30 days"
                : "Seedling  ·  " + streak + "/7 days");
    LinearLayout reports = panel();
    title(reports, "Personal reports");
    sub(
        reports,
        "Download a local PDF with your selected app totals, focus minutes, patterns and a"
            + " day-by-day record.");
    button(
        reports,
        "Save " + span + "-day PDF",
        true,
        () -> {
          Intent save =
              new Intent(Intent.ACTION_CREATE_DOCUMENT)
                  .addCategory(Intent.CATEGORY_OPENABLE)
                  .setType("application/pdf")
                  .putExtra(
                      Intent.EXTRA_TITLE, "ScrollBloom-" + Plan.date(now()) + "-" + span + "d.pdf");
          try {
            startActivityForResult(save, 100 + span);
          } catch (ActivityNotFoundException e) {
            notifyText("A system file picker is required");
          }
        });
    button(
        reports,
        "Export activity CSV",
        false,
        () -> {
          try {
            startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("text/csv")
                    .putExtra(Intent.EXTRA_TITLE, "ScrollBloom-history.csv"),
                200);
          } catch (ActivityNotFoundException e) {
            notifyText("A system file picker is required");
          }
        });
  }

  String risk() {
    return p.num("riskAt") == 0
        ? "Waiting for 50 seconds of activity"
        : p.get("risk") + "/100 · " + Store.deadline(p.num("riskAt"));
  }

  void print(Canvas c, int x, int y, String value, int size, boolean green) {
    Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    ink.setColor(green ? 0xff176449 : 0xff1e3932);
    ink.setTextSize(size);
    ink.setFakeBoldText(green);
    c.drawText(value, x, y, ink);
  }

  void report(OutputStream out, int days) throws IOException {
    PdfDocument pdf = new PdfDocument();
    PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(595, 842, 1).create());
    Canvas c = page.getCanvas();
    c.drawColor(0xfff5f8f1);
    print(c, 40, 62, "ScrollBloom", 30, true);
    print(
        c,
        40,
        94,
        "Personal report    /    " + days + " days ending " + Plan.date(now()),
        15,
        false);
    print(c, 40, 148, "Tracked time      " + Store.duration(sum(days, 0, "used")), 19, true);
    print(
        c,
        40,
        178,
        sum(days, 0, "opens")
            + " opens     ·     "
            + sum(days, 0, "scrolls")
            + " scroll signals     ·     "
            + sum(days, 0, "blocked")
            + " blocks",
        14,
        false);
    print(
        c,
        40,
        212,
        Store.duration(sum(days, 0, "focus"))
            + " of focus    /    "
            + sum(days, 0, "breaks")
            + " breathing breaks",
        14,
        false);
    print(c, 40, 250, "Time by app", 17, true);
    for (int i = 0; i < Plan.NAMES.length; i++) {
      int x = 40 + (i / 6) * 263, y = 284 + (i % 6) * 30;
      print(c, x, y, Plan.NAMES[i], 12, false);
      print(c, x + 122, y, Store.duration(sum(days, 0, "a" + i)), 12, true);
    }
    print(c, 40, 500, "Weekly reflection", 18, true);
    int y = 537;
    String s = "";
    for (String word : p.insight(today()).split(" ")) {
      if (s.length() + word.length() > 65) {
        print(c, 40, y, s, 14, false);
        s = "";
        y += 22;
      }
      s += word + " ";
    }
    print(c, 40, y, s, 14, false);
    print(c, 40, 651, "Last forecast    " + risk(), 13, true);
    print(
        c,
        40,
        696,
        "Screen time is an estimate across selected apps. Scroll signals may include",
        12,
        false);
    print(
        c,
        40,
        715,
        "ordinary posts. The forecast is experimental and cannot diagnose behavior.",
        12,
        false);
    print(c, 40, 795, "PRIVATE   /   CREATED ON THIS DEVICE", 10, true);
    pdf.finishPage(page);
    page = pdf.startPage(new PdfDocument.PageInfo.Builder(595, 842, 2).create());
    c = page.getCanvas();
    print(c, 38, 55, "Daily activity", 23, true);
    String[] columns = {"Day", "Use", "Focus", "Opens", "Signals", "Blocks", "Bonus"};
    int[] xs = {38, 142, 218, 298, 361, 433, 501};
    for (int i = 0; i < xs.length; i++) print(c, xs[i], 95, columns[i], 11, true);
    for (int j = 0; j < days; j++) {
      long d = today() - j;
      String[] cells = {
        LocalDate.ofEpochDay(d).toString(),
        Store.duration(p.stat(d, "used")),
        Store.duration(p.stat(d, "focus")),
        "" + p.stat(d, "opens"),
        "" + p.stat(d, "scrolls"),
        "" + p.stat(d, "blocked"),
        p.stat(d, "earned") + " min"
      };
      for (int i = 0; i < xs.length; i++) print(c, xs[i], 119 + j * 22, cells[i], 10, false);
    }
    pdf.finishPage(page);
    pdf.writeTo(out);
    pdf.close();
  }

  @Override
  protected void onActivityResult(int request, int status, Intent data) {
    super.onActivityResult(request, status, data);
    if (status != RESULT_OK || data == null || data.getData() == null) return;
    try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
      if (request == 200) {
        StringBuilder csv =
            new StringBuilder(
                "day,tracked_ms,focus_ms,opens,signals,blocks,bonus_minutes,late_ms,breaks,passes,manual_ms\n");
        for (long d = today(); d > today() - 90; d--) {
          csv.append(LocalDate.ofEpochDay(d));
          for (String k :
              new String[] {
                "used", "focus", "opens", "scrolls", "blocked", "earned", "late", "breaks",
                "rescues", "manual"
              }) csv.append(",").append(p.stat(d, k));
          csv.append("\n");
        }
        out.write(csv.toString().getBytes("UTF-8"));
      } else if (request >= 101 && request <= 130) report(out, request - 100);
      notifyText("Saved");
    } catch (Exception error) {
      notifyText("This file could not be saved");
    }
  }
}
