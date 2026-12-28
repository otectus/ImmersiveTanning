package com.otectus.immersivetanning.smoketest;

import com.otectus.immersivetanning.client.station.FocusScreen;
import com.otectus.immersivetanning.client.station.PointerRay;
import com.otectus.immersivetanning.client.station.StationFocus;
import com.otectus.immersivetanning.station.BenchGeometry;
import com.otectus.immersivetanning.station.RackGeometry;
import com.otectus.immersivetanning.station.StationFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Drives station focus on NeoForge 1.21.1 with real mouse and key events delivered to {@link FocusScreen}. */
final class FocusDriver {
    private record Step(Runnable run, boolean[] live) {}

    private static final Deque<Step> QUEUE = new ArrayDeque<>();
    private static final boolean[] ALWAYS = {true};
    private static double lastX;
    private static double lastY;

    static boolean idle() {
        return QUEUE.isEmpty();
    }

    static void clear() {
        QUEUE.clear();
    }

    static void tick() {
        while (!QUEUE.isEmpty()) {
            Step next = QUEUE.poll();
            if (!next.live()[0]) continue;
            next.run().run();
            return;
        }
    }

    private static void add(Runnable step) {
        QUEUE.add(new Step(step, ALWAYS));
    }

    private static void add(Runnable step, boolean[] live) {
        QUEUE.add(new Step(step, live));
    }

    @Nullable
    static FocusScreen screen() {
        return Minecraft.getInstance().screen instanceof FocusScreen screen ? screen : null;
    }

    static boolean focusedAt(BlockPos pos) {
        StationFocus.Session s = StationFocus.session();
        return s != null && s.pos.equals(pos) && screen() != null && PointerRay.valid();
    }

    static Direction facing(BlockPos pos) {
        return StationFrame.facing(Minecraft.getInstance().level.getBlockState(pos));
    }

    @Nullable
    static float[] gui(BlockPos pos, Vec3 localPx) {
        return PointerRay.projectLocal(pos, facing(pos), localPx);
    }

    static Vec3 hide(float u, float v) {
        float[] p = RackGeometry.fleshPoint(u, v);
        return new Vec3(p[0], p[1], p[2]);
    }

    static Vec3 plane(float wx, float wy) {
        return BenchGeometry.point(wx, wy);
    }

    static void wait(int ticks) {
        for (int i = 0; i < ticks; i++) add(() -> {});
    }

    static void run(Runnable step) {
        add(step);
    }

    static void rotatePanel(float degrees) {
        FocusScreen screen = screen();
        if (screen == null) return;
        int detents = Math.round(degrees / 15F);
        for (int i = 0; i < Math.abs(detents); i++) screen.mouseScrolled(lastX, lastY, 0.0, Math.signum(detents));
    }

    static void click(BlockPos pos, Vec3 localPx) {
        add(() -> {
            FocusScreen s = screen();
            float[] at = gui(pos, localPx);
            if (s == null || at == null) return;
            lastX = at[0];
            lastY = at[1];
            s.mouseMoved(at[0], at[1]);
            s.mouseClicked(at[0], at[1], 0);
        });
        add(() -> {
            FocusScreen s = screen();
            if (s != null) s.mouseReleased(lastX, lastY, 0);
        });
        wait(2);
    }

    static void drag(BlockPos pos, List<Vec3> path, int ticks, @Nullable Runnable midway, @Nullable java.util.function.BooleanSupplier guard) {
        boolean[] live = {true};
        add(() -> {
            FocusScreen s = screen();
            float[] at = gui(pos, path.get(0));
            if ((guard != null && !guard.getAsBoolean()) || s == null || at == null) {
                live[0] = false;
                return;
            }
            lastX = at[0];
            lastY = at[1];
            s.mouseMoved(at[0], at[1]);
            s.mouseClicked(at[0], at[1], 0);
        });
        int per = Math.max(1, (int) Math.ceil((path.size() - 1) / (double) Math.max(1, ticks)));
        boolean ran = midway == null;
        for (int start = 1; start < path.size(); start += per) {
            final int from = start;
            final int to = Math.min(path.size(), start + per);
            add(() -> {
                FocusScreen s = screen();
                if (s == null) return;
                for (int i = from; i < to; i++) {
                    float[] at = gui(pos, path.get(i));
                    if (at == null) continue;
                    s.mouseDragged(at[0], at[1], 0, at[0] - lastX, at[1] - lastY);
                    lastX = at[0];
                    lastY = at[1];
                }
            }, live);
            if (!ran && to >= path.size() / 2) {
                add(() -> {}, live);
                add(midway, live);
                ran = true;
            }
        }
        add(() -> {
            FocusScreen s = screen();
            if (s != null) s.mouseReleased(lastX, lastY, 0);
        }, live);
        add(() -> {}, live);
        add(() -> {}, live);
    }

    static void key(int glfwKey) {
        add(() -> {
            FocusScreen s = screen();
            if (s != null) {
                s.keyPressed(glfwKey, 0, 0);
                s.keyReleased(glfwKey, 0, 0);
            }
        });
        wait(1);
    }

    static List<Vec3> line(Vec3 a, Vec3 b, int points) {
        List<Vec3> out = new ArrayList<>();
        for (int i = 0; i <= points; i++) out.add(a.lerp(b, i / (double) points));
        return out;
    }

    private FocusDriver() {}
}
