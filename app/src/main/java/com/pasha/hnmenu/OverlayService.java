package com.pasha.hnmenu;

import android.animation.ObjectAnimator;
import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;

public class OverlayService extends Service implements Bridge.Listener {
    static final int GREEN = Color.parseColor("#39FF14"), BG = Color.parseColor("#EE0B140B");
    WindowManager wm; Bridge bridge; Handler ui = new Handler(Looper.getMainLooper());
    ImageView icon; LinearLayout menu; EspView esp; TextView status;
    WindowManager.LayoutParams iconLp, menuLp;

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    int type() { return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY; }
    WindowManager.LayoutParams lp(int w, int h, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, type(), flags, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START; return p;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (wm != null) return START_STICKY;
        NotificationChannel ch = new NotificationChannel("hn", "HN Menu", NotificationManager.IMPORTANCE_MIN);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        startForeground(1, new Notification.Builder(this, "hn").setContentTitle("HN Menu работает")
                .setSmallIcon(android.R.drawable.ic_menu_view).build());
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        bridge = new Bridge(this); bridge.start();
        buildEsp(); buildMenu(); buildIcon(); welcome();
        return START_STICKY;
    }

    void buildEsp() {
        esp = new EspView(this);
        wm.addView(esp, lp(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS));
    }

