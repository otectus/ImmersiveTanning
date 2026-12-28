package com.otectus.immersivetanning.client.station;

import com.otectus.immersivetanning.client.screen.VanillaGui;
import com.otectus.immersivetanning.config.ClientConfig;
import com.otectus.immersivetanning.leather.Finish;
import com.otectus.immersivetanning.network.packet.BenchOffersPacket;
import com.otectus.immersivetanning.registry.ModSounds;
import com.otectus.immersivetanning.util.Scores;
import com.otectus.immersivetanning.work.WorkAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The pattern book: a small panel at the side of the bench view, never over the work. Patterns the player can make
 * come first; search, category tabs, favourites and "repeat last" are at hand. Choosing a pattern shows what it makes,
 * what it costs, which leather group it would be cut from (best Integrity first, shown) and any progression refusal -
 * before anything is taken. "Prepare" only lays the pattern and materials on the bench; nothing is made yet.
 */
final class PatternBook {
    private static final String[] TABS = {"all", "armor", "tack", "other", "favorites"};

    @Nullable
    private BenchOffersPacket offers;
    private int tab;
    private int scroll;
    @Nullable
    private ResourceLocation selected;
    private int group;
    private EditBox search;
    private final List<Hud.Button> buttons = new ArrayList<>();
    private final List<Object[]> rows = new ArrayList<>();
    private int x;
    private int y;
    private int w;
    private int h;
    private int listTop;
    private int listRows;
    private static final int FIELD_H = 14;
    private int fieldX;
    private int fieldY;
    private int fieldW;
    /** Full text of whatever the pointer is over that had to be cut short, shown as a tooltip at the end of the frame. */
    @Nullable
    private Component tooltip;
    /** Labels for results that share a name or have multiple recipes (see {@link VariantLabels}). */
    private java.util.Map<net.minecraft.world.item.Item, Component> itemVariants = java.util.Map.of();
    private java.util.Map<ResourceLocation, Component> entryVariants = java.util.Map.of();

