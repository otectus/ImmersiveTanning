package com.otectus.immersivetanning.smoketest;

import com.otectus.immersivetanning.blockentity.TannersRackBlockEntity;
import com.otectus.immersivetanning.client.station.StationFocus;
import com.otectus.immersivetanning.minigame.FleshingSurface;
import com.otectus.immersivetanning.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The client half of the server checks ({@code -PjoinServer=host:port}): joins a running server (a dedicated one, or the
 * world a {@link LanHost} has opened), and once it is an operator there places a rack by command, leans in with a raw hide,
 * scrapes through the focus screen and leaves, so the station packets cross a real connection both ways.
 */
final class ServerJoinCheck {
    private static int phase;
    private static int ticks;
    private static BlockPos rack;
    private static float coverageBefore;

    static void connect(Minecraft mc, String address) {
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address), new ServerData("Immersive Tanning check", address, false), false);
    }

    /** One client tick in the joined world; true once the check is over (passed or not). */
    static boolean tick(Minecraft mc, Map<String, Object> checks) {
        ticks++;
        FocusDriver.tick();
        switch (phase) {
            case 0 -> {
                if (ticks < 60) return false;
                checks.put("join_connected_to_the_server", mc.getConnection() != null && mc.getCurrentServer() != null);
                next();
            }
            case 1 -> {
                if (mc.player.hasPermissions(2)) {
                    rack = mc.player.blockPosition().relative(Direction.NORTH, 2);
                    mc.player.connection.sendCommand("setblock " + rack.getX() + " " + rack.getY() + " " + rack.getZ()
                            + " immersive_tanning:tanners_rack[facing=south]");
                    mc.player.connection.sendCommand("give @s immersive_tanning:tanners_knife");
                    mc.player.connection.sendCommand("give @s immersive_tanning:large_hide");
                    next();
                } else if (ticks > 1200) {
                    checks.put("join_made_operator", false);
                    return true;
                }
            }
            case 2 -> {
                if (ticks == 30) {
                    Inventory inv = mc.player.getInventory();
                    for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
                        if (inv.getItem(slot).is(ModItems.rawHide(com.otectus.immersivetanning.hide.HideSize.LARGE))) inv.selected = slot;
                    }
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(rack).add(0, 0.5, 0), Direction.UP, rack, false));
                }
                TannersRackBlockEntity be = rack();
                if (ticks > 30 && be != null && be.mode() == TannersRackBlockEntity.Mode.RAW && FocusDriver.focusedAt(rack) && be.work() != null) {
                    checks.put("join_focus_opens_on_the_server", true);
                    next();
                } else if (ticks > 300) {
                    checks.put("join_focus_opens_on_the_server", false);
                    return true;
                }
            }
            case 3 -> {
                if (ticks > 40 && settled(rack)) {
                    checks.put("join_view_shown_as_expected", true);
                    stroke(0.5F);
                    next();
                } else if (ticks > 200) {
                    checks.put("join_view_shown_as_expected", false);
                    return true;
                }
            }
            case 4 -> {
                if (scraped(checks, "join_stroke_scrapes_on_the_server")) next();
                else if (checks.containsKey("join_stroke_scrapes_on_the_server")) return true;
            }
            case 5 -> {
                // Another player here leans in to watch (LanHost): the next stroke is for them.
                if (mc.level.players().size() > 1 && ticks < 200) return false;
                stroke(0.3F);
                next();
            }
            case 6 -> {
                if (scraped(checks, "join_second_stroke_scrapes_too")) {
                    checks.put("join_view_still_shown_as_expected", settled(rack));
                    FocusDriver.wait(mc.level.players().size() > 1 ? 160 : 10);
                    FocusDriver.key(GLFW.GLFW_KEY_ESCAPE);
                    next();
                } else if (checks.containsKey("join_second_stroke_scrapes_too")) {
                    return true;
                }
            }
            default -> {
                if (!StationFocus.active() && FocusDriver.idle() && ticks > 10) {
                    checks.put("join_left_the_station", true);
                    return true;
                }
                if (ticks > 400) {
                    checks.put("join_left_the_station", false);
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether the focused view is open at {@code pos}. */
    static boolean settled(BlockPos pos) {
        return FocusDriver.focusedAt(pos);
    }

    private static void stroke(float v) {
        coverageBefore = rack().work().surface().coverage();
        List<Vec3> stroke = new ArrayList<>();
        for (int i = 0; i <= 24; i++) stroke.add(FocusDriver.hide(0.15F + 0.7F * i / 24F, v));
        FocusDriver.drag(rack, stroke, 8);
    }

    /** Whether the stroke has come back from the server as scraped flesh; a check that is false after a while. */
    private static boolean scraped(Map<String, Object> checks, String check) {
        TannersRackBlockEntity be = rack();
        FleshingSurface surface = be == null || be.work() == null ? null : be.work().surface();
        boolean done = FocusDriver.idle() && surface != null && surface.coverage() > coverageBefore;
        if (done || ticks > 400) {
            checks.put(check, done);
            checks.put(check + "_detail", "clean " + coverageBefore + " -> " + (surface == null ? "?" : surface.coverage())
                    + ", last refusal " + StationFocus.lastRefusal());
        }
        return done;
    }

    private static void next() {
        phase++;
        ticks = 0;
    }

    private static TannersRackBlockEntity rack() {
        return Minecraft.getInstance().level.getBlockEntity(rack) instanceof TannersRackBlockEntity be ? be : null;
    }

    private ServerJoinCheck() {}
}
