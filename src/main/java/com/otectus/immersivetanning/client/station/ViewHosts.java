package com.otectus.immersivetanning.client.station;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.client.StationNotices;
import com.otectus.immersivetanning.client.compat.diegesis.DiegesisView;
import com.otectus.immersivetanning.compat.diegesis.DiegesisSupport;
import com.otectus.immersivetanning.compat.diegesis.HostedStation;
import com.otectus.immersivetanning.config.ClientConfig;
import com.otectus.immersivetanning.work.WorkAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

/**
 * Who shows a focused view. The work is the same either way: one session, one {@link FocusScreen} taking every input, one
 * command path; a host only owns the camera.
 * <ul>
 *     <li><b>Diegesis</b> ({@link LibraryView}) holds the cinematic view, when it is there on both sides and
 *     {@code focus.cinematicHost} wants it.</li>
 *     <li><b>The built-in camera</b> ({@link StationFocus}) shows everything else: reduced motion (a cut) and stationary (no
 *     movement), which the library can not do; a station where no shot fits; a server without the library; and any view
 *     the library refused, ended or failed at.</li>
 * </ul>
 * All the moving is the built-in camera's: from the eyes to a station, from one of its shots to another, from one station to
 * the next, and back. Once it stands at the shot the library's camera goes there too, unseen (the built-in one has the last
 * word while it shows the view: {@code CameraMixin}), and only then does the built-in one let go; it takes over again from
 * wherever the library's stands. Until its camera is home again the library holds back uses of every other station's block,
 * and leaving a view must give back control at once, so its own flights are kept to the shortest it has (a frame or two). What
 * it can not do, or will not, is therefore never seen either: the built-in camera simply goes on.
 */
public final class ViewHosts {
    /** Who shows the view of a session now. */
    public enum Presenter {
        BUILT_IN,
        /** The built-in camera, until the library can join it. */
        WAITING,
        /** The built-in camera, on its way to a shot or at it, with the library's following. */
        JOINING,
        LIBRARY
    }

    /** How long the server may take to let a session in, in client ticks. */
    private static final int CONFIRM_TICKS = 60;
    /** How many frames the library's camera has to get to another shot: one by way of the scene's own, one there, one to spare. */
    private static final int FOLLOW_FRAMES = 3;

    @Nullable
    private static LibraryView library;
    private static boolean failed;
    @Nullable
    private static String fallback;

    /** From client setup. */
    public static void init() {
        if (DiegesisSupport.available()) guard(() -> library = new DiegesisView());
    }

    private static boolean working() {
        return library != null && !failed;
    }

    // ------------------------------------------------------------------ what focus asks

    private static boolean wanted(StationFocus.Session s) {
        return working() && DiegesisSupport.available() && ClientConfig.get(ClientConfig.CINEMATIC_HOST) == ClientConfig.CinematicHost.DIEGESIS
                && ClientConfig.get(ClientConfig.CAMERA_MODE) == ClientConfig.CameraMode.CINEMATIC && s.shot != null && !s.stationary
                && station(s) != null;
    }

    /** A view was opened, or its mode changed: it goes to the library where it should and can. */
    static void present(StationFocus.Session s) {
        s.presenter = wanted(s) ? Presenter.WAITING : Presenter.BUILT_IN;
    }

    /** Another session took the place of this one at the same station, under the same lease: its host goes on showing it. */
    static void adopt(StationFocus.Session from, StationFocus.Session to) {
        to.presenter = from.presenter;
        to.hostTicks = from.hostTicks;
        if (to.shot != from.shot) reframed(to);
    }

    /** The task, and with it the shot, of the view changed. */
    static void reframed(StationFocus.Session s) {
        if (s.shot == null) takeBack(s, "no shot of this task fits here");
        else if (hosted(s)) guard(() -> follow(s));
    }

    /** The library's camera has to go to the shot of the view: the built-in one shows it until it is there. */
    private static void follow(StationFocus.Session s) {
        if (s.presenter == Presenter.LIBRARY) StationFocus.resume(s);
        s.presenter = Presenter.JOINING;
        s.followFrames = 0;
        library.aim(s.task, s.shot);
    }

