package com.otectus.immersivetanning.mixin;

import com.otectus.immersivetanning.compat.geneticanimals.GeneticAnimalsHooks;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.util.List;
import java.util.Set;

/**
 * Adds the Genetic Animals hooks ({@code compat.eanimod.*}) only when that mod is in the loading mod list, validates
 * each optional target class and method bytecode BEFORE applying the mixin, and checks each hook once its class is
 * transformed: a hook whose target changed or did not take is recorded as failed ({@link GeneticAnimalsHooks}) and
 * logged once, and that path keeps Genetic Animals' own behaviour without crashing.
 */
public final class TanningMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("immersive_tanning");
    private static final String COMPAT = ".compat.eanimod.";
    private static final List<String> GENETIC_ANIMALS = List.of("compat.eanimod.EnhancedAnimalAbstractMixin",
            "compat.eanimod.EnhancedAnimalRideableAbstractMixin", "compat.eanimod.EanimodVillagerTradesMixin");

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!mixinClassName.contains(COMPAT)) return true;
        if (!GeneticAnimalsHooks.present()) return false;
        try {
            ClassNode node = MixinService.getService().getBytecodeProvider().getClassNode(targetClassName, false);
            if (node == null) {
                failTargetHooks(targetClassName, "target class not found");
                return false;
            }
            boolean anyMatching = false;
            for (GeneticAnimalsHooks.Hook hook : GeneticAnimalsHooks.Hook.values()) {
                if (!hook.targetClass.equals(targetClassName)) continue;
                if (hasMethod(node, hook.targetMethod)) {
                    anyMatching = true;
                } else {
                    GeneticAnimalsHooks.record(hook, false);
                    LOGGER.warn("Genetic Animals {}: target method {}#{} was not found before mixin application; skipping that hook so native behaviour stays intact (verified against 0.11.12).",
                            GeneticAnimalsHooks.version(), targetClassName, hook.targetMethod);
                }
            }
            return anyMatching;
        } catch (Throwable t) {
            failTargetHooks(targetClassName, t.getClass().getSimpleName() + ": " + t.getMessage());
            return false;
        }
    }

    private static void failTargetHooks(String targetClassName, String reason) {
        for (GeneticAnimalsHooks.Hook hook : GeneticAnimalsHooks.Hook.values()) {
            if (!hook.targetClass.equals(targetClassName)) continue;
            GeneticAnimalsHooks.record(hook, false);
        }
        LOGGER.warn("Genetic Animals {}: could not verify target {} before mixin application ({}); disabling optional hook cleanly (verified against 0.11.12).",
                GeneticAnimalsHooks.version(), targetClassName, reason);
    }

    private static boolean hasMethod(ClassNode node, String methodName) {
        if (methodName == null) return true;
        for (MethodNode m : node.methods) {
            if (methodName.equals(m.name)) return true;
        }
        return false;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return GeneticAnimalsHooks.present() ? GENETIC_ANIMALS : null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (!mixinClassName.contains(COMPAT) && !mixinClassName.endsWith(".LivingEntityMixin")) return;
        for (GeneticAnimalsHooks.Hook hook : GeneticAnimalsHooks.Hook.values()) {
            if (!hook.targetClass.equals(targetClassName)) continue;
            boolean applied = true;
            for (String handler : hook.handlers) applied &= calls(targetClass, hook.targetMethod, handler);
            GeneticAnimalsHooks.record(hook, applied);
            if (applied) {
                LOGGER.debug("Immersive Tanning: hook {} applied to {}", hook, targetClassName);
            } else if (hook == GeneticAnimalsHooks.Hook.DEATH_DROPS) {
                if (GeneticAnimalsHooks.present()) {
                    LOGGER.error("Immersive Tanning: another mod has rewritten LivingEntity#dropAllDeathLoot, so death drops cannot be told from carried cargo; Genetic Animals drops will be left untouched.");
                } else {
                    LOGGER.warn("Immersive Tanning: another mod has rewritten LivingEntity#dropAllDeathLoot; death-drop cargo provenance tracking is unavailable.");
                }
            } else {
                LOGGER.error("Genetic Animals {}: hook {} did not apply to {}#{}; that path keeps Genetic Animals' own behaviour."
                        + " Immersive Tanning's integration is verified against 0.11.12.", GeneticAnimalsHooks.version(), hook, targetClassName, hook.targetMethod);
            }
        }
    }

    /** Whether the target method (any, if null) now calls the handler (Mixin merges handlers under a prefixed name). */
    private static boolean calls(ClassNode target, String method, String handler) {
        for (MethodNode m : target.methods) {
            if (method != null && !m.name.equals(method)) continue;
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode call && call.name.endsWith(handler)) return true;
            }
        }
        return false;
    }
}
