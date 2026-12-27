package app.reelpause;

import android.app.*;
import android.os.*;
import android.webkit.*;
import android.content.*;
import android.provider.Settings;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.view.accessibility.AccessibilityManager;
import org.json.*;

public class Home extends Activity {
    private WebView web;
    private static final String PAGE = "file:///android_asset/index.html";
    private boolean startBreak;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        web = new WebView(this);
        web.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(web);
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setBlockNetworkLoads(true);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccess(false); // packaged android_asset URLs are still accessible
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request){
                return !request.getUrl().toString().equals(PAGE);
            }
        });
        web.addJavascriptInterface(new Local(),"Native");
        startBreak="REST".equals(getIntent().getAction());
        web.loadUrl(PAGE);
    }

    @Override protected void onNewIntent(Intent i){
        super.onNewIntent(i);
        startBreak="REST".equals(i.getAction());
    }
    @Override protected void onResume(){
        super.onResume();
        web.evaluateJavascript("window.refreshDevice && window.refreshDevice()",null);
    }
    @Override protected void onDestroy(){
        web.removeJavascriptInterface("Native");
        web.destroy();
        super.onDestroy();
    }

    final class Local {
        final SharedPreferences prefs=getSharedPreferences("local",MODE_PRIVATE);
        @JavascriptInterface public String snapshot(){
            boolean connected=false;
            AccessibilityManager manager=getSystemService(AccessibilityManager.class);
            for(AccessibilityServiceInfo a:manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
                if(getPackageName().equals(a.getResolveInfo().serviceInfo.packageName)) connected=true;
            }
            try {
                JSONObject result=new JSONObject();
                result.put("connected",connected);
                result.put("alerts",getSystemService(NotificationManager.class).areNotificationsEnabled());
                result.put("rows",ScrollService.recent(prefs,System.currentTimeMillis()));
                result.put("rest",startBreak);
                startBreak=false;
                return result.toString();
            }catch(Exception ignored){return "{}";}
        }
        @JavascriptInterface public void save(String config){
            if(config.length()<=2000) prefs.edit().putString("settings",config).apply();
        }
        @JavascriptInterface public void erase(){
            prefs.edit().remove("records").putLong("reset",System.currentTimeMillis()).apply();
            getSystemService(NotificationManager.class).cancelAll();
        }
        @JavascriptInterface public void authorize(){
            runOnUiThread(()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        }
        @JavascriptInterface public void alerts(){
            if(Build.VERSION.SDK_INT>=33) runOnUiThread(()->requestPermissions(
                new String[]{"android.permission.POST_NOTIFICATIONS"},41));
        }
    }
}
