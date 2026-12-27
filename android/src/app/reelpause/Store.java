package app.reelpause;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.*;
import android.provider.*;
import android.util.Base64;
import android.view.accessibility.AccessibilityManager;
import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.json.*;

final class Store {
  private static Plan plan;
  private static SharedPreferences prefs;

  // The activity, widget and service run on the application's main thread.
  static Plan load(Context c) {
    if (plan == null) {
      prefs = c.getSharedPreferences("bloom.v2", Context.MODE_PRIVATE);
      plan = new Plan();
      for (Map.Entry<String, ?> e : prefs.getAll().entrySet())
        plan.map.put(e.getKey(), String.valueOf(e.getValue()));
      plan.prune(System.currentTimeMillis());
    }
    plan.pending(System.currentTimeMillis());
    return plan;
  }

  static void save() {
    if (plan == null || !plan.dirty) return;
    SharedPreferences.Editor e = prefs.edit();
    Map<String, ?> prev = prefs.getAll();
    for (String k : prev.keySet()) if (!plan.map.containsKey(k)) e.remove(k);
    for (Map.Entry<String, String> row : plan.map.entrySet())
      if (!row.getValue().equals(prev.get(row.getKey()))) e.putString(row.getKey(), row.getValue());
    e.apply();
    plan.dirty = false;
  }

  static boolean connected(Context c) {
    AccessibilityManager m = c.getSystemService(AccessibilityManager.class);
    for (AccessibilityServiceInfo service :
        m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
      if (c.getPackageName().equals(service.getResolveInfo().serviceInfo.packageName)) return true;
    }
    return false;
  }

  static byte[] derive(String code, byte[] salt) throws GeneralSecurityException {
    PBEKeySpec key = new PBEKeySpec(code.toCharArray(), salt, 120000, 256);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
    } finally {
      key.clearPassword();
    }
  }

  static void newPin(Plan p, String s) throws GeneralSecurityException {
    byte[] salt = new byte[16];
    new SecureRandom().nextBytes(salt);
    p.set("pin", Base64.encodeToString(derive(s, salt), Base64.NO_WRAP));
    p.set("salt", Base64.encodeToString(salt, Base64.NO_WRAP));
  }

  static boolean verify(Plan p, String s, long now) throws GeneralSecurityException {
    if (p.num("failUntil") > now) return false;
    boolean ok =
        MessageDigest.isEqual(
            derive(s, Base64.decode(p.str("salt"), 0)), Base64.decode(p.str("pin"), 0));
    if (!ok) p.set("failUntil", now + 5000);
    return ok;
  }

  static String duration(long ms) {
    long s = ms / 1000;
    if (s >= 3600) return s / 3600 + "h " + s % 3600 / 60 + "m";
    return s >= 60 ? s / 60 + "m " + s % 60 + "s" : Math.max(0, s) + "s";
  }

  static String clock(long ms) {
    long s = Math.max(0, (ms + 999) / 1000);
    return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
  }

  static String deadline(long ms) {
    return new java.text.SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        .format(new Date(ms));
  }
}
