package com.rp5.powerondemand;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: pause / resume automatic switching straight from the Android dropdown. */
public class AutoTile extends TileService {

    @Override
    public void onStartListening() {
        refresh();
    }

    @Override
    public void onClick() {
        boolean on = !Store.enabled(this);
        Store.setEnabled(this, on);
        Applier a = Applier.get(this);
        if (on) a.reapply(); else a.release();
        refresh();
    }

    private void refresh() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = Store.enabled(this);
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setSubtitle(on ? "Auto" : "Paused");
        t.updateTile();
    }
}
