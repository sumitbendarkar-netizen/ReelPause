package app.reelpause;

import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.content.*;
import android.view.accessibility.AccessibilityEvent;
import java.io.*;
import java.util.*;
import org.json.*;

public final class ScrollService extends AccessibilityService {
    static final String CHANNEL="breaks";
    final ArrayDeque<Long> times=new ArrayDeque<>();
    final double[] weights=new double[6];
    double bias,threshold;
    long start,last,quiet,reset;
    String source="";
    int events,prompts;
    SharedPreferences prefs;
    NotificationManager notifications;

    @Override protected void onServiceConnected(){
        prefs=getSharedPreferences("local",MODE_PRIVATE);
        notifications=getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL,"Break reminders",NotificationManager.IMPORTANCE_HIGH));
        try(InputStream in=getAssets().open("model.json")){
            JSONObject model=new JSONObject(new Scanner(in,"UTF-8").useDelimiter("\\A").next());
            bias=model.getDouble("bias");
            threshold=model.getDouble("threshold");
            for(int j=0;j<6;j++)weights[j]=model.getJSONArray("weights").getDouble(j);
        }catch(Exception e){disableSelf();}
    }
    static JSONArray recent(SharedPreferences prefs,long now)throws JSONException{
        JSONArray stored=new JSONArray(prefs.getString("records","[]")), kept=new JSONArray();
        for(int i=0;i<stored.length() && kept.length()<500;i++){
            JSONObject item=stored.getJSONObject(i);
            if(now-item.getLong("at")<30L*86400000)kept.put(item);
        }
        if(kept.length()!=stored.length())prefs.edit().putString("records",kept.toString()).apply();
        return kept;
    }
    public void onInterrupt(){times.clear();source="";}
    public void onAccessibilityEvent(AccessibilityEvent e){
        if(prefs==null||e.getEventType()!=AccessibilityEvent.TYPE_VIEW_SCROLLED)return;
        String app;
        switch(String.valueOf(e.getPackageName())){
            case "com.instagram.android":app="Instagram";break;
            case "com.google.android.youtube":app="YouTube";break;
            case "com.zhiliaoapp.musically":app="TikTok";break;
            default:return;
        }
        try{
            JSONObject cfg=new JSONObject(prefs.getString("settings","{}"));
            long now=System.currentTimeMillis();
            if(!cfg.optBoolean(app,false)||now<cfg.optLong("suspend",0)){onInterrupt();return;}
            long version=prefs.getLong("reset",0);
            if(!app.equals(source)||now-last>45000||now<last||reset!=version){
                reset=version;source=app;start=now;last=0;events=prompts=0;times.clear();quiet=0;
            }
            if(now-last<800)return;
            last=now;events++;times.add(now);
            while(!times.isEmpty()&&now-times.peekFirst()>=50000)times.removeFirst();
            int[] bins=new int[5];
            for(long t:times){
                int k=4-(int)((now-t)/10000);
                bins[k]=Math.min(10,bins[k]+1);
            }
            long elapsed=now-start;
            boolean early=cfg.optBoolean("early",true);
            double prob=elapsed<50000?-1:Forecast.predict(bins,weights,bias);
            boolean limit=elapsed>=cfg.optInt("limit",10)*60000L;
            boolean rapid=bins[3]+bins[4]>=8;
            if(now>=quiet && (limit||early&&(rapid||prob>=threshold)) && notifications.areNotificationsEnabled()){
                String reason=limit?"Your session limit is up.":rapid?"You’re scrolling quickly.":"Your scrolling streak may continue.";
                Intent launch=new Intent(this,Home.class).setAction("REST").setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
                PendingIntent intent=PendingIntent.getActivity(this,0,launch,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
                Notification prompt=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.mark)
                    .setContentTitle(reason).setContentText("Tap to take a short breathing break.").setAutoCancel(true)
                    .setContentIntent(intent).build();
                notifications.notify(7,prompt);
                prompts++;quiet=now+120000;
            }
            if(events<2)return;
            JSONArray kept=recent(prefs,now);
            if(kept.length()>0&&kept.getJSONObject(0).getLong("at")==start) kept.remove(0);
            JSONObject row=new JSONObject().put("at",start).put("seconds",Math.round(elapsed/1000.0))
                .put("source",app).put("events",events).put("prompts",prompts).put("prob",prob);
            JSONArray out=new JSONArray().put(row);
            for(int i=0;i<kept.length()&&i<499;i++)out.put(kept.get(i));
            prefs.edit().putString("records",out.toString()).apply();
        }catch(JSONException|SecurityException ignored){onInterrupt();}
    }
}