    /** The built-in camera shows the view from now on (the mode changed, or the library is no good for it). */
    static void takeBack(StationFocus.Session s, String reason) {
        if (s.presenter == Presenter.BUILT_IN) return;
        boolean told = hosted(s);
        builtIn(s, reason);
        ImmersiveTanning.LOGGER.debug("Immersive Tanning: the built-in camera shows the view at {} ({})", s.pos.toShortString(), reason);
        if (told && StationFocus.session() == s) StationFocus.send(WorkAction.PRESENT, 0);
    }

    private static void builtIn(StationFocus.Session s, String reason) {
        if (s.presenter == Presenter.LIBRARY) StationFocus.resume(s);
        s.presenter = Presenter.BUILT_IN;
        fallback = reason;
    }

    /** Once per client tick, while a view is open. */
    static void tick(StationFocus.Session s) {
        if (s.presenter == Presenter.WAITING) {
            if (!wanted(s)) takeBack(s, "the library is no longer wanted");
            else if (joinable(s)) guard(() -> {
                if (!library.busy()) begin(s);
            });
        } else if (hosted(s)) {
            guard(() -> {
                if (library.confirmed(s.pos)) return;
                if (!library.at(s.pos)) takeBack(s, "the server did not admit the session");
                else if (++s.hostTicks > CONFIRM_TICKS) takeBack(s, "the server did not answer");
            });
        }
    }

    /** Nothing that beginning a session would interrupt: no glide, no tool down, no screen over the work. */
    private static boolean joinable(StationFocus.Session s) {
        return Minecraft.getInstance().screen instanceof FocusScreen && !s.behavior.gestureActive() && StationFocus.arrived(s);
    }

    private static void begin(StationFocus.Session s) {
        Minecraft mc = Minecraft.getInstance();
        Screen work = mc.screen;
        HostedStation station = station(s);
        if (station == null || s.shot == null) return;
        StationFocus.send(WorkAction.PRESENT, 1);
        s.presenter = Presenter.JOINING; // the library asks for its child screens from here on
        s.hostTicks = 0;
        fallback = null;
        boolean begun = library.begin(station, s.pos, s.task, s.shot);
        if (mc.screen != work) mc.setScreen(work); // its own screen came to the front for a moment
        if (!begun) takeBack(s, "the library did not take the view");
    }

