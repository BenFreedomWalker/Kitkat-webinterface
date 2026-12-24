package com.benfreedomwalker.kitkatwebinterface;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.view.Gravity;

public class MainActivity extends Activity {
    public void onCreate(Bundle state) {
        super.onCreate(state);
        startService(new Intent(this, WebServerService.class));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(1);
        box.setGravity(Gravity.CENTER);
        box.setPadding(24, 24, 24, 24);
        TextView title = new TextView(this);
        title.setText("MSM8916 Desktop");
        title.setTextSize(24);
        TextView info = new TextView(this);
        info.setText("Desktop server starts automatically after boot.\n\nOpen http://DEVICE-IP:27183/ from another device.\n\nThe browser desktop lists installed launchable apps and provides a restricted terminal.");
        info.setTextSize(16);
        box.addView(title);
        box.addView(info);
        setContentView(box);
    }
}