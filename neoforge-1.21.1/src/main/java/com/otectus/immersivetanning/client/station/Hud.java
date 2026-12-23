package com.otectus.immersivetanning.client.station;

import com.mojang.blaze3d.systems.RenderSystem;
import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.client.screen.VanillaGui;
import com.otectus.immersivetanning.config.ClientConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * The little text focus draws over the world: a verb beside the cursor, a line or two of guidance at the bottom, and
 * small buttons. Every surface is a texture: plates, chips and gauge marks from this mod's {@code gui/hud.png}
 * (Minecraft has none for them), buttons from Minecraft's own button texture, gauge zones from its bar texture.
 * Readable at any GUI scale, high contrast when asked for; never a window. Text never runs past its surface: it wraps
 * where there is room for lines and ends in "..." where there is not.
 */
public final class Hud {
    public static final ResourceLocation SHEET = ImmersiveTanning.id("textures/gui/hud.png");
    public static final int BUTTON_HEIGHT = 14;

    /** A clickable button: where it was drawn this frame. */
    public record Button(String id, int x, int y, int w, int h, boolean enabled) {
        public boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    // ------------------------------------------------------------------ textured surfaces

    /** A 16px nine-slice cell of the HUD sheet stretched over (x, y, w, h). */
    static void sheet(GuiGraphics g, int u, int v, int x, int y, int w, int h, int slice) {
        if (w <= 0 || h <= 0) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        VanillaGui.blitNineSliced(g, SHEET, x, y, w, h, slice, 16, 16, u, v);
        RenderSystem.disableBlend();
    }

    /** The translucent plate text sits on over the world (opaque with a white rim in high contrast). */
    public static void plate(GuiGraphics g, int x, int y, int w, int h) {
        if (ClientConfig.get(ClientConfig.HIGH_CONTRAST_MINIGAMES)) sheet(g, 16, 0, x, y, w, h, 2);
        else sheet(g, 0, 0, x, y, w, h, 2);
    }

    /** The plate faded by {@code alpha} (0..1), for notices that fade out. */
    public static void plate(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        g.setColor(1F, 1F, 1F, alpha);
        plate(g, x, y, w, h);
        g.setColor(1F, 1F, 1F, 1F);
    }

    /** A text field's frame: grey rim, white when focused. */
    public static void field(GuiGraphics g, int x, int y, int w, int h, boolean focused) {
        sheet(g, focused ? 64 : 48, 0, x, y, w, h, 1);
    }

    // ------------------------------------------------------------------ text

