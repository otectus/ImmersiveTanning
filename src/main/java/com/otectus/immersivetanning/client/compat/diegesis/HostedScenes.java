package com.otectus.immersivetanning.client.compat.diegesis;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.otectus.immersivetanning.client.station.StationShots;
import com.otectus.immersivetanning.compat.diegesis.HostedStation;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The Diegesis scene of a station, as the library's scene JSON: a camera and nothing else. There is nothing in it to touch
 * or carry; the hide, the liquor, the panels, the tools and the hands are drawn by the station's own renderer, in both
 * hosts and for everyone around.
 *
 * <p>The camera's shots are {@link StationShots}, so a station is framed the same whoever shows it. The scene's own shot is
 * the one the view opens with; every other shot of the station is a glance that only code looks at, because the library
 * binds a scene when a station first appears on a client and not when a player opens it.</p>
 *
 * <p>Plain JSON, with no type of the library's: its codec is the check (and tolerates older and newer releases).</p>
 */
public final class HostedScenes {
    /** How long the library's camera takes to join the built-in one, and to let go: its shortest flight ({@code ViewHosts}). */
    static final float JOIN_SECONDS = 0.01F;
    /** How wide round the line of sight, at the work, people and animals in the way dissolve, and how softly (pixels). */
    static final float CLEAR_RADIUS = 9F;
    static final float CLEAR_SOFT = 8F;

    /** The tasks worked at a station, the one it is framed for by itself first. */
    public static List<StationShots.Task> tasks(HostedStation station) {
        return switch (station) {
            case RACK -> List.of(StationShots.Task.FLESHING, StationShots.Task.FINISHING);
            case VAT -> List.of(StationShots.Task.VAT);
            case BENCH -> List.of(StationShots.Task.BENCH, StationShots.Task.STITCHING, StationShots.Task.RESULT);
        };
    }

    /**
     * @param opening the shot the view opens with
     * @param fov     the player's field of view for every shot, or 0 for each shot's own
     */
    public static JsonObject json(HostedStation station, StationShots.Shot opening, int fov) {
        JsonObject camera = shot(opening, fov);
        camera.addProperty("transition", JOIN_SECONDS);
        camera.addProperty("keep_width", 0F);    // the field of view the built-in camera has, in a window of any shape
        JsonArray glances = new JsonArray();
        for (StationShots.Task task : tasks(station)) {
            for (StationShots.Shot shot : StationShots.shots(task)) {
                JsonObject glance = shot(shot, fov);
                glance.addProperty("id", StationShots.id(task, shot));
                glance.addProperty("time", 0F);      // the built-in camera glides; this one follows
                glance.addProperty("back_on_take", false);
                glance.addProperty("back_zone", 0F);
                glance.addProperty("hint", false);
                glances.add(glance);
            }
        }
        camera.add("glances", glances);
        // The next station is reached through the station keys, which ask the server for a lease there.
        JsonObject neighbors = new JsonObject();
        neighbors.addProperty("enabled", false);
        neighbors.addProperty("keys", false);
        neighbors.addProperty("hint", false);
        camera.add("neighbors", neighbors);

        JsonObject ui = new JsonObject();
        ui.addProperty("hide_hud", false);       // health, hotbar and notices stay, as with the built-in camera
        ui.addProperty("hide_chat", false);
        ui.addProperty("hide_player", true);     // the shot can stand where the player's head is
        ui.addProperty("inventory_panel", false);
        ui.addProperty("hover_outline", false);
        ui.addProperty("sounds", false);
        JsonObject hud = new JsonObject();
        hud.addProperty("slide", false);
        hud.addProperty("keep_vignette", true);  // what warns the player (frost, the vignette) stays too

        // People and animals in the way dissolve. Blocks never do (StationShots: a shot that does not fit is not used), and
        // neither do world particles: the flecks, drips and splashes of the work itself are such.
        JsonObject clear = new JsonObject();
        clear.addProperty("entities", true);
        clear.addProperty("particles", false);
        clear.addProperty("blocks", false);
        clear.addProperty("radius", CLEAR_RADIUS);
        clear.addProperty("soft", CLEAR_SOFT);

        JsonObject gains = new JsonObject();
        gains.addProperty("enabled", false);

        JsonObject scene = new JsonObject();
        scene.add("camera", camera);
        scene.add("interface", ui);
        scene.add("hud", hud);
        scene.add("clear_view", clear);
        scene.add("gains", gains);
        scene.addProperty("idle_visible", false);
        scene.addProperty("put_away", false);
        return scene;
    }

    private static JsonObject shot(StationShots.Shot shot, int fov) {
        JsonObject out = new JsonObject();
        out.add("position", point(shot.position()));
        out.add("target", point(shot.target()));
        out.addProperty("fov", fov > 0 ? (float) fov : shot.fov());
        return out;
    }

    private static JsonArray point(Vec3 at) {
        JsonArray out = new JsonArray();
        out.add((float) at.x);
        out.add((float) at.y);
        out.add((float) at.z);
        return out;
    }

    private HostedScenes() {}
}
