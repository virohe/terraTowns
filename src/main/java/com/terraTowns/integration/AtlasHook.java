package com.terraTowns.integration;

import com.terraTowns.settlement.SettlementData;
import com.terraTowns.settlement.SettlementManager;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * What Terra Continental's World Atlas shows of the settlements (user, 2026-11-28: a discovered
 * village tracker per continent, with each one's tier). Terra Continental doesn't compile against
 * Terra Towns, so it calls {@link #settlements} by reflection and gets plain Java types back.
 * Call on the server thread.
 */
public final class AtlasHook {

    private AtlasHook() {
    }

    /**
     * One row per settlement: {name (String, may be empty), x (Integer), z (Integer), tier id
     * (String: hamlet, village, town, city), gym cleared (Boolean), discovered (Boolean)}.
     */
    public static List<Object[]> settlements(ServerLevel level) {
        List<Object[]> rows = new ArrayList<>();
        for (SettlementData s : SettlementManager.get(level).all()) {
            rows.add(new Object[]{s.name() == null ? "" : s.name(), s.center().getX(), s.center().getZ(),
                    s.tier().id(), s.isGymCleared(), s.isDiscovered()});
        }
        return rows;
    }
}
