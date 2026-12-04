package com.deadmanrocking.dawtutor;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Floating mic bubble, caption strip and long-press menu drawn over the DAW. Main thread only. */
final class Overlay {

    enum State { IDLE, LISTENING, THINKING, SPEAKING, QUIET }

    interface Actions {
        void onBubbleTap();
        void onDonePressed();
        void onWhatsThis();
        void onRepeat();
        void onToggleHandsFree();
        void onEnd();
    }

    private final Context ctx;
    private final WindowManager wm;
    private final Actions actions;
    private final Handler main = new Handler(Looper.getMainLooper());

    private TextView bubble;
    private WindowManager.LayoutParams bubbleLp;
    private TextView caption;
    private WindowManager.LayoutParams captionLp;
    private LinearLayout menu;
    private WindowManager.LayoutParams menuLp;
    private TextView handsFreeItem;
    private boolean captionAttached, menuAttached;
    private State state = State.IDLE;
    private final Runnable hideCaption = this::hideCaption;

    Overlay(Context ctx, Actions actions) {
        this.ctx = ctx;
        this.actions = actions;
        this.wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                ctx.getResources().getDisplayMetrics()));
    }

    private static WindowManager.LayoutParams baseLp(int w, int h) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        return lp;
    }

    void show(boolean handsFree) {
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        int size = dp(62);

        bubble = new TextView(ctx);
        bubble.setGravity(Gravity.CENTER);
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        bubble.setTextColor(Color.WHITE);
        bubble.setElevation(dp(6));
        bubbleLp = baseLp(size, size);
        bubbleLp.x = dm.widthPixels - size - dp(8);
        bubbleLp.y = dm.heightPixels / 3;
        bubble.setOnTouchListener(new DragTouch());
        wm.addView(bubble, bubbleLp);
        setState(State.IDLE);

        caption = new TextView(ctx);
        caption.setTextColor(Color.WHITE);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        caption.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable cbg = new GradientDrawable();
        cbg.setColor(0xE6101018);
        cbg.setCornerRadius(dp(14));
        caption.setBackground(cbg);
        caption.setOnClickListener(v -> hideCaption());
        captionLp = baseLp(dm.widthPixels - dp(24), WindowManager.LayoutParams.WRAP_CONTENT);
        captionLp.x = dp(12);
        captionLp.y = dp(56);

        buildMenu(handsFree);
    }

    private void buildMenu(boolean handsFree) {
        menu = new LinearLayout(ctx);
        menu.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0181822);
        bg.setCornerRadius(dp(14));
        menu.setBackground(bg);
        menu.setPadding(dp(6), dp(6), dp(6), dp(6));
        menu.addView(menuItem("\u2714  Check my screen", v -> { hideMenu(); actions.onDonePressed(); }));
        menu.addView(menuItem("?  What's this?", v -> { hideMenu(); actions.onWhatsThis(); }));
        menu.addView(menuItem("Repeat last", v -> { hideMenu(); actions.onRepeat(); }));
        handsFreeItem = menuItem("", v -> { actions.onToggleHandsFree(); });
        setHandsFreeLabel(handsFree);
        menu.addView(handsFreeItem);
        menu.addView(menuItem("Show last caption", v -> { hideMenu(); reshowCaption(); }));
        menu.addView(menuItem("End tutor", v -> { hideMenu(); actions.onEnd(); }));
        menu.addView(menuItem("Close menu", v -> hideMenu()));
        menuLp = baseLp(dp(240), WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private TextView menuItem(String label, View.OnClickListener l) {
        TextView t = new TextView(ctx);
        t.setText(label);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        t.setOnClickListener(l);
        return t;
    }

    void setHandsFreeLabel(boolean on) {
        if (handsFreeItem != null) handsFreeItem.setText("Hands-free: " + (on ? "ON" : "OFF"));
    }

    void setState(State s) {
        state = s;
        if (bubble == null) return;
        int color;
        String glyph;
        switch (s) {
            case LISTENING: color = 0xFFE53935; glyph = "●"; break;        // red dot
            case THINKING:  color = 0xFFF9A825; glyph = "⋯"; break;        // ...
            case SPEAKING:  color = 0xFF2E7D32; glyph = "🔊"; break;  // speaker
            case QUIET:     color = 0xFF616161; glyph = "🤫"; break;  // shush
            default:        color = 0xFF5E35B1; glyph = "🎙"; break;  // studio mic
        }
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(dp(2), 0x80FFFFFF);
        bubble.setBackground(d);
        bubble.setText(glyph);
        bubble.setAlpha(1f);
        bubble.setScaleX(1f);
        bubble.setScaleY(1f);
    }

    State state() { return state; }

    void setLevel(float level01) {
        if (bubble == null || state != State.LISTENING) return;
        float s = 1f + Math.min(0.35f, level01 * 1.2f);
        bubble.setScaleX(s);
        bubble.setScaleY(s);
    }

    private String lastCaption = "";

    void showCaption(String text, long ms) {
        if (caption == null || text == null || text.isEmpty()) return;
        lastCaption = text;
        caption.setText(text);
        if (!captionAttached) {
            try { wm.addView(caption, captionLp); captionAttached = true; } catch (Throwable ignored) { }
        }
        main.removeCallbacks(hideCaption);
        if (ms > 0) main.postDelayed(hideCaption, ms);
    }

    private void reshowCaption() {
        if (!lastCaption.isEmpty()) showCaption(lastCaption, 12000);
    }

    void hideCaption() {
        main.removeCallbacks(hideCaption);
        if (captionAttached) {
            try { wm.removeView(caption); } catch (Throwable ignored) { }
            captionAttached = false;
        }
    }

    private void toggleMenu() {
        if (menuAttached) { hideMenu(); return; }
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        int mw = dp(240);
        menuLp.x = bubbleLp.x > dm.widthPixels / 2 ? Math.max(0, bubbleLp.x - mw - dp(8))
                : bubbleLp.x + dp(70);
        menuLp.y = Math.max(0, bubbleLp.y - dp(40));
        try { wm.addView(menu, menuLp); menuAttached = true; } catch (Throwable ignored) { }
    }

    void hideMenu() {
        if (menuAttached) {
            try { wm.removeView(menu); } catch (Throwable ignored) { }
            menuAttached = false;
        }
    }

    void remove() {
        hideMenu();
        hideCaption();
        if (bubble != null) {
            try { wm.removeView(bubble); } catch (Throwable ignored) { }
            bubble = null;
        }
    }

    /** Drag to move, tap to talk, long-press for the menu. */
    private final class DragTouch implements View.OnTouchListener {
        private float downRawX, downRawY;
        private int startX, startY;
        private boolean moved, longFired;
        private final int slop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        private final Runnable longPress = () -> { longFired = true; toggleMenu(); };

        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRawX = e.getRawX(); downRawY = e.getRawY();
                    startX = bubbleLp.x; startY = bubbleLp.y;
                    moved = false; longFired = false;
                    main.postDelayed(longPress, 550);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downRawX, dy = e.getRawY() - downRawY;
                    if (!moved && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                        moved = true;
                        main.removeCallbacks(longPress);
                    }
                    if (moved) {
                        bubbleLp.x = startX + (int) dx;
                        bubbleLp.y = startY + (int) dy;
                        try { wm.updateViewLayout(bubble, bubbleLp); } catch (Throwable ignored) { }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    main.removeCallbacks(longPress);
                    if (!moved && !longFired) {
                        hideMenu();
                        actions.onBubbleTap();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    main.removeCallbacks(longPress);
                    return true;
            }
            return false;
        }
    }

}
