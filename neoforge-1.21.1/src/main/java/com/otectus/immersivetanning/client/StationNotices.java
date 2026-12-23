package com.otectus.immersivetanning.client;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.config.ClientConfig;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Station messages that stay readable. Up to three recent notices sit above the hotbar (newest lowest), each for the
 * configured time; a message repeated while still shown refreshes instead of stacking, and a new failure never pushes
 * out the reason the player is reading. Every notice is also narrated when the narrator reads system messages. With
 * {@code stationNotices} off, messages go to the vanilla action bar as before.
 */
@EventBusSubscriber(modid = ImmersiveTanning.MOD_ID, value = Dist.CLIENT)
public final class StationNotices {
    private static final int MAX_NOTICES = 3;
    private static final int MAX_LINES = 2;
    private static final int FADE_MS = 600;

    private record Notice(Component text, boolean failure, long shownMs) {}

    private static final Deque<Notice> NOTICES = new ArrayDeque<>();

    public static void show(Component text, boolean failure) {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientConfig.get(ClientConfig.STATION_NOTICES)) {
            mc.gui.setOverlayMessage(text, false);
        } else {
            NOTICES.removeIf(n -> n.text().getString().equals(text.getString()));
            NOTICES.addLast(new Notice(text, failure, Util.getMillis()));
            while (NOTICES.size() > MAX_NOTICES) NOTICES.removeFirst();
        }
        mc.getNarrator().say(text);
    }

    public static void clear() {
        NOTICES.clear();
    }

    /** Notices currently kept (expired ones are dropped when drawn). For the client smoke test. */
    public static int count() {
        return NOTICES.size();
    }

    static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.OVERLAY_MESSAGE, ImmersiveTanning.id("station_notices"), StationNotices::render);
    }

    private static void render(GuiGraphics g, DeltaTracker deltaTracker) {
        if (NOTICES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        long lifetime = ClientConfig.get(ClientConfig.NOTICE_SECONDS) * 1000L;
        NOTICES.removeIf(n -> now - n.shownMs() > lifetime);
        if (NOTICES.isEmpty() || mc.options.hideGui) return;
        int width = g.guiWidth();
        int height = g.guiHeight();
        Font font = mc.font;
        boolean focused = com.otectus.immersivetanning.client.station.StationFocus.active();
        // While focused, notices keep clear of a panel the station holds down the left side (the pattern book).
        com.otectus.immersivetanning.client.station.StationFocus.Session session = com.otectus.immersivetanning.client.station.StationFocus.session();
        int areaLeft = focused && session != null && session.behavior() != null
                ? Math.max(0, Math.min(width - 96, session.behavior().hudLeftEdge())) : 0;
        int areaWidth = width - areaLeft;
        int wrap = Math.max(80, Math.min(areaWidth - 16, 340));
        // Above the action bar and whatever the HUD stacked above the hotbar (health, armour, air, mounts).
        int bottom = height - Math.max(84, Math.max(mc.gui.leftHeight, mc.gui.rightHeight) + 24);
        List<Notice> newestFirst = new ArrayList<>(NOTICES);
        java.util.Collections.reverse(newestFirst);
        // Older notices stop short of the crosshair; the newest is always drawn. While working at a station the bottom
        // of the view holds its own guidance, so notices hang from the top centre instead, newest first.
        int ceiling = height / 2 + 12;
        int y = bottom;
        int down = 26; // below the station's own buttons at the top right
        for (Notice notice : newestFirst) {
            List<FormattedCharSequence> lines = font.split(notice.text(), wrap);
            if (lines.size() > MAX_LINES) lines = lines.subList(0, MAX_LINES);
            if (!focused && y != bottom && y - lines.size() * 10 < ceiling) break;
            if (focused && down != 26 && down + lines.size() * 10 > height / 2 - 12) break;
            int lineWidth = 0;
            for (FormattedCharSequence line : lines) lineWidth = Math.max(lineWidth, font.width(line));
            float fade = Mth.clamp((lifetime - (now - notice.shownMs())) / (float) FADE_MS, 0F, 1F);
            int alpha = Math.max(8, Math.round(255 * fade));
            if (focused) y = down + lines.size() * 10;
            int top = y - lines.size() * 10;
            int left = areaLeft + (areaWidth - lineWidth) / 2;
            // The HUD plate, as opaque as the player's text background setting allows, fading with the notice.
            float opacity = ((mc.options.getBackgroundColor(0.5F) >>> 24) & 0xFF) / 128F;
            if (opacity > 0F) com.otectus.immersivetanning.client.station.Hud.plate(g, left - 4, top - 2, lineWidth + 8, y - top + 2, Math.min(1F, opacity) * fade);
            int color = notice.failure() ? failureColor() : 0xFFFFFF;
            for (int i = 0; i < lines.size(); i++) {
                FormattedCharSequence line = lines.get(i);
                g.drawString(font, line, areaLeft + (areaWidth - font.width(line)) / 2, top + i * 10, (alpha << 24) | color, true);
            }
            y = top - 4;
            down = top + lines.size() * 10 + 6;
        }
    }

    private static int failureColor() {
        return ClientConfig.get(ClientConfig.COLORBLIND_SAFE_COLORS) ? 0xFFB050 : 0xFF9A80;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private StationNotices() {}
}
