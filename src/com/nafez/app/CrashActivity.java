package com.nafez.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.text.method.ScrollingMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

// shows the crash text so it can be read or copied, nothing else
public class CrashActivity extends Activity {
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        final String trace = getIntent() != null ? getIntent().getStringExtra("trace") : "?";
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setPadding(24, 40, 24, 24);

        TextView title = new TextView(this);
        title.setText("حصل خطأ في نفذ");
        title.setTextSize(20);
        title.setTextColor(0xFFD0473E);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("انسخ النص ده وابعته");
        hint.setTextSize(13);
        hint.setTextColor(0xFF444444);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 8, 0, 16);
        root.addView(hint);

        final TextView tv = new TextView(this);
        tv.setText(trace);
        tv.setTextSize(11);
        tv.setTextColor(0xFF111111);
        tv.setTextIsSelectable(true);
        tv.setMovementMethod(new ScrollingMovementMethod());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(tv, lp);

        Button copy = new Button(this);
        copy.setText("انسخ");
        copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("nafez crash", tv.getText().toString()));
                } catch (Throwable ig) {
                }
            }
        });
        root.addView(copy);

        setContentView(root);
    }
}
