package com.otectus.immersivetanning.smoketest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.client.DiegesisClient;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** What Diegesis itself says about a view. Loaded only where it is installed ({@link HostTour}). */
final class HostProbe {
    static boolean focused() {
        return DiegesisClient.isFocused();
    }

    static boolean shows(BlockPos pos) {
        return DiegesisClient.isFocused() && DiegesisClient.arrival() >= 1F
                && DiegesisClient.focusedStation().map(view -> view.pos().equals(pos) && view.isFocused()).orElse(false);
    }

    /** Whether the server has this player in a session at a station (server thread). */
    static boolean inSession(ServerPlayer player, BlockPos pos) {
        return Diegesis.activeStation(player.serverLevel(), pos).map(station -> station.users().contains(player)).orElse(false);
    }

    /** Another mod ending whatever session the player is in (server thread). */
    static void endSession(ServerPlayer player) {
        Diegesis.close(player);
    }

    private HostProbe() {}
}