    void offers(BenchOffersPacket packet) {
        boolean first = offers == null;
        offers = packet;
        itemVariants = VariantLabels.of(packet.entries().stream().map(BenchOffersPacket.Entry::result).toList());
        entryVariants = VariantLabels.byEntry(packet.entries());
        if (first && packet.lastRecipe() != null) selected = packet.lastRecipe();
        if (first) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.BENCH_PAGE.get(), 1.0F, 0.6F));
    }

    boolean isDenied(@Nullable ResourceLocation recipeId) {
        BenchOffersPacket.Entry e = entry(recipeId);
        return e != null && e.denial() != null;
    }

    @Nullable
    Component denialOf(@Nullable ResourceLocation recipeId) {
        BenchOffersPacket.Entry e = entry(recipeId);
        return e == null ? null : e.denial();
    }

    List<Hud.Button> buttons() {
        return List.copyOf(buttons);
    }

    boolean loaded() {
        return offers != null;
    }

    private List<BenchOffersPacket.Entry> visible() {
        if (offers == null) return List.of();
        String query = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        List<String> favorites = ClientConfig.favorites();
        List<BenchOffersPacket.Entry> craftable = new ArrayList<>();
        List<BenchOffersPacket.Entry> other = new ArrayList<>();
        for (BenchOffersPacket.Entry e : offers.entries()) {
            boolean fav = favorites.contains(e.recipe().toString());
            if (tab == 4 && !fav) continue;
            if (tab >= 1 && tab <= 3 && e.category() != tab - 1) continue;
            if (!query.isEmpty() && !named(e).getString().toLowerCase(Locale.ROOT).contains(query)
                    && !e.recipe().toString().contains(query)) continue;
            (e.craftable() ? craftable : other).add(e);
        }
        craftable.addAll(other);
        return craftable;
    }

    @Nullable
    private BenchOffersPacket.Entry entry(@Nullable ResourceLocation id) {
        if (offers == null || id == null) return null;
        for (BenchOffersPacket.Entry e : offers.entries()) if (e.recipe().equals(id)) return e;
        return null;
    }

    /** The book's right edge as last drawn. */
    int right() {
        return x + w;
    }

    boolean covers(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void render(GuiGraphics g, Font font, int width, int height, int mx, int my) {
        buttons.clear();
        rows.clear();
        tooltip = null;
        w = Math.min(Math.min(250, Math.max(170, width * 2 / 5)), Math.max(120, width - 12));
        h = Math.min(height - 12, Math.max(150, height - 74));
        x = 6;
        y = 6;
        VanillaGui.panel(g, x, y, w, h);
        Hud.label(g, font, Component.translatable("book.immersive_tanning.title"), x + 7, y + 6, w - 14, VanillaGui.LABEL, false);
        // The search field: the field texture, with the edit box's own text drawn borderless inside it.
        fieldX = x + 7;
        fieldY = y + 18;
        fieldW = w - 14;
        if (search == null) {
            search = new EditBox(font, fieldX + 4, fieldY + 3, fieldW - 8, 10, Component.translatable("book.immersive_tanning.search"));
            search.setHint(Component.translatable("book.immersive_tanning.search"));
            search.setMaxLength(40);
            search.setBordered(false);
        }
        search.setX(fieldX + 4);
        search.setY(fieldY + 3);
        search.setWidth(fieldW - 8);
        Hud.field(g, fieldX, fieldY, fieldW, FIELD_H, search.isFocused());
        search.render(g, mx, my, 0F);
        tabs(g, font, mx, my);
        if (offers == null) {
            Hud.label(g, font, Component.translatable("book.immersive_tanning.loading"), x + 7, y + 70, w - 14, VanillaGui.LABEL_DIM, false);
            return;
        }
        List<BenchOffersPacket.Entry> list = visible();
        listTop = y + 54;
        BenchOffersPacket.Entry chosen = entry(selected);
        int bottom = y + h - 6;
        // The details take what their content needs; the list keeps at least one row.
        int detailsH = Math.max(40, Math.min(details(g, font, mx, my, x + 6, 0, w - 12, 0, chosen, false),
                bottom - listTop - 18 - 8));
        listRows = Math.max(1, (bottom - detailsH - 6 - listTop - 2) / 18);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - listRows)));
        VanillaGui.inset(g, x + 6, listTop - 1, w - 12, listRows * 18 + 2);
        for (int i = 0; i < listRows && i + scroll < list.size(); i++) {
            BenchOffersPacket.Entry e = list.get(i + scroll);
            int ry = listTop + i * 18;
            boolean hover = mx >= x + 7 && mx < x + w - 8 && my >= ry && my < ry + 18;
            boolean sel = e.recipe().equals(selected);
            VanillaGui.row(g, x + 7, ry, w - 14, 18, e.craftable(), sel || hover);
            g.renderItem(e.result(), x + 9, ry + 1);
            Component name = named(e);
            Hud.label(g, font, name, x + 28, ry + 5, w - 64, e.craftable() ? VanillaGui.ROW_TEXT : VanillaGui.ROW_TEXT_DISABLED, false);
            if (hover && font.width(name) > w - 64) tooltip = name;
            boolean fav = ClientConfig.favorites().contains(e.recipe().toString());
            if (fav) g.drawString(font, "★", x + w - 20, ry + 5, 0xFFFFD66B, false);
            rows.add(new Object[]{e.recipe(), ry});
        }
        if (list.isEmpty()) Hud.label(g, font, Component.translatable("book.immersive_tanning.empty"), x + 10, listTop + 5, w - 20, VanillaGui.LABEL_DIM, false);
        int detailsTop = listTop + listRows * 18 + 6;
        details(g, font, mx, my, x + 6, detailsTop, w - 12, bottom - detailsTop, chosen, true);
        if (tooltip != null) g.renderTooltip(font, font.split(tooltip, Math.max(120, width / 3)), mx, my);
    }

    /** The category tabs: their labels' widths with padding shrunk to fit the row, and only then cut. */
    private void tabs(GuiGraphics g, Font font, int mx, int my) {
        int room = w - 14;
        int n = TABS.length;
        Component[] labels = new Component[n];
        int text = 0;
        for (int i = 0; i < n; i++) {
            labels[i] = Component.translatable("book.immersive_tanning.tab." + TABS[i]);
            text += font.width(labels[i]);
        }
        int pad = Math.max(4, Math.min(10, (room - 2 * (n - 1) - text) / n));
        int share = text + pad * n + 2 * (n - 1) <= room ? -1 : (room - 2 * (n - 1)) / n;
        int tx = x + 7;
        int ty = y + 36;
        for (int i = 0; i < n; i++) {
            int tw = share < 0 ? font.width(labels[i]) + pad : share;
            buttons.add(Hud.button(g, font, "tab" + i, labels[i], tx, ty, tw, true, Hud.over(mx, my, tx, ty, tw), i == tab));
            if (share >= 0 && Hud.over(mx, my, tx, ty, tw)) tooltip = labels[i];
            tx += tw + 2;
        }
    }

    /**
     * The chosen pattern's details in a dark display: what it makes and costs, its components, the leather groups it can
     * be cut from and the buttons. Laid out top-down from what the text needs at this width; with {@code draw} false it
     * only measures and returns the height it needs. Drawing is clipped to the display, so nothing ever leaves it.
     */
    private int details(GuiGraphics g, Font font, int mx, int my, int dx, int dy, int dw, int dh,
                        @Nullable BenchOffersPacket.Entry e, boolean draw) {
        int inner = dw - 8;
        if (draw) VanillaGui.display(g, dx, dy, dw, dh);
        if (e == null) {
            Component choose = Component.translatable("book.immersive_tanning.choose");
            if (draw) text(g, font, mx, my, choose, dx + 4, dy + 5, inner, VanillaGui.DISPLAY_TEXT_DIM, 4, dy + dh - 3);
            return 10 + 10 * Math.min(4, font.split(choose, inner).size());
        }
        int actionsH = actions(g, font, mx, my, dx, dy, dw, dh, e, draw);
        // Text stops above the buttons: what does not fit ends in "..." and shows whole as a tooltip.
        int limit = draw ? dy + dh - 3 - actionsH : Integer.MAX_VALUE;
        int cy = dy + 4;
        int warnColor = ClientConfig.get(ClientConfig.COLORBLIND_SAFE_COLORS) ? 0xFFFFB050 : 0xFFFF8080;
        if (draw) {
            g.renderItem(e.result(), dx + 3, cy - 1);
            Component name = named(e);
            Hud.label(g, font, name, dx + 22, cy, dw - 26, VanillaGui.DISPLAY_HEADING, false);
            if (font.width(name) > dw - 26 && mx >= dx + 22 && mx < dx + dw && my >= cy && my < cy + 9) tooltip = name;
        }
        Component cost = Component.translatable("book.immersive_tanning.cost", e.leather(), e.cuts(), e.panels(), e.stitches());
        int costLines = draw ? text(g, font, mx, my, cost, dx + 22, cy + 10, dw - 26, VanillaGui.DISPLAY_TEXT_DIM, 2, limit)
                : Math.min(2, font.split(cost, dw - 26).size());
        cy += Math.max(18, 10 + costLines * 10) + 2;
        if ((!e.auxiliary().isEmpty() || e.auxMissing()) && cy + 16 <= limit) {
            int ax = dx + 3;
            int fit = Math.max(1, (dw - 6) / 18);
            for (int i = 0; i < e.auxiliary().size() && i < fit; i++) {
                ItemStack aux = e.auxiliary().get(i);
                if (draw) {
                    g.renderItem(aux, ax, cy);
                    g.renderItemDecorations(font, aux, ax, cy);
                    if (mx >= ax && mx < ax + 16 && my >= cy && my < cy + 16) tooltip = aux.getHoverName();
                }
                ax += 18;
            }
            if (e.auxMissing()) {
                Component missing = Component.translatable("book.immersive_tanning.missing_aux");
                int room = dx + dw - 4 - (ax + 2);
                if (e.auxiliary().isEmpty() || room >= Math.min(font.width(missing), 60)) {
                    if (draw) text(g, font, mx, my, missing, ax + 2, cy + 4, room, warnColor, 1, limit);
                    cy += 18;
                } else {
                    if (draw) text(g, font, mx, my, missing, dx + 4, cy + 18, inner, warnColor, 1, limit);
                    cy += 28;
                }
            } else {
                cy += 18;
            }
        }
        if (e.denial() != null) {
            int n = draw ? text(g, font, mx, my, e.denial(), dx + 4, cy, inner, warnColor, 3, limit) : Math.min(3, font.split(e.denial(), inner).size());
            cy += n * 10 + 2;
        } else if (e.groups().isEmpty()) {
            Component none = Component.translatable("book.immersive_tanning.no_group", e.leather());
            int n = draw ? text(g, font, mx, my, none, dx + 4, cy, inner, warnColor, 2, limit) : Math.min(2, font.split(none, inner).size());
            cy += n * 10 + 2;
        } else {
            group = Math.max(0, Math.min(group, e.groups().size() - 1));
            // The leather groups as buttons, wrapping onto a second row (each cut to the row) when they must.
            int gx = dx + 4;
            int rowsUsed = 1;
            for (int i = 0; i < e.groups().size(); i++) {
                BenchOffersPacket.Group gr = e.groups().get(i);
                MutableComponent label = gr.finish().displayName().copy();
                if (gr.trait() != null) label = label.append(" ").append(gr.trait().displayName());
                int bw = Math.min(inner, Hud.buttonWidth(font, label));
                if (gx + bw > dx + dw - 4 && gx > dx + 4) {
                    if (rowsUsed == 2 || cy + 2 * Hud.BUTTON_HEIGHT + 2 > limit) break;
                    rowsUsed++;
                    gx = dx + 4;
                    cy += Hud.BUTTON_HEIGHT + 2;
                }
                if (draw && cy + Hud.BUTTON_HEIGHT <= limit) {
                    buttons.add(Hud.button(g, font, "group" + i, label, gx, cy, bw, true, Hud.over(mx, my, gx, cy, bw), i == group));
                    if (bw < Hud.buttonWidth(font, label) && Hud.over(mx, my, gx, cy, bw)) tooltip = label;
                }
                gx += bw + 2;
            }
            cy += Hud.BUTTON_HEIGHT + 3;
            BenchOffersPacket.Group gr = e.groups().get(group);
            Component best = Component.translatable("book.immersive_tanning.best_first", gr.units(), Scores.label(gr.integrity()));
            int n = draw ? text(g, font, mx, my, best, dx + 4, cy, inner, VanillaGui.DISPLAY_TEXT_DIM, 3, limit) : Math.min(3, font.split(best, inner).size());
            cy += n * 10;
        }
        return cy - dy + 4 + actionsH;
    }

    /**
     * Wrapped text of at most {@code maxLines} lines that also stops at {@code limit}; a cut last line ends in "..." and
     * the whole text becomes the tooltip while the pointer is on it. Returns the lines drawn.
     */
    private int text(GuiGraphics g, Font font, int mx, int my, Component text, int tx, int ty, int width, int color, int maxLines, int limit) {
        if (width <= 0) return 0;
        int lines = Math.min(maxLines, Math.max(0, (limit - ty + 1) / 10));
        if (lines <= 0) return 0;
        int drawn = VanillaGui.wrapped(g, font, text, tx, ty, width, color, lines);
        if (VanillaGui.isWrapClipped(font, text, width, lines) && mx >= tx && mx < tx + width && my >= ty && my < ty + drawn * 10) {
            tooltip = text;
        }
        return drawn;
    }

    /** Prepare and favourite at the left, the recipe viewer and repeat at the right; two rows when one is too narrow. */
    private int actions(GuiGraphics g, Font font, int mx, int my, int dx, int dy, int dw, int dh, BenchOffersPacket.Entry e, boolean draw) {
        int inner = dw - 8;
        Component prepareLabel = Component.translatable("book.immersive_tanning.prepare");
        boolean fav = ClientConfig.favorites().contains(e.recipe().toString());
        Component favLabel = Component.literal(fav ? "★" : "☆");
        List<String> rightIds = new ArrayList<>();
        List<Component> rightLabels = new ArrayList<>();
        if (com.otectus.immersivetanning.client.compat.RecipeViewer.available()) {
            rightIds.add("viewer");
            rightLabels.add(Component.translatable("book.immersive_tanning.viewer"));
        }
        if (offers.lastRecipe() != null) {
            rightIds.add("repeat");
            rightLabels.add(Component.translatable("book.immersive_tanning.repeat"));
        }
        int favW = Hud.buttonWidth(font, favLabel);
        int prepW = Math.min(inner - favW - 3, Hud.buttonWidth(font, prepareLabel));
        int left = prepW + 3 + favW;
        int right = -3;
        for (Component c : rightLabels) right += Hud.buttonWidth(font, c) + 3;
        boolean oneRow = rightIds.isEmpty() || left + 6 + right <= inner;
        int needed = oneRow ? Hud.BUTTON_HEIGHT + 3 : 2 * Hud.BUTTON_HEIGHT + 5;
        if (!draw) return needed;
        int by = dy + dh - 3 - Hud.BUTTON_HEIGHT;
        int leftY = oneRow ? by : by - Hud.BUTTON_HEIGHT - 2;
        int px = dx + 4;
        buttons.add(Hud.button(g, font, "prepare", prepareLabel, px, leftY, prepW, e.craftable(), e.craftable() && Hud.over(mx, my, px, leftY, prepW), false));
        int fx = px + prepW + 3;
        buttons.add(Hud.button(g, font, "favorite", favLabel, fx, leftY, favW, true, Hud.over(mx, my, fx, leftY, favW), false));
        int rx = dx + dw - 4;
        int share = right <= inner ? -1 : (inner - 3 * (rightIds.size() - 1)) / Math.max(1, rightIds.size());
        for (int i = rightIds.size() - 1; i >= 0; i--) {
            int bw = share < 0 ? Hud.buttonWidth(font, rightLabels.get(i)) : share;
            rx -= bw;
            buttons.add(Hud.button(g, font, rightIds.get(i), rightLabels.get(i), rx, by, bw, true, Hud.over(mx, my, rx, by, bw), false));
            rx -= 3;
        }
        return needed;
    }

    /** The entry's result name, with its variant label when another entry shares the name or item. */
    private Component named(BenchOffersPacket.Entry e) {
        Component label = entryVariants.get(e.recipe());
        if (label == null) return e.result().getHoverName();
        return Component.translatable("book.immersive_tanning.variant", e.result().getHoverName(), label);
    }

    /** The label this book shows for a result, or null when its name is its own. */
    @Nullable
    Component variantLabel(ItemStack result) {
        return itemVariants.get(result.getItem());
    }

    /** Returns whether the click was in the book. */
    boolean click(double mx, double my) {
        if (!covers(mx, my)) return false;
        if (search != null && mx >= fieldX && mx < fieldX + fieldW && my >= fieldY && my < fieldY + FIELD_H) {
            search.setFocused(true);
            search.mouseClicked(Math.max(search.getX(), Math.min(mx, search.getX() + search.getWidth() - 1)), search.getY() + 1, 0);
            return true;
        }
        if (search != null) search.setFocused(false);
        for (Hud.Button b : buttons) {
            if (!b.contains(mx, my) || !b.enabled()) continue;
            String id = b.id();
            if (id.startsWith("tab")) {
                tab = Integer.parseInt(id.substring(3));
                scroll = 0;
            } else if (id.startsWith("group")) {
                group = Integer.parseInt(id.substring(5));
            } else if (id.equals("prepare")) {
                prepare();
            } else if (id.equals("favorite")) {
                toggleFavorite();
            } else if (id.equals("repeat")) {
                StationFocus.send(WorkAction.BENCH_AGAIN);
            } else if (id.equals("viewer")) {
                BenchOffersPacket.Entry e = entry(selected);
                if (e != null) com.otectus.immersivetanning.client.compat.RecipeViewer.show(e.result());
            }
            return true;
        }
        for (Object[] row : rows) {
            int ry = (int) row[1];
            if (my >= ry && my < ry + 18 && mx >= x + 7 && mx < x + w - 8) {
                ResourceLocation id = (ResourceLocation) row[0];
                if (mx >= x + w - 24) {
                    selected = id;
                    toggleFavorite();
                } else if (id.equals(selected)) {
                    prepare();
                } else {
                    selected = id;
                    group = 0;
                    BenchOffersPacket.Entry e = entry(id);
                    if (e != null && offers.lastFinish() != null) {
                        for (int i = 0; i < e.groups().size(); i++) {
                            BenchOffersPacket.Group gr = e.groups().get(i);
                            boolean sameTrait = gr.trait() == null ? offers.lastTrait() == null : gr.trait().id().equals(offers.lastTrait());
                            if (gr.finish() == offers.lastFinish() && sameTrait) group = i;
                        }
                    }
                }
                return true;
            }
        }
        return true;
    }

    private void prepare() {
        BenchOffersPacket.Entry e = entry(selected);
        if (e == null || !e.craftable() || e.groups().isEmpty()) return;
        BenchOffersPacket.Group gr = e.groups().get(Math.min(group, e.groups().size() - 1));
        StationFocus.send(WorkAction.BENCH_PREPARE, 0, new int[]{gr.finish().ordinal()}, new short[0], new short[0], e.recipe(),
                gr.trait() == null ? null : gr.trait().id());
    }

    private void toggleFavorite() {
        if (selected == null) return;
        List<String> favorites = new ArrayList<>(ClientConfig.favorites());
        String id = selected.toString();
        if (!favorites.remove(id)) favorites.add(id);
        ClientConfig.FAVORITE_PATTERNS.set(favorites);
        ClientConfig.SPEC.save();
    }

    boolean scroll(double mx, double my, double delta) {
        if (!covers(mx, my)) return false;
        scroll = Math.max(0, scroll - (int) Math.signum(delta));
        return true;
    }

    boolean key(int key, int scan, int modifiers) {
        if (search != null && search.isFocused()) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                search.setFocused(false);
                return true;
            }
            return search.keyPressed(key, scan, modifiers) || true;
        }
        // Keyboard navigation: Left/Right or Tab switch tabs, [/] cycle leather group, / or Ctrl+F search, F favorite, R repeat, Up/Down/Enter select & prepare.
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_SLASH || (key == org.lwjgl.glfw.GLFW.GLFW_KEY_F && (modifiers & org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0)) {
            if (search != null) {
                search.setFocused(true);
                return true;
            }
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT || key == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT || key == org.lwjgl.glfw.GLFW.GLFW_KEY_TAB) {
            int dir = (key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT || (key == org.lwjgl.glfw.GLFW.GLFW_KEY_TAB && (modifiers & org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT) != 0)) ? -1 : 1;
            tab = Math.floorMod(tab + dir, TABS.length);
            scroll = 0;
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_BRACKET || key == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_BRACKET) {
            BenchOffersPacket.Entry chosen = entry(selected);
            if (chosen != null && !chosen.groups().isEmpty()) {
                int dir = key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_BRACKET ? -1 : 1;
                group = Math.floorMod(group + dir, chosen.groups().size());
                return true;
            }
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_F && selected != null) {
            toggleFavorite();
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_R && offers != null && offers.lastRecipe() != null) {
            StationFocus.send(WorkAction.BENCH_AGAIN);
            return true;
        }
        List<BenchOffersPacket.Entry> list = visible();
        if (list.isEmpty()) return false;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN || key == org.lwjgl.glfw.GLFW.GLFW_KEY_UP) {
            int at = 0;
            for (int i = 0; i < list.size(); i++) if (list.get(i).recipe().equals(selected)) at = i;
            at = Math.floorMod(at + (key == org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN ? 1 : -1), list.size());
            selected = list.get(at).recipe();
            group = 0;
            if (at < scroll) scroll = at;
            if (at >= scroll + listRows) scroll = at - listRows + 1;
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
            prepare();
            return true;
        }
        return false;
    }

    /** Chooses a pattern (and the leather group by finish, when given) as a click on its row would. */
    void select(ResourceLocation recipe, @Nullable Finish finish) {
        selected = recipe;
        group = 0;
        BenchOffersPacket.Entry e = entry(recipe);
        if (e != null && finish != null) {
            for (int i = 0; i < e.groups().size(); i++) if (e.groups().get(i).finish() == finish) group = i;
        }
    }

    /** "Prepare" for the chosen pattern. */
    void prepareSelected() {
        prepare();
    }

    /** Whether a pattern is offered and makeable. */
    boolean makeable(ResourceLocation recipe) {
        BenchOffersPacket.Entry e = entry(recipe);
        return e != null && e.craftable();
    }

    boolean character(char c, int modifiers) {
        return search != null && search.isFocused() && search.charTyped(c, modifiers);
    }

    @Nullable
    static Finish finishOf(BenchOffersPacket.Group group) {
        return group.finish();
    }
}
