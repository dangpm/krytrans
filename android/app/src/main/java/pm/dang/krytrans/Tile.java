package pm.dang.krytrans;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/** Ô trong bảng cài đặt nhanh: mở khung dịch câu vừa chép. */
public final class Tile extends TileService {
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Override public void onClick() {
        Intent i = new Intent(this, SheetActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE)); else startActivityAndCollapse(i);
    }
    @Override public void onStartListening() { android.service.quicksettings.Tile t = getQsTile(); if (t != null) { t.setState(android.service.quicksettings.Tile.STATE_INACTIVE); t.updateTile(); } }
}
