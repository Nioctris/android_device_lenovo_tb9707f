/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.tiles;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import org.lineageos.lenovoparts.overlay.StatsOverlay;

public class OverlayTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        StatsOverlay.INSTANCE.setEnabled(this, !StatsOverlay.INSTANCE.isEnabled(this));
        updateTile();
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        tile.setState(StatsOverlay.INSTANCE.isEnabled(this)
                ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }
}
