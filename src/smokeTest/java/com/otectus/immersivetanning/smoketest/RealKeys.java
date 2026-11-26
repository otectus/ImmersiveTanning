package com.otectus.immersivetanning.smoketest;

import com.otectus.immersivetanning.ImmersiveTanning;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/**
 * Physical key presses for the smoke test, through {@code tools/smoke_keys.py} (X11's XTEST, so also under a headless
 * gamescope): the arrow keys that move a tool are read from the keyboard itself, which no event a test makes up reaches.
 * Only with {@code -PrealKeys}; keys go to whatever window has the X focus.
 */
final class RealKeys {
    private static final String SCRIPT = System.getProperty("immersive_tanning.smoketest.keys");
    private static Writer pipe;

    static boolean available() {
        return SCRIPT != null;
    }

    static void down(String key) {
        send("down " + key);
    }

    static void up(String key) {
        send("up " + key);
    }

    static void tap(String key) {
        send("tap " + key);
    }

    static void releaseAll() {
        send("release");
    }

    private static void send(String command) {
        if (SCRIPT == null) return;
        try {
            if (pipe == null) {
                Process process = new ProcessBuilder("python3", "-I", SCRIPT).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                pipe = process.outputWriter(StandardCharsets.UTF_8);
            }
            pipe.write(command + "\n");
            pipe.flush();
        } catch (IOException e) {
            ImmersiveTanning.LOGGER.error("SMOKETEST could not press a key", e);
        }
    }

    private RealKeys() {}
}
