package com.otectus.immersivetanning.test;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.config.ServerConfig;
import com.otectus.immersivetanning.recipe.TanningData;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.gametest.GameTestHolder;

import java.nio.file.Path;

/**
 * Every batch runs on the server config's defaults, held in memory. The world's config file autosaves on each change
 * and Forge's watcher thread reloads it while the server thread keeps changing values, so tests that change a value
 * (and put it back) could leave a half-written or stale file behind for later tests and runs.
 */
@GameTestHolder(ImmersiveTanning.MOD_ID)
public final class TestConfig {

    @BeforeBatch(batch = "defaultBatch")
    public static void defaultBatch(ServerLevel level) {
        defaults(level);
    }

    @BeforeBatch(batch = "datapack_reload")
    public static void datapackReloadBatch(ServerLevel level) {
        defaults(level);
    }

    /** Default config in memory (no file, no watcher) and the bench recipes rebuilt from it. */
    private static void defaults(ServerLevel level) {
        CommentedConfig cfg = CommentedConfig.inMemory();
        ServerConfig.SPEC.correct(cfg);
        ServerConfig.SPEC.acceptConfig(wrap(cfg));
        TanningData.rebuild(level.getServer());
    }

    private static IConfigSpec.ILoadedConfig wrap(CommentedConfig config) {
        try {
            var ctor = Class.forName("net.neoforged.fml.config.LoadedConfig")
                    .getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
            ctor.setAccessible(true);
            return (IConfigSpec.ILoadedConfig) ctor.newInstance(config, null, null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not adapt NightConfig to NeoForge LoadedConfig", e);
        }
    }

    private TestConfig() {}
}
