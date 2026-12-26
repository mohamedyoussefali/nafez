package com.nafez.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

// Floating technical-support button: sits above every screen, can be dragged
// anywhere and remembers where it was left, and opens a popup with the support
// numbers. The numbers live in assets/support.json only.
public final class Support {

    private static final int RED = 0xFFD0473E;      // the app's primary red
    private static final int RED_DARK = 0xFFC2381F;

    private Support() { }

    public static List<String[]> numbers(Activity a) {
        List<String[]> out = new ArrayList<String[]>();
        try {
            InputStream in = a.getAssets().open("support.json");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
            JSONArray arr = o.optJSONArray("support");
            for (int i = 0; arr != null && i < arr.length(); i++) {
                JSONObject s = arr.getJSONObject(i);
                String phone = s.optString("phone", "");
                String wa = s.optString("whatsapp", "");
                if (phone.length() == 0) continue;
                out.add(new String[]{phone, wa, s.optString("label", "الدعم الفني")});
            }
        } catch (Throwable ig) {
        }
        return out;
    }

    // Puts the button above the activity content, once, for every screen.
    private static Fab fabRef;

    /** the home hides the floating button because it sits on top of the category cards */
    public static void setVisible(boolean v) {
        if (fabRef == null) return;
        fabRef.setVisibility(v ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    public static void open(Activity a) {
        popup(a, numbers(a));
    }

    public static void install(Activity a, final FrameLayout content) {
        try {
            final List<String[]> nums = numbers(a);
            final SharedPreferences prefs = a.getSharedPreferences("nafez", Context.MODE_PRIVATE);

            // the button goes on the window itself, above everything the screens draw
            ViewGroup outer = (ViewGroup) a.getWindow().getDecorView();

            final Fab fab = new Fab(a);
            fabRef = fab;
            if (Build.VERSION.SDK_INT >= 21) fab.setElevation(dp(a, 8));

            final int w = (int) dp(a, 58);
            final int h = (int) dp(a, 58);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
            lp.gravity = Gravity.BOTTOM | Gravity.END;
            lp.setMargins(0, 0, (int) dp(a, 16), (int) dp(a, 76));
            outer.addView(fab, lp);
            fab.bringToFront();

            // where the user left it last time
            if (prefs.contains("fabX") && prefs.contains("fabY")) {
                fab.post(new Runnable() {
                    public void run() {
                        float x = prefs.getFloat("fabX", -1);
                        float y = prefs.getFloat("fabY", -1);
                        if (x < 0 || y < 0) return;
                        View p = (View) fab.getParent();
                        if (p == null) return;
                        x = Math.max(0, Math.min(x, p.getWidth() - fab.getWidth()));
                        y = Math.max(0, Math.min(y, p.getHeight() - fab.getHeight()));
                        fab.setX(x);
                        fab.setY(y);
                    }
                });
            }

            fab.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    popup(a, nums);
                }
            });
            fab.setOnTouchListener(new View.OnTouchListener() {
                float downX, downY;
                float startX, startY;
                boolean moved;
                public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            downX = e.getRawX(); downY = e.getRawY();
                            startX = v.getX(); startY = v.getY();
                            moved = false;
                            return true;
                        case MotionEvent.ACTION_MOVE: {
                            float dx = e.getRawX() - downX;
                            float dy = e.getRawY() - downY;
                            if (Math.abs(dx) > dp(a, 14) || Math.abs(dy) > dp(a, 14)) moved = true;
                            if (!moved) return true;
                            View p = (View) v.getParent();
                            float nx = Math.max(0, Math.min(startX + dx, p.getWidth() - v.getWidth()));
                            float ny = Math.max(0, Math.min(startY + dy, p.getHeight() - v.getHeight()));
                            v.setX(nx);
                            v.setY(ny);
                            return true;
                        }
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL:
                            if (moved) {
                                prefs.edit().putFloat("fabX", v.getX()).putFloat("fabY", v.getY()).apply();
                                return true;
                            }
                            popup(a, nums);
                            return true;
                    }
                    return false;
                }
            });

            // a slow, quiet pulse
            final android.animation.ObjectAnimator pulse = android.animation.ObjectAnimator
                    .ofFloat(fab, "scaleX", 1f, 1.06f);
            pulse.setDuration(1100);
            pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pulse.setInterpolator(new AccelerateDecelerateInterpolator());
            final android.animation.ObjectAnimator pulseY = android.animation.ObjectAnimator
                    .ofFloat(fab, "scaleY", 1f, 1.06f);
            pulseY.setDuration(1100);
            pulseY.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            pulseY.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pulseY.setInterpolator(new AccelerateDecelerateInterpolator());
            fab.post(new Runnable() {
                public void run() {
                    pulse.start();
                    pulseY.start();
                }
            });

        } catch (Throwable ig) {
        }
    }

    static float dp(Activity a, float v) {
        return v * a.getResources().getDisplayMetrics().density;
    }

    public static void popup(final Activity a, List<String[]> nums) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) dp(a, 18);
        box.setPadding(pad, pad, pad, pad);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        TextView title = new TextView(a);
        title.setText("الدعم الفني");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFF12173A);
        box.addView(title);

        TextView sub = new TextView(a);
        sub.setText("اتصل بينا أو كلّمنا على واتساب");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setTextColor(0xFF5A6180);
        sub.setPadding(0, (int) dp(a, 4), 0, (int) dp(a, 10));
        box.addView(sub);

        if (nums.isEmpty()) {
            TextView none = new TextView(a);
            none.setText("أرقام الدعم هتتضاف");
            none.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            box.addView(none);
        }

        for (final String[] row : nums) {
            LinearLayout line = new LinearLayout(a);
            line.setOrientation(LinearLayout.VERTICAL);
            line.setPadding(0, (int) dp(a, 10), 0, (int) dp(a, 6));

            TextView num = new TextView(a);
            num.setText(row[0]);
            num.setSingleLine(true);
            num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            num.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            num.setTextColor(0xFF12173A);
            num.setGravity(Gravity.CENTER);
            line.addView(num);

            LinearLayout acts = new LinearLayout(a);
            acts.setOrientation(LinearLayout.HORIZONTAL);
            acts.setGravity(Gravity.CENTER);
            acts.setPadding(0, (int) dp(a, 8), 0, 0);

            TextView call = pill(a, "اتصال", RED_DARK);
            call.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + row[0]));
                        a.startActivity(i);
                    } catch (Throwable ig) {
                    }
                }
            });
            acts.addView(call);

            TextView wa = pill(a, "واتساب", 0xFF1FA855);
            final String waNumber = row[1];
            wa.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + waNumber));
                        a.startActivity(i);
                    } catch (Throwable ig) {
                    }
                }
            });
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gp.setMargins((int) dp(a, 6), 0, (int) dp(a, 6), 0);
            acts.addView(wa, gp);

            line.addView(acts);
            box.addView(line);
        }

        AlertDialog.Builder b = new AlertDialog.Builder(a);
        b.setView(box);
        b.setNegativeButton("إغلاق", null);
        final AlertDialog dlg = b.create();
        dlg.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            public void onShow(android.content.DialogInterface di) {
                try {
                    int w = (int) (a.getResources().getDisplayMetrics().widthPixels * 0.92);
                    dlg.getWindow().setLayout(w, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                } catch (Throwable ig) {
                }
            }
        });
        dlg.show();
    }

    static TextView pill(Activity a, String text, int color) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setGravity(Gravity.CENTER);
        t.setPadding((int) dp(a, 14), (int) dp(a, 9), (int) dp(a, 14), (int) dp(a, 9));
        t.setMinWidth((int) dp(a, 74));
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(a, 20));
        t.setBackground(g);
        return t;
    }

    // A round support button with a headset drawn as vectors, so it stays sharp
    // at any size and any screen density.
    static final class Fab extends android.widget.Button {
        private final Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        Fab(Context c) {
            super(c);
            setBackground(null);
            setClickable(true);
            setFocusable(false);
            circle.setColor(RED);
            line.setColor(Color.WHITE);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(dp2(c, 2.4f));
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeJoin(Paint.Join.ROUND);
            fill.setColor(Color.WHITE);
            fill.setStyle(Paint.Style.FILL);
        }

        static float dp2(Context c, float v) {
            return v * c.getResources().getDisplayMetrics().density;
        }

        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float R = Math.min(w, h) / 2f;
            cv.drawCircle(cx, cy, R - dp2(getContext(), 1f), circle);

            float bandR = R * 0.44f;
            RectF band = new RectF(cx - bandR, cy - bandR * 1.05f, cx + bandR, cy + bandR * 1.05f);
            cv.drawArc(band, 190, 160, false, line);

            // ear cups at the two ends of the band
            float cupW = R * 0.17f, cupH = R * 0.30f;
            float cupY = cy - cupH * 0.12f;
            cv.drawRoundRect(new RectF(cx - bandR - cupW * 0.62f, cupY, cx - bandR + cupW * 0.38f, cupY + cupH),
                    cupW * 0.5f, cupW * 0.5f, fill);
            cv.drawRoundRect(new RectF(cx + bandR - cupW * 0.38f, cupY, cx + bandR + cupW * 0.62f, cupY + cupH),
                    cupW * 0.5f, cupW * 0.5f, fill);

            // mic boom from the left cup, ending in a small dot
            Path boom = new Path();
            float bx = cx - bandR - cupW * 0.1f, by = cupY + cupH;
            boom.moveTo(bx, by);
            boom.quadTo(bx - R * 0.02f, cy + R * 0.42f, cx - R * 0.30f, cy + R * 0.40f);
            line.setStrokeWidth(dp2(getContext(), 2.0f));
            cv.drawPath(boom, line);
            cv.drawCircle(cx - R * 0.30f, cy + R * 0.40f, R * 0.075f, fill);
        }
    }
}
