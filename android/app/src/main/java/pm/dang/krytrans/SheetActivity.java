package pm.dang.krytrans;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Khung trượt từ dưới lên: menu bôi đen, chia sẻ và ô cài đặt nhanh. */
public final class SheetActivity extends Activity {
    private Pane pane; private boolean clip;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); Ui u = new Ui(this); pane = new Pane(this); FrameLayout root = new FrameLayout(this); root.setOnClickListener(v -> finish());
        LinearLayout card = u.col(0); card.setBackground(u.box(u.bg, 24)); card.setPadding(u.dp(16), u.dp(20), u.dp(16), u.dp(16)); card.setClickable(true); card.addView(pane);
        root.addView(card, new FrameLayout.LayoutParams(Ui.FILL, Ui.WRAP, Gravity.BOTTOM)); setContentView(root);
        root.setOnApplyWindowInsetsListener((v, i) -> { android.graphics.Insets x = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout()); v.setPadding(x.left, x.top + u.dp(24), x.right, x.bottom); return WindowInsets.CONSUMED; });
        Intent i = getIntent(); CharSequence t = Intent.ACTION_PROCESS_TEXT.equals(i.getAction()) ? i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT) : Intent.ACTION_SEND.equals(i.getAction()) ? i.getCharSequenceExtra(Intent.EXTRA_TEXT) : null;
        if (Intent.ACTION_PROCESS_TEXT.equals(i.getAction()) && !i.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false))
            pane.into = s -> { setResult(RESULT_OK, new Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, s)); finish(); };
        pane.afterCopy = this::finish;
        if (b != null) return;
        if (t != null && !t.toString().isBlank()) pane.start(t.length() > 8000 ? t.subSequence(0, 8000).toString() : t.toString().trim()); else clip = true;
    }
    @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (on && clip) { clip = false; if (!pane.fromClipboard()) pane.input.requestFocus(); } }
    @Override protected void onDestroy() { pane.stop(); super.onDestroy(); }
}
