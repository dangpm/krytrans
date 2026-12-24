package pm.dang.krytrans;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bong bóng nổi. Chép tin trong WeChat, chạm bong bóng là thấy bản dịch; gõ trả lời, chép, dán. */
public final class BubbleService extends Service {
    private WindowManager wm; private ImageView dot; private WindowManager.LayoutParams at; private FrameLayout panel; private Pane pane;

    private static BubbleService live; private static boolean inApp, typing;
    /** Ẩn bong bóng khi đang ở trong KryTrans để không che nút. */
    static void inApp(boolean on) { inApp = on; look(); }
    /** Bàn phím KryTrans đang mở thì đã có đủ nút dịch, bong bóng chỉ che mất nút Gửi. */
    static void typing(boolean on) { typing = on; look(); }
    private static void look() { if (live != null && live.dot != null && live.panel == null) Ui.show(live.dot, !inApp && !typing); }
    static void apply(Context c) {
        Intent i = new Intent(c, BubbleService.class); boolean on = Mem.get(c).bubble && Settings.canDrawOverlays(c);
        if (on) c.startForegroundService(i); else c.stopService(i);
    }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) {
        NotificationManager nm = getSystemService(NotificationManager.class); nm.createNotificationChannel(new NotificationChannel("bubble", "Bong bóng dịch", NotificationManager.IMPORTANCE_LOW));
        PendingIntent off = PendingIntent.getService(this, 1, new Intent(this, BubbleService.class).setAction("off"), PendingIntent.FLAG_IMMUTABLE), open = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "bubble").setSmallIcon(R.drawable.ic_mark).setContentTitle("Bong bóng KryTrans đang bật").setContentText("Chép tin nhắn rồi chạm bong bóng để dịch.").setContentIntent(open).setOngoing(true)
            .addAction(new Notification.Action.Builder(null, "Tắt bong bóng", off).build()).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(1, n);
        if (i != null && "off".equals(i.getAction())) { Mem m = Mem.get(this); m.bubble = false; m.save(); stopSelf(); return START_NOT_STICKY; }
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY; }
        if (dot == null) addDot();
        return START_STICKY;
    }

    @SuppressLint({"ClickableViewAccessibility", "RtlHardcoded"})
    private void addDot() {
        wm = getSystemService(WindowManager.class); Ui u = new Ui(this); int s = u.dp(52);
        dot = new ImageView(this); dot.setImageResource(R.drawable.ic_fg); dot.setScaleType(ImageView.ScaleType.CENTER_CROP); dot.setContentDescription("Dịch câu vừa chép");
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0xFF28425F, 0xFF12213A}); g.setShape(android.graphics.drawable.GradientDrawable.OVAL); g.setStroke(u.dp(1), 0x669DB4CB); dot.setBackground(g); dot.setClipToOutline(true);
        at = new WindowManager.LayoutParams(s, s, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        at.gravity = Gravity.TOP | Gravity.LEFT; Rect b = wm.getMaximumWindowMetrics().getBounds(); at.x = b.width() - s - u.dp(6); at.y = b.height() / 3; at.setTitle("KryTrans bubble");
        int slop = android.view.ViewConfiguration.get(this).getScaledTouchSlop(); float[] p = new float[2]; int[] o = new int[2]; boolean[] moved = new boolean[1];
        dot.setOnClickListener(v -> toggle());
        dot.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> { p[0] = e.getRawX(); p[1] = e.getRawY(); o[0] = at.x; o[1] = at.y; moved[0] = false; }
                case MotionEvent.ACTION_MOVE -> { float x = e.getRawX() - p[0], y = e.getRawY() - p[1]; if (moved[0] || Math.hypot(x, y) > slop) { moved[0] = true; at.x = o[0] + (int) x; at.y = o[1] + (int) y; wm.updateViewLayout(dot, at); } }
                case MotionEvent.ACTION_UP -> { if (moved[0]) snap(); else v.performClick(); }
                case MotionEvent.ACTION_CANCEL -> snap();
                default -> { }
            }
            return true;
        });
        wm.addView(dot, at); live = this; Ui.show(dot, !inApp && !typing);
    }
    private void snap() { Rect b = wm.getMaximumWindowMetrics().getBounds(); int m = at.width / 9; at.x = at.x + at.width / 2 < b.width() / 2 ? m : b.width() - at.width - m; at.y = Math.max(at.width, Math.min(at.y, b.height() - at.height * 3)); if (dot != null) wm.updateViewLayout(dot, at); }

    private void toggle() { if (panel == null) open(); else close(); }
    @SuppressLint("ClickableViewAccessibility")
    private void open() {
        Context c = new ContextThemeWrapper(this, R.style.App); Ui u = new Ui(c); pane = new Pane(c); pane.afterCopy = this::close;
        boolean[] first = {true};
        panel = new FrameLayout(c) {
            @Override public boolean dispatchKeyEvent(KeyEvent e) { if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) close(); return true; } return super.dispatchKeyEvent(e); }
            // Android chỉ cho đọc clipboard khi cửa sổ đang được chọn.
            @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (on && first[0] && pane != null) { first[0] = false; if (!pane.fromClipboard()) pane.input.requestFocus(); } }
        };
        LinearLayout card = u.col(12); card.setBackground(u.box(u.bg, 24)); card.setPadding(u.dp(16), u.dp(8), u.dp(16), u.dp(16)); card.setElevation(u.dp(12));
        LinearLayout head = u.row(8); TextView t = u.bold("KryTrans", 17); head.addView(t, Ui.grow()); TextView x = u.button("Đóng", false, this::close); head.addView(x); card.addView(head, Ui.wide()); card.addView(pane, Ui.wide());
        panel.setPadding(u.dp(8), u.dp(8), u.dp(8), u.dp(20)); panel.setClipToPadding(false); panel.addView(card, new FrameLayout.LayoutParams(Ui.FILL, Ui.WRAP));
        panel.setOnTouchListener((v, e) -> { if (e.getAction() == MotionEvent.ACTION_OUTSIDE) { close(); return true; } return false; });
        // Đặt ở nửa trên để bàn phím không che. Chạm ra ngoài thì đóng.
        WindowManager.LayoutParams l = new WindowManager.LayoutParams(Ui.FILL, Ui.WRAP, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        l.gravity = Gravity.TOP; l.windowAnimations = android.R.style.Animation_Toast; l.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING; l.setTitle("KryTrans panel");
        wm.addView(panel, l); Ui.show(dot, false);
    }
    private void close() { if (panel == null) return; pane.stop(); wm.removeView(panel); panel = null; pane = null; if (dot != null) Ui.show(dot, !inApp && !typing); }
    @Override public void onConfigurationChanged(Configuration n) { super.onConfigurationChanged(n); if (dot != null) snap(); }
    @Override public void onDestroy() { live = null; close(); if (dot != null) { wm.removeView(dot); dot = null; } super.onDestroy(); }
}
