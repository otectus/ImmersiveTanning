package com.otectus.immersivetanning.client.compat.jade;

import com.otectus.immersivetanning.client.station.StationFocus;
import com.otectus.immersivetanning.config.ClientConfig;
import snownee.jade.api.IWailaClientRegistration;

/** Client-only Jade overlay suppression hook, isolated so dedicated servers never resolve client rendering types. */
public final class TanningJadeClient {
    public static void register(IWailaClientRegistration registration) {
        registration.addBeforeRenderCallback((tooltip, rect, graphics, accessor, color) ->
                StationFocus.active() && !ClientConfig.get(ClientConfig.JADE_IN_FOCUS));
    }

    private TanningJadeClient() {}
}
