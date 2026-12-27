package app.reelpause;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;

abstract class Screen extends Activity {
  Plan p;
  LinearLayout root, body;
  ScrollView scroll;
  int ink, muted, paper, card, mint, accent, soft, peach;
  boolean dark;
  final Handler handler = new Handler(Looper.getMainLooper());

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  long now() {
    return System.currentTimeMillis();
  }

  long today() {
    return Plan.day(now());
  }

  void notifyText(String s) {
    Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
  }

  GradientDrawable shape(int color, int r) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(dp(r));
    return g;
  }

  void pad(View v, int x, int y) {
    v.setPadding(dp(x), dp(y), dp(x), dp(y));
  }

  LinearLayout layout(boolean horizontal) {
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    if (horizontal) v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  <T extends View> T add(LinearLayout parent, T child, int top) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    if (parent.getOrientation() == LinearLayout.HORIZONTAL) {
      lp.width = 0;
      lp.weight = 1;
      if (parent.getChildCount() > 0) lp.leftMargin = dp(7);
    }
    lp.topMargin = dp(top);
    parent.addView(child, lp);
    return child;
  }

  LinearLayout row(LinearLayout parent, int top) {
    return add(parent, layout(true), top);
  }

  LinearLayout panel(LinearLayout parent, int color) {
    LinearLayout v = add(parent, layout(false), 14);
    v.setBackground(shape(color, 20));
    pad(v, 17, 16);
    return v;
  }

  LinearLayout panel() {
    return panel(body, card);
  }

  TextView text(LinearLayout to, String s, int size, int tone, boolean bold, int gap) {
    TextView v = add(to, new TextView(this), gap);
    v.setText(s);
    v.setTextSize(size);
    v.setTextColor(tone);
    v.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
    v.setLetterSpacing(size >= 23 ? -.035f : 0);
    v.setLineSpacing(dp(1), 1f);
    return v;
  }

  TextView title(LinearLayout a, String s) {
    return text(a, s, 19, ink, true, 0);
  }

  TextView sub(LinearLayout a, String s) {
    return text(a, s, 14, muted, false, 6);
  }

  void heading(String h, String desc) {
    text(body, h, 29, ink, true, 4);
    sub(body, desc);
  }

  TextView button(LinearLayout a, String s, boolean primary, Runnable action) {
    TextView b = text(a, s, 14, primary ? paper : accent, true, 11);
    b.setGravity(Gravity.CENTER);
    b.setMinHeight(dp(47));
    pad(b, 10, 12);
    b.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x3347b58d),
            shape(primary ? accent : mint, 18),
            null));
    b.setOnClickListener(v -> action.run());
    b.setFocusable(true);
    return b;
  }

  TextView stats(LinearLayout r, String head, String label) {
    LinearLayout l = add(r, layout(false), 0);
    TextView result = text(l, head, 21, ink, true, 0);
    text(l, label, 12, muted, false, 2);
    return result;
  }

  AlertDialog.Builder dialog(String title) {
    return new AlertDialog.Builder(
            this,
            dark
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert)
        .setTitle(title);
  }

  void confirm(String title, String message, String yes, Runnable action) {
    dialog(title)
        .setMessage(message)
        .setPositiveButton(yes, (d, i) -> action.run())
        .setNegativeButton("Cancel", null)
        .show();
  }

  void pin(boolean create, Runnable next) {
    EditText et = new EditText(this);
    et.setHint("6 digits");
    et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    pad(et, 24, 14);
    et.setTextColor(ink);
    et.setHintTextColor(muted);
    dialog(create ? "Accountability PIN" : "Enter your PIN")
        .setView(et)
        .setMessage(
            create
                ? "Ask a trusted person to choose six digits. Removing a forgotten PIN takes 24"
                      + " hours. Android settings remain available."
                : "This protects rule changes and the in-app recovery option.")
        .setPositiveButton(
            create ? "Save" : "Verify",
            (d, i) -> {
              String code = et.getText().toString();
              if (!code.matches("[0-9]{6}")) {
                notifyText("Enter exactly six digits");
                return;
              }
              try {
                if (create) Store.newPin(p, code);
                else if (!Store.verify(p, code, now())) {
                  Store.save();
                  notifyText("Check the PIN and wait five seconds");
                  return;
                }
                Store.save();
                next.run();
              } catch (Exception error) {
                notifyText("PIN unavailable on this device");
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void guarded(Runnable ok) {
    if (!p.str("pin").isEmpty()) pin(false, ok);
    else ok.run();
  }

  void base() {
    p = Store.load(this);
    dark =
        p.get("theme") == 2
            || p.get("theme") == 0
                && (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
    ink = dark ? 0xffe2f7e9 : 0xff153d31;
    muted = dark ? 0xffa7c7b8 : 0xff516c60;
    paper = dark ? 0xff0f241f : 0xfff6f8f3;
    card = dark ? 0xff19352c : 0xffffffff;
    mint = dark ? 0xff264b3d : 0xffe4f2e7;
    accent = dark ? 0xffbef29c : 0xff11563e;
    soft = dark ? 0xff203d32 : 0xffedf4e9;
    peach = dark ? 0xfff7c58e : 0xff985415;
    getWindow().setStatusBarColor(paper);
    getWindow().setNavigationBarColor(paper);
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            dark
                ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    root = layout(false);
    root.setBackgroundColor(paper);
    root.setFitsSystemWindows(true);
    setContentView(root);
    LinearLayout bar = row(root, 0);
    pad(bar, 19, 13);
    ImageView mark = new ImageView(this);
    mark.setImageResource(R.drawable.mark);
    bar.addView(mark, dp(33), dp(33));
    TextView brand = text(bar, "ScrollBloom", 21, ink, true, 0);
    brand.setLetterSpacing(-.045f);
    TextView level = new TextView(this);
    level.setText(Plan.LEVELS[p.rule("level")]);
    pad(level, 12, 5);
    level.setTextColor(accent);
    level.setTextSize(12);
    level.setBackground(shape(mint, 20));
    bar.addView(level);
    scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    scroll.setVerticalScrollBarEnabled(false);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    body = layout(false);
    body.setPadding(dp(18), dp(3), dp(18), dp(26));
    scroll.addView(body, -1, -2);
  }

  @Override
  protected void onPause() {
    Store.save();
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    super.onDestroy();
  }
}
