package app.scrollbloom.fixture;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;

public class Feed extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);
        TextView lines=new TextView(this);
        StringBuilder items=new StringBuilder();
        for(int i=0;i<600;i++)items.append("Feed example ").append(i).append("\n\n");
        lines.setTextSize(28);lines.setText(items);scroll.addView(lines);setContentView(scroll);
    }
}