    /** The verb beside the cursor, wrapped and kept above the guide's top (passed as the available height). */
    public static void verb(GuiGraphics g, Font font, Component text, int mx, int my, int width, int height, boolean enabled) {
        List<FormattedCharSequence> lines = font.split(text, Math.max(40, Math.min(240, width - 20)));
        int w = lines.stream().mapToInt(font::width).max().orElse(0) + 8;
        int h = lines.size() * 10 + 4;
        int x = Math.max(2, Math.min(mx + 12, width - w - 2));
        int y = my + 10;
        if (y + h > height) y = my - h - 10;
        y = Math.max(22, Math.min(y, height - h - 2));
        plate(g, x, y, w, h);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x + 4, y + 3 + i * 10, enabled ? 0xFFFFFFFF : 0xFFB0B0B0, false);
        }
    }

    /** Guidance at the bottom centre, above the hotbar: a few wrapped lines. Returns the top of its plate. */
    public static int guide(GuiGraphics g, Font font, List<Component> lines, int width, int height) {
        int y = height - 54;
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        int maxWidth = Math.max(40, Math.min(width - 40, 360));
        for (Component c : lines) wrapped.addAll(font.split(c, maxWidth));
        if (wrapped.isEmpty()) return y;
        // Never up past the top third: guidance that long keeps its first lines and ends in "...".
        int maxLines = Math.max(1, (y - height / 3) / 10);
        if (wrapped.size() > maxLines) {
            List<FormattedCharSequence> kept = new ArrayList<>(wrapped.subList(0, maxLines - 1));
            kept.add(FormattedCharSequence.forward(VanillaGui.clipped(font, Component.literal(plain(wrapped.get(maxLines - 1)) + " ..."), maxWidth),
                    net.minecraft.network.chat.Style.EMPTY));
            wrapped = kept;
        }
        int w = 0;
        for (FormattedCharSequence s : wrapped) w = Math.max(w, font.width(s));
        int h = wrapped.size() * 10 + 4;
        int top = y - h;
        plate(g, width / 2 - w / 2 - 5, top - 1, w + 10, h + 1);
        for (int i = 0; i < wrapped.size(); i++) {
            FormattedCharSequence s = wrapped.get(i);
            g.drawString(font, s, width / 2 - font.width(s) / 2, top + 2 + i * 10, i == 0 ? 0xFFFFE9B0 : 0xFFE0E0E0, false);
        }
        return top;
    }

    private static String plain(FormattedCharSequence s) {
        StringBuilder sb = new StringBuilder();
        s.accept((index, style, cp) -> {
            sb.appendCodePoint(cp);
            return true;
        });
        return sb.toString();
    }

    /** A label inside {@code maxWidth}: the component itself when it fits (keeping its colours), else cut with "...". */
    public static void label(GuiGraphics g, Font font, Component text, int x, int y, int maxWidth, int color, boolean shadow) {
        if (font.width(text) <= maxWidth) g.drawString(font, text, x, y, color, shadow);
        else g.drawString(font, VanillaGui.clipped(font, text, maxWidth), x, y, color, shadow);
    }

    // ------------------------------------------------------------------ buttons

    /** The width a button needs for its whole label. */
    public static int buttonWidth(Font font, Component label) {
        return font.width(label) + 10;
    }

    /** A button sized to its label; {@code hovered} highlights it. */
    public static Button button(GuiGraphics g, Font font, String id, Component label, int x, int y, boolean enabled, boolean hovered) {
        return button(g, font, id, label, x, y, buttonWidth(font, label), enabled, hovered, false);
    }

    /**
     * A button drawn with Minecraft's button texture at a given width: disabled, normal, or highlighted (hovered or
     * selected); a selected button's label is yellow, as Minecraft marks a chosen option. A label wider than the
     * button ends in "...".
     */
    public static Button button(GuiGraphics g, Font font, String id, Component label, int x, int y, int w, boolean enabled,
                                boolean hovered, boolean selected) {
        int h = BUTTON_HEIGHT;
        VanillaGui.row(g, x, y, w, h, enabled, hovered || selected);
        int color = !enabled ? 0xFFA0A0A0 : selected ? 0xFFFFFFA0 : 0xFFFFFFFF;
        int room = Math.max(0, w - 8);
        int textW = Math.min(room, font.width(label));
        label(g, font, label, x + (w - textW) / 2, y + 3, room, color, true);
        return new Button(id, x, y, w, h, enabled);
    }

    /**
     * Buttons right-aligned at the top right, between {@code minX} and the screen edge: one row when they fit, else one
     * per row, each cut to the room there is. Returns the y below the last row.
     */
    public static int topRight(GuiGraphics g, Font font, List<String> ids, List<Component> labels, int width, int minX, int y,
                               int mouseX, int mouseY, List<Button> out) {
        if (ids.isEmpty()) return y;
        int right = width - 6;
        int room = Math.max(20, right - Math.max(minX, 6));
        int total = -4;
        for (Component c : labels) total += buttonWidth(font, c) + 4;
        if (total <= room) {
            int x = right - total;
            for (int i = 0; i < ids.size(); i++) {
                int w = buttonWidth(font, labels.get(i));
                out.add(button(g, font, ids.get(i), labels.get(i), x, y, w, true, over(mouseX, mouseY, x, y, w), false));
                x += w + 4;
            }
            return y + BUTTON_HEIGHT + 2;
        }
        for (int i = 0; i < ids.size(); i++) {
            int w = Math.min(room, buttonWidth(font, labels.get(i)));
            int x = right - w;
            out.add(button(g, font, ids.get(i), labels.get(i), x, y, w, true, over(mouseX, mouseY, x, y, w), false));
            y += BUTTON_HEIGHT + 2;
        }
        return y;
    }

    static boolean over(int mouseX, int mouseY, int x, int y, int w) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + BUTTON_HEIGHT;
    }

    // ------------------------------------------------------------------ gauges

    /** The width {@link #tension} takes, plate included. */
    public static final int TENSION_WIDTH = 126;

    /** A labelled three-zone gauge, readable without colour: Slack (dotted) | Even | Puckered (hatched) with a marker. */
    public static void tension(GuiGraphics g, Font font, int x, int y, float pull, float min, float ideal, float max, Component state) {
        int w = TENSION_WIDTH - 6;
        float span = max * 1.4F;
        int a = x + Math.round(w * min / span);
        int b = x + Math.round(w * max / span);
        plate(g, x - 3, y - 13, w + 6, 27);
        boolean accessible = ClientConfig.get(ClientConfig.COLORBLIND_SAFE_COLORS);
        VanillaGui.tinted(g, x, y, a - x, 6, accessible ? 0xFF807B72 : 0xFF6A7A9A);
        VanillaGui.tinted(g, a, y, b - a, 6, accessible ? 0xFF579BC4 : 0xFF7AA06A);
        VanillaGui.tinted(g, b, y, x + w - b, 6, 0xFFB07050);
        tile(g, 16, 32, 4, 6, x, y, a - x);
        tile(g, 24, 32, 3, 6, b, y, x + w - b);
        int m = x + Math.round(w * Math.min(pull, span) / span);
        sprite(g, 0, 32, m - 2, y - 4, 4, 14);
        int i = x + Math.round(w * ideal / span);
        sprite(g, 8, 32, i - 1, y + 5, 3, 5);
        label(g, font, state, x, y - 11, w, 0xFFFFFFFF, false);
    }

    private static void sprite(GuiGraphics g, int u, int v, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(SHEET, x, y, u, v, w, h);
        RenderSystem.disableBlend();
    }

    /** A pattern tile from the sheet repeated across (x, y, w, tileH). */
    private static void tile(GuiGraphics g, int u, int v, int tileW, int tileH, int x, int y, int w) {
        if (w <= 0) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (int dx = 0; dx < w; dx += tileW) {
            int drawW = Math.min(tileW, w - dx);
            g.blit(SHEET, x + dx, y, u, v, drawW, tileH);
        }
        RenderSystem.disableBlend();
    }

    /**
     * Compact step progress (Cut -> Assemble -> Stitch -> Tie) at the top left while a bench job is active, with an
     * optional line below naming the active panel or seam, cut to {@code maxWidth}. Returns the y below it.
     */
    public static int steps(GuiGraphics g, Font font, int x, int y, int activeStep, Component[] labels,
                            @org.jetbrains.annotations.Nullable Component detail, int maxWidth) {
        boolean accessible = ClientConfig.get(ClientConfig.COLORBLIND_SAFE_COLORS);
        int gap = 3;
        int natural = -gap;
        for (Component l : labels) natural += font.width(l) + 10 + gap;
        // Too narrow for every label in full: each chip gets an equal share and its label is cut to it.
        int share = natural <= maxWidth ? -1 : Math.max(12, (maxWidth - gap * (labels.length - 1)) / labels.length);
        int cx = x;
        for (int i = 0; i < labels.length; i++) {
            int w = share < 0 ? font.width(labels[i]) + 10 : share;
            int u = i < activeStep ? (accessible ? 16 : 0) : i == activeStep ? 32 : 48;
            int text = i < activeStep ? 0xFFDFF4FF : i == activeStep ? 0xFFFFF2C8 : 0xFFA0A0A0;
            sheet(g, u, 16, cx, y, w, 13, 2);
            int textW = Math.min(w - 8, font.width(labels[i]));
            label(g, font, labels[i], cx + (w - textW) / 2, y + 3, w - 8, text, false);
            cx += w + gap;
        }
        int bottom = y + 13;
        if (detail != null && !detail.getString().isEmpty()) {
            int dw = Math.min(maxWidth, font.width(detail) + 8);
            plate(g, x, y + 15, dw, 12);
            label(g, font, detail, x + 4, y + 17, dw - 8, 0xFFFFE9B0, false);
            bottom = y + 27;
        }
        return bottom;
    }

    /** The width {@link #steps} needs for its chips in full. */
    public static int stepsWidth(Font font, Component[] labels) {
        int w = -3;
        for (Component l : labels) w += font.width(l) + 13;
        return w;
    }

    private Hud() {}
}