    /**
     * Before every frame, and so before the library looks for its screen in it: a screen that stood over the work and has
     * closed gives way to the work again, and a view whose library camera has arrived is the library's.
     */
    static void frame() {
        if (!working()) return;
        guard(() -> {
            library.frame();
            StationFocus.Session s = StationFocus.session();
            if (s == null || !hosted(s)) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null || library.ownScreen(mc.screen)) mc.setScreen(new FocusScreen());
            if (s.presenter == Presenter.JOINING && library.confirmed(s.pos) && library.arrival() >= 1F && StationFocus.arrived(s)
                    && ++s.followFrames > FOLLOW_FRAMES) s.presenter = Presenter.LIBRARY;
        });
    }

    @Nullable
    private static HostedStation station(StationFocus.Session s) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? null : HostedStation.of(mc.level.getBlockState(s.pos));
    }

    /** Whether a library session shows, or is arriving to show, this view. */
    private static boolean hosted(StationFocus.Session s) {
        return s.presenter == Presenter.JOINING || s.presenter == Presenter.LIBRARY;
    }

    // ------------------------------------------------------------------ what the library tells

    /** The server let the session at {@code pos} in, or its scene was loaded anew. */
    public static void opened(BlockPos pos) {
        StationFocus.Session s = StationFocus.session();
        if (s == null || !s.pos.equals(pos) || !hosted(s) || s.shot == null) return; // it was given up meanwhile
        guard(() -> follow(s));
    }

    /**
     * The session at {@code pos} ended. Leaving, and a server that ends the view, go their own way; until then, and when
     * only the session ended, the built-in camera holds the shot.
     */
    public static void closed(BlockPos pos) {
        StationFocus.Session s = StationFocus.session();
        if (s != null && s.pos.equals(pos) && hosted(s)) builtIn(s, "the library ended its session");
    }

    /** Whether a screen stands over a session of the library's at {@code pos} without ending it. */
    public static boolean child(BlockPos pos, @Nullable Screen screen) {
        StationFocus.Session s = StationFocus.session();
        return s != null && s.pos.equals(pos) && hosted(s) && (screen instanceof FocusScreen || StationFocus.suspends(screen));
    }

    /** The server's answer to {@code PRESENT}: it can not let a session in. */
    static void refused() {
        StationFocus.Session s = StationFocus.session();
        if (s != null && hosted(s)) guard(() -> {
            if (!library.confirmed(s.pos)) takeBack(s, "the server can not host views");
        });
    }

    // ------------------------------------------------------------------ what the camera asks

    /** Whether the built-in camera leaves the picture to the library. */
    static boolean libraryDraws(StationFocus.Session s) {
        return s.presenter == Presenter.LIBRARY;
    }

    /** Whether the library's camera is to take this view over from the built-in one. */
    static boolean joining(StationFocus.Session s) {
        return s.presenter == Presenter.WAITING || s.presenter == Presenter.JOINING;
    }

    /** Whether the library's camera is at a station of another mod's: nothing of ours moves the picture then. */
    static boolean elsewhere() {
        return working() && ask(() -> library.elsewhere());
    }

    /** The idle sway, for a view the library shows ({@code offset} in blocks). */
    public static Vec3 swayFor(BlockPos pos) {
        StationFocus.Session s = StationFocus.session();
        return s != null && s.pos.equals(pos) && libraryDraws(s) ? StationFocus.swayOffset(s) : Vec3.ZERO;
    }

    static void shotsReloaded() {
        if (working()) guard(() -> library.refresh());
    }

    static void reset() {
        fallback = null;
        if (working()) guard(() -> library.reset());
    }

    // ------------------------------------------------------------------ failure

    /** Runs something that touches the library; a failure turns it off for this game, and the built-in camera takes over. */
    private static void guard(Runnable use) {
        try {
            use.run();
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    private static boolean ask(BooleanSupplier question) {
        boolean[] answer = {false};
        guard(() -> answer[0] = question.getAsBoolean());
        return answer[0];
    }

    /** The library can not be used any more in this game: a view it shows goes on with the built-in camera. */
    public static void fail(Throwable why) {
        if (failed) return;
        failed = true;
        ImmersiveTanning.LOGGER.error("Immersive Tanning: Diegesis {} failed; the built-in camera shows the stations until the game restarts"
                + " (nothing about any work changes)", DiegesisSupport.version(), why);
        StationFocus.Session s = StationFocus.session();
        if (s == null || s.presenter == Presenter.BUILT_IN) return;
        takeBack(s, "the library failed: " + why);
        StationNotices.show(Component.translatable("message.immersive_tanning.focus_host_failed"), false);
    }

    // ------------------------------------------------------------------ diagnostics

    /** Who shows the open view, or null when there is none. */
    @Nullable
    public static Presenter presenter() {
        StationFocus.Session s = StationFocus.session();
        return s == null ? null : s.presenter;
    }

    /**
     * Whether the library shows the view at {@code pos}: its camera draws it, at that station, with the server's leave.
     * Checks ask this, so that the built-in camera can not pass for the library.
     */
    public static boolean libraryShows(BlockPos pos) {
        StationFocus.Session s = StationFocus.session();
        return s != null && s.pos.equals(pos) && s.presenter == Presenter.LIBRARY && working()
                && ask(() -> library.confirmed(pos) && library.at(pos));
    }

    /** Why the built-in camera took the last view the library was to show, or null. */
    @Nullable
    public static String fallback() {
        return fallback;
    }

    private ViewHosts() {}
}