    void buildIcon() {
        icon = new ImageView(this);
        icon.setImageResource(R.drawable.menu_icon);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable ring = new GradientDrawable(); ring.setShape(GradientDrawable.OVAL); ring.setStroke(dp(3), GREEN);
        icon.setBackground(ring); icon.setClipToOutline(true);
        icon.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        iconLp = lp(dp(56), dp(56), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        iconLp.x = dp(12); iconLp.y = dp(120);
        icon.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy; float tx, ty; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN: sx = iconLp.x; sy = iconLp.y; tx = e.getRawX(); ty = e.getRawY(); moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - tx, dy = e.getRawY() - ty;
                        if (Math.abs(dx) + Math.abs(dy) > dp(8)) moved = true;
                        if (moved) { iconLp.x = (int) (sx + dx); iconLp.y = (int) (sy + dy); wm.updateViewLayout(icon, iconLp); }
                        return true;
                    case MotionEvent.ACTION_UP: if (!moved) openMenu(); return true;
                }
                return false;
            }
        });
        wm.addView(icon, iconLp);
        ObjectAnimator a = ObjectAnimator.ofFloat(icon, "alpha", 1f, .75f, 1f); a.setDuration(2000); a.setRepeatCount(-1); a.start();
    }

    void buildMenu() {
        menu = new LinearLayout(this); menu.setOrientation(LinearLayout.VERTICAL); menu.setPadding(dp(16), dp(14), dp(16), dp(10));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(BG); bg.setCornerRadius(dp(18)); bg.setStroke(dp(2), GREEN);
        menu.setBackground(bg);

        TextView title = text("☣ HELLO NEIGHBOR MENU", 16, GREEN, true); title.setGravity(Gravity.CENTER);
        menu.addView(title);
        status = text("● ожидание игры…", 11, Color.parseColor("#FFB020"), false); status.setGravity(Gravity.CENTER);
        menu.addView(status);

        menu.addView(sw("ESP — подсветка соседа", on -> { bridge.esp = on; if (!on) esp.clear(); bridge.push(); }));
        menu.addView(sw("Бессмертие", on -> { bridge.god = on; bridge.push(); }));
        menu.addView(sw("Noclip — полёт сквозь стены", on -> { bridge.noclip = on; bridge.push(); }));

        TextView sp = text("Скорость полёта: 6", 13, Color.WHITE, false); sp.setPadding(0, dp(8), 0, 0); menu.addView(sp);
        SeekBar sb = new SeekBar(this); sb.setMax(30); sb.setProgress(6);
        sb.getProgressDrawable().setColorFilter(GREEN, PorterDuff.Mode.SRC_IN); sb.getThumb().setColorFilter(GREEN, PorterDuff.Mode.SRC_IN);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean u) { v = Math.max(1, v); sp.setText("Скорость полёта: " + v); bridge.speed = v; bridge.push(); }
            public void onStartTrackingTouch(SeekBar s) {} public void onStopTrackingTouch(SeekBar s) {}
        });
        menu.addView(sb);

        // крестик в левом нижнем углу
        FrameLayout bottom = new FrameLayout(this);
        TextView close = text("✕", 20, Color.WHITE, true); close.setGravity(Gravity.CENTER);
        GradientDrawable cb = new GradientDrawable(); cb.setShape(GradientDrawable.OVAL); cb.setColor(Color.parseColor("#D32F2F"));
        close.setBackground(cb); close.setOnClickListener(v -> closeMenu());
        bottom.addView(close, new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.START | Gravity.BOTTOM));
        TextView ver = text("by pasha · v1.0", 10, Color.GRAY, false);
        bottom.addView(ver, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.BOTTOM));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(48)); bl.topMargin = dp(10);
        menu.addView(bottom, bl);

        menuLp = lp(dp(270), -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        menuLp.x = dp(80); menuLp.y = dp(90);
        menu.setVisibility(View.GONE);
        wm.addView(menu, menuLp);
    }

    interface OnToggle { void run(boolean on); }
    Switch sw(String label, OnToggle t) {
        Switch s = new Switch(this); s.setText(label); s.setTextColor(Color.WHITE); s.setTextSize(14); s.setPadding(0, dp(8), 0, dp(8));
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(GREEN));
        s.setTrackTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#2E7D32")));
        s.setOnCheckedChangeListener((b, on) -> t.run(on)); return s;
    }
    TextView text(String s, int sz, int c, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sz); t.setTextColor(c);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD); return t;
    }

    void openMenu() { menu.setAlpha(0); menu.setVisibility(View.VISIBLE); menu.animate().alpha(1).setDuration(180).start(); }
    void closeMenu() { menu.animate().alpha(0).setDuration(150).withEndAction(() -> menu.setVisibility(View.GONE)).start(); }

    void welcome() {
        TextView w = text("Welcome pasha srati", 22, GREEN, true); w.setGravity(Gravity.CENTER);
        w.setShadowLayer(12, 0, 0, GREEN); w.setPadding(dp(24), dp(14), dp(24), dp(14));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(Color.parseColor("#CC000000")); bg.setCornerRadius(dp(16)); bg.setStroke(dp(2), GREEN);
        w.setBackground(bg);
        WindowManager.LayoutParams p = lp(-2, -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL; p.y = dp(40);
        w.setAlpha(0); w.setTranslationY(-dp(30)); wm.addView(w, p);
        w.animate().alpha(1).translationY(0).setDuration(500).withEndAction(() ->
            ui.postDelayed(() -> w.animate().alpha(0).setDuration(600).withEndAction(() -> wm.removeView(w)).start(), 2500)).start();
    }

    @Override public void onNeighbor(float x, float y, boolean vis) { ui.post(() -> { if (bridge.esp) esp.set(x, y, vis); }); }
    @Override public void onConnection(boolean c) {
        ui.post(() -> { status.setText(c ? "● подключено к игре" : "● ожидание игры…"); status.setTextColor(c ? GREEN : Color.parseColor("#FFB020")); });
    }

    @Override public void onDestroy() {
        if (bridge != null) bridge.stop();
        for (View v : new View[]{icon, menu, esp}) try { wm.removeView(v); } catch (Exception ignored) {}
        super.onDestroy();
    }

    /** Рисует рамку и подпись над соседом */
    static class EspView extends View {
        float x, y; boolean vis; long t; Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        EspView(Context c) { super(c); p.setStyle(Paint.Style.STROKE); p.setColor(Color.RED); p.setStrokeWidth(4);
            tp.setColor(Color.RED); tp.setTextSize(34); tp.setTypeface(Typeface.DEFAULT_BOLD); tp.setTextAlign(Paint.Align.CENTER); }
        void set(float x, float y, boolean v) { this.x = x; this.y = y; vis = v; t = SystemClock.uptimeMillis(); invalidate(); }
        void clear() { vis = false; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (!vis || SystemClock.uptimeMillis() - t > 500) return;
            float h = getHeight() * 0.32f, w = h * 0.55f, cy = getHeight() - y; // Unity: y снизу
            c.drawRect(x - w / 2, cy - h / 2, x + w / 2, cy + h / 2, p);
            c.drawText("СОСЕД", x, cy - h / 2 - 12, tp);
            Paint l = new Paint(p); l.setStrokeWidth(2); c.drawLine(getWidth() / 2f, 0, x, cy - h / 2, l);
        }
    }
}
