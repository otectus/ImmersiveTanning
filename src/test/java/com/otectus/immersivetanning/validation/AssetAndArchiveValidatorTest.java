package com.otectus.immersivetanning.validation;

import com.otectus.immersivetanning.validation.AssetAndArchiveValidator.Platform;
import com.otectus.immersivetanning.validation.AssetAndArchiveValidator.ValidationResult;
import com.otectus.immersivetanning.validation.AssetAndArchiveValidator.Violation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared live-resource + negative-mutation test suite executed by both Forge 1.20.1 and NeoForge 1.21.1 {@code test} tasks.
 * All mutations operate exclusively on temporary copies under {@code @TempDir}; the working tree is never touched.
 */
class AssetAndArchiveValidatorTest {

    private static Platform activePlatform() {
        return Platform.fromString(System.getProperty("immersive_tanning.validation.platform", "forge"));
    }

    private static String expectedVersion() {
        return System.getProperty("immersive_tanning.validation.version", "1.4.2");
    }

    private static Path processedResources() {
        String p = System.getProperty("immersive_tanning.validation.resources");
        if (p == null || p.isBlank()) throw new IllegalStateException("Missing immersive_tanning.validation.resources");
        return Path.of(p);
    }

    private static Path compiledClasses() {
        String p = System.getProperty("immersive_tanning.validation.classes");
        if (p == null || p.isBlank()) throw new IllegalStateException("Missing immersive_tanning.validation.classes");
        return Path.of(p);
    }

    private static Path peerResources() {
        String p = System.getProperty("immersive_tanning.validation.peerResources");
        return p == null || p.isBlank() ? null : Path.of(p);
    }

    /** Exact pre-fix NeoForge awl.json from commit 81b9282092b50c1400c009024eae66d8e8afd13b. */
    private static final String PRE_FIX_FORGE_LOADER_AWL_JSON = """
            {
              "loader": "forge:separate_transforms",
              "gui_light": "front",
              "textures": {
                "particle": "immersive_tanning:item/awl"
              },
              "base": {
                "parent": "immersive_tanning:item/awl_held"
              },
              "perspectives": {
                "gui": {
                  "parent": "minecraft:item/generated",
                  "textures": {
                    "layer0": "immersive_tanning:item/awl"
                  }
                }
              }
            }
            """;

    @Test
    void liveProcessedResourcesAndBytecodePassAllChecks() throws IOException {
        Platform platform = activePlatform();
        ValidationResult result = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), processedResources(), compiledClasses(), peerResources(), Set.of());
        assertTrue(result.isValid(), () -> "Live " + platform.id + " build failed validation:\n" + result.formatReport());
        assertEquals(17, result.discoveredItems().size(), "Expected all 17 registered items (including loop-registered hides & leathers)");
        assertEquals(3, result.discoveredBlocks().size(), "Expected all 3 registered station blocks");
    }

    @Test
    void wrongPlatformLoaderFailsIndependentlyForEachToolOnBothPlatforms(@TempDir Path temp) throws IOException {
        // 1. NeoForge with pre-fix forge:separate_transforms on awl.json and tanners_knife.json independently
        for (String tool : List.of("awl", "tanners_knife")) {
            Path copy = copyResourcesForPlatform(temp.resolve("neo_" + tool), Platform.NEOFORGE);
            Path modelFile = copy.resolve("assets/immersive_tanning/models/item/" + tool + ".json");
            String mutated = Files.readString(modelFile, StandardCharsets.UTF_8)
                    .replace("\"neoforge:separate_transforms\"", "\"forge:separate_transforms\"");
            Files.writeString(modelFile, mutated, StandardCharsets.UTF_8);

            ValidationResult res = AssetAndArchiveValidator.validateDirectory(
                    Platform.NEOFORGE, expectedVersion(), copy, compiledClasses(), null, Set.of());
            assertViolation(res, v -> v.path().endsWith("models/item/" + tool + ".json")
                    && "loader".equals(v.field())
                    && "neoforge:separate_transforms".equals(v.expected())
                    && "forge:separate_transforms".equals(v.actual()),
                    "NeoForge wrong loader on " + tool + " must fail naming file and expected loader");
        }

        // Exact unchanged pre-fix NeoForge awl.json fixture check
        Path preFixCopy = copyResourcesForPlatform(temp.resolve("neo_prefix_exact"), Platform.NEOFORGE);
        Files.writeString(preFixCopy.resolve("assets/immersive_tanning/models/item/awl.json"),
                PRE_FIX_FORGE_LOADER_AWL_JSON, StandardCharsets.UTF_8);
        ValidationResult preFixRes = AssetAndArchiveValidator.validateDirectory(
                Platform.NEOFORGE, expectedVersion(), preFixCopy, compiledClasses(), null, Set.of());
        assertViolation(preFixRes, v -> v.path().equals("assets/immersive_tanning/models/item/awl.json")
                && "immersive_tanning:awl".equals(v.itemId())
                && "neoforge:separate_transforms".equals(v.expected())
                && "forge:separate_transforms".equals(v.actual()),
                "Exact pre-fix NeoForge awl.json fixture must trip validator");

        // 2. Reverse: Forge with neoforge:separate_transforms on awl.json and tanners_knife.json independently
        for (String tool : List.of("awl", "tanners_knife")) {
            Path copy = copyResourcesForPlatform(temp.resolve("forge_" + tool), Platform.FORGE);
            Path modelFile = copy.resolve("assets/immersive_tanning/models/item/" + tool + ".json");
            String mutated = Files.readString(modelFile, StandardCharsets.UTF_8)
                    .replace("\"forge:separate_transforms\"", "\"neoforge:separate_transforms\"");
            Files.writeString(modelFile, mutated, StandardCharsets.UTF_8);

            ValidationResult res = AssetAndArchiveValidator.validateDirectory(
                    Platform.FORGE, expectedVersion(), copy, compiledClasses(), null, Set.of());
            assertViolation(res, v -> v.path().endsWith("models/item/" + tool + ".json")
                    && "loader".equals(v.field())
                    && "forge:separate_transforms".equals(v.expected())
                    && "neoforge:separate_transforms".equals(v.actual()),
                    "Forge wrong loader on " + tool + " must fail naming file and expected loader");
        }
    }

    @Test
    void newlyRegisteredItemOrMissingEntryOrHeldParentOrMaterialSheetFails(@TempDir Path temp) throws IOException {
        Platform platform = activePlatform();

        // Case A: Newly registered item with no model JSON at all
        ValidationResult newItemRes = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), processedResources(), compiledClasses(), null, Set.of("brand_new_unmodeled_tool"));
        assertViolation(newItemRes, v -> "immersive_tanning:brand_new_unmodeled_tool".equals(v.itemId())
                && v.path().equals("assets/immersive_tanning/models/item/brand_new_unmodeled_tool.json"),
                "Newly registered item without model JSON must fail");

        // Case B: Remove a registered item's entry model (bark.json)
        Path noEntry = copyDir(processedResources(), temp.resolve("no_entry"));
        Files.delete(noEntry.resolve("assets/immersive_tanning/models/item/bark.json"));
        ValidationResult noEntryRes = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), noEntry, compiledClasses(), null, Set.of());
        assertViolation(noEntryRes, v -> "immersive_tanning:bark".equals(v.itemId())
                && v.path().equals("assets/immersive_tanning/models/item/bark.json"),
                "Missing registered item entry model must fail");

        // Case C: Remove held parent (awl_held.json)
        Path noHeld = copyDir(processedResources(), temp.resolve("no_held"));
        Files.delete(noHeld.resolve("assets/immersive_tanning/models/item/awl_held.json"));
        ValidationResult noHeldRes = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), noHeld, compiledClasses(), null, Set.of());
        assertViolation(noHeldRes, v -> "immersive_tanning:awl".equals(v.itemId())
                && v.field().contains("base.parent"),
                "Missing awl_held.json parent must fail");

        // Case D: Remove shared material sheet (textures/block/tool_materials.png)
        Path noSheet = copyDir(processedResources(), temp.resolve("no_sheet"));
        Files.delete(noSheet.resolve("assets/immersive_tanning/textures/block/tool_materials.png"));
        ValidationResult noSheetRes = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), noSheet, compiledClasses(), null, Set.of());
        assertViolation(noSheetRes, v -> v.path().equals("assets/immersive_tanning/textures/block/tool_materials.png"),
                "Missing shared tool_materials.png must fail");
    }

    @Test
    void swappedGuiSpritesMissingGuiPerspectiveBlankOrCorruptIconsFail(@TempDir Path temp) throws IOException {
        Platform platform = activePlatform();

        // Case A: Swap awl.png and tanners_knife.png PNG files on disk (files still exist and are valid 16x16 PNGs!)
        Path swappedPngs = copyDir(processedResources(), temp.resolve("swapped_pngs"));
        Path awlPng = swappedPngs.resolve("assets/immersive_tanning/textures/item/awl.png");
        Path knifePng = swappedPngs.resolve("assets/immersive_tanning/textures/item/tanners_knife.png");
        byte[] awlBytes = Files.readAllBytes(awlPng);
        byte[] knifeBytes = Files.readAllBytes(knifePng);
        Files.write(awlPng, knifeBytes);
        Files.write(knifePng, awlBytes);
        ValidationResult swappedRes = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), swappedPngs, compiledClasses(), null, Set.of());
        assertViolation(swappedRes, v -> "immersive_tanning:awl".equals(v.itemId()) && "argbSha256".equals(v.field()),
                "Swapping awl.png with tanners_knife.png must fail awl icon check");
        assertViolation(swappedRes, v -> "immersive_tanning:tanners_knife".equals(v.itemId()) && "argbSha256".equals(v.field()),
                "Swapping tanners_knife.png with awl.png must fail knife icon check");

        // Case B: Remove perspectives.gui from tanners_knife.json
        Path noGui = copyDir(processedResources(), temp.resolve("no_gui"));
        Path knifeJson = noGui.resolve("assets/immersive_tanning/models/item/tanners_knife.json");
        Files.writeString(knifeJson, """
                {
                  "loader": "%s",
                  "gui_light": "front",
                  "textures": { "particle": "immersive_tanning:item/tanners_knife" },
                  "base": { "parent": "immersive_tanning:item/tanners_knife_held" },
                  "perspectives": {}
                }
                """.formatted(platform.separateTransformsLoader), StandardCharsets.UTF_8);
        ValidationResult noGuiRes = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), noGui, compiledClasses(), null, Set.of());
        assertViolation(noGuiRes, v -> "immersive_tanning:tanners_knife".equals(v.itemId())
                && "perspectives.gui".equals(v.field()),
                "Removing perspectives.gui must fail");

        // Case C: Corrupt an icon PNG
        Path corrupt = copyDir(processedResources(), temp.resolve("corrupt_png"));
        Files.write(corrupt.resolve("assets/immersive_tanning/textures/item/awl.png"),
                new byte[]{0x01, 0x02, 0x03, 0x04});
        ValidationResult corruptRes = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), corrupt, compiledClasses(), null, Set.of());
        assertViolation(corruptRes, v -> v.path().equals("assets/immersive_tanning/textures/item/awl.png"),
                "Corrupted awl.png must fail");

        // Case D: Blank (100% transparent) 16x16 PNG
        Path blank = copyDir(processedResources(), temp.resolve("blank_png"));
        BufferedImage transparentImg = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        ImageIO.write(transparentImg, "PNG", blank.resolve("assets/immersive_tanning/textures/item/bark.png").toFile());
        ValidationResult blankRes = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), blank, compiledClasses(), null, Set.of());
        assertViolation(blankRes, v -> v.path().equals("assets/immersive_tanning/textures/item/bark.png")
                && v.actual().contains("blank"),
                "Blank 100% transparent sprite must fail");
    }

    @Test
    void omittingPngOnlyFromJarFailsWhileSourcesPassAndRejectsDevClassifiers(@TempDir Path temp) throws IOException {
        Platform platform = activePlatform();

        // Build a valid disposable release JAR from live processed resources + compiled classes
        Path cleanJar = temp.resolve("immersive-tanning-test-1.4.2.jar");
        buildDisposableJar(platform, cleanJar, processedResources(), compiledClasses(), entry -> true, null);

        ValidationResult cleanRes = AssetAndArchiveValidator.validateArchive(platform, expectedVersion(), cleanJar, null);
        assertTrue(cleanRes.isValid(), () -> "Clean disposable JAR should pass:\n" + cleanRes.formatReport());

        // Omit textures/item/awl.png ONLY from the JAR while processedResources on disk remain completely intact!
        Path missingPngJar = temp.resolve("immersive-tanning-missing-png-1.4.2.jar");
        buildDisposableJar(platform, missingPngJar, processedResources(), compiledClasses(),
                entry -> !entry.equals("assets/immersive_tanning/textures/item/awl.png"), null);

        ValidationResult sourceStillPasses = AssetAndArchiveValidator.validateDirectory(
                platform, expectedVersion(), processedResources(), compiledClasses(), null, Set.of());
        assertTrue(sourceStillPasses.isValid(), "On-disk resources remain intact");

        ValidationResult jarFails = AssetAndArchiveValidator.validateArchive(platform, expectedVersion(), missingPngJar, null);
        assertViolation(jarFails, v -> v.path().equals("assets/immersive_tanning/textures/item/awl.png")
                && "MISSING".equals(v.actual()),
                "Archive verification must fail when PNG is omitted from JAR without falling back to source files");

        // Reject accidental validation of -smoketest.jar or -sources.jar
        Path smokeJar = temp.resolve("immersive-tanning-1.4.2-smoketest.jar");
        Files.copy(cleanJar, smokeJar);
        ValidationResult smokeRes = AssetAndArchiveValidator.validateArchive(platform, expectedVersion(), smokeJar, null);
        assertViolation(smokeRes, v -> "classifier".equals(v.field()),
                "Validator must reject -smoketest.jar classifier");
    }

    @Test
    void negativeFixturesForBlockstateAliasCycleWorkPatternRecipePlaceholderDescriptorAndServerSafety(@TempDir Path temp) throws IOException {
        Platform platform = activePlatform();

        // 1. Missing blockstate
        Path noBs = copyDir(processedResources(), temp.resolve("no_bs"));
        Files.delete(noBs.resolve("assets/immersive_tanning/blockstates/tanners_rack.json"));
        assertViolation(AssetAndArchiveValidator.validateDirectory(platform, expectedVersion(), noBs, compiledClasses(), null, Set.of()),
                v -> v.path().equals("assets/immersive_tanning/blockstates/tanners_rack.json") && "blockstate".equals(v.field()),
                "Missing blockstate must fail");

        // 2. Broken texture alias & parent cycle
        Path brokenAlias = copyDir(processedResources(), temp.resolve("broken_alias"));
        Files.writeString(brokenAlias.resolve("assets/immersive_tanning/models/item/bark.json"), """
                {
                  "parent": "immersive_tanning:item/bark",
                  "textures": { "layer0": "#nonexistent_alias" },
                  "elements": [{
                    "from": [0, 0, 0], "to": [16, 16, 16],
                    "faces": { "north": { "texture": "#nonexistent_alias" } }
                  }]
                }
                """, StandardCharsets.UTF_8);
        ValidationResult aliasRes = AssetAndArchiveValidator.validateDirectory(platform, expectedVersion(), brokenAlias, compiledClasses(), null, Set.of());
        assertViolation(aliasRes, v -> v.path().endsWith("bark.json") && v.detail() != null && v.detail().contains("cycle"),
                "Parent cycle must fail");
        assertViolation(aliasRes, v -> v.path().endsWith("bark.json") && v.detail() != null && v.detail().contains("Broken texture alias"),
                "Broken #alias must fail");

        // 3. Invalid work pattern (dependency cycle + nonfinite pull)
        Path badPattern = copyDir(processedResources(), temp.resolve("bad_pattern"));
        Files.writeString(badPattern.resolve("data/immersive_tanning/immersive_tanning/work_patterns/strap.json"), """
                {
                  "schema_version": 1,
                  "panels": [
                    { "id": "a", "depends_on": ["b"], "outline": [[0.1, 0.1], [0.9, 0.1], [0.5, 0.9]] },
                    { "id": "b", "depends_on": ["a"], "outline": [[0.1, 0.1], [0.9, 0.1], [0.5, 0.9]] }
                  ],
                  "joins": [
                    { "id": "j", "a": {"panel": "a", "path": [[0.1,0.1],[0.9,0.1]]}, "b": {"panel": "b", "path": [[0.1,0.2],[0.9,0.2]]},
                      "actions": 4, "pull": { "min": 0.4, "ideal": 0.2, "max": 0.3 } }
                  ]
                }
                """, StandardCharsets.UTF_8);
        ValidationResult wpRes = AssetAndArchiveValidator.validateDirectory(platform, expectedVersion(), badPattern, compiledClasses(), null, Set.of());
        assertViolation(wpRes, v -> v.path().endsWith("work_patterns/strap.json") && "panels.depends_on".equals(v.field()),
                "WorkPattern cycle must fail");
        assertViolation(wpRes, v -> v.path().endsWith("work_patterns/strap.json") && "joins[0].pull".equals(v.field()),
                "Invalid WorkPattern pull bounds must fail");

        // 4. Wrong-platform recipe condition & unexpanded placeholder & wrong-loader metadata
        Path badMeta = copyDir(processedResources(), temp.resolve("bad_meta"));
        Files.writeString(badMeta.resolve(platform.forbiddenDescriptor), "modLoader=\"javafml\"\n", StandardCharsets.UTF_8);
        Files.writeString(badMeta.resolve("assets/immersive_tanning/lang/es_es.json"),
                "{ \"item.immersive_tanning.bark\": \"${unexpanded_var}\" }\n", StandardCharsets.UTF_8);
        String recipeSubdir = platform.pluralDatapackDirs ? "recipes" : "recipe";
        String wrongCondKey = platform.pluralDatapackDirs ? "neoforge:conditions" : "conditions";
        Files.writeString(badMeta.resolve("data/immersive_tanning/" + recipeSubdir + "/bark_scraps_bad.json"), """
                {
                  "type": "minecraft:crafting_shapeless",
                  "%s": [{ "type": "wrong:mod_loaded", "modid": "jei" }]
                }
                """.formatted(wrongCondKey), StandardCharsets.UTF_8);
        ValidationResult metaRes = AssetAndArchiveValidator.validateDirectory(platform, expectedVersion(), badMeta, compiledClasses(), null, Set.of());
        assertViolation(metaRes, v -> v.path().equals(platform.forbiddenDescriptor), "Wrong-loader TOML must fail");
        assertViolation(metaRes, v -> "placeholder".equals(v.field()), "Unexpanded ${...} placeholder must fail");
        assertViolation(metaRes, v -> v.path().endsWith("bark_scraps_bad.json"), "Wrong-platform recipe condition must fail");

        // 5. Dedicated-server safety: synthetic server class referencing net/minecraft/client/gui/GuiGraphics
        Path badServerJar = temp.resolve("immersive-tanning-clientleak-1.4.2.jar");
        byte[] leakyClass = generateServerClassWithClientRef();
        buildDisposableJar(platform, badServerJar, processedResources(), compiledClasses(), entry -> true,
                jos -> {
                    jos.putNextEntry(new JarEntry("com/otectus/immersivetanning/util/LeakyServerHelper.class"));
                    jos.write(leakyClass);
                    jos.closeEntry();
                });
        ValidationResult leakRes = AssetAndArchiveValidator.validateArchive(platform, expectedVersion(), badServerJar, null);
        assertViolation(leakRes, v -> v.path().equals("com/otectus/immersivetanning/util/LeakyServerHelper.class")
                && v.actual().contains("net/minecraft/client/gui/GuiGraphics"),
                "Client class reference in non-client package must fail archive validation");
    }

    @Test
    void crossPlatformSemanticParityManifestHolds() throws IOException {
        Path peerRes = peerResources();
        if (peerRes == null || !Files.isDirectory(peerRes)) return;
        Platform current = activePlatform();
        Path localMain = Path.of("src/main").toAbsolutePath().normalize();
        Path peerMain = peerRes.toAbsolutePath().normalize().getParent();
        if (!Files.isDirectory(localMain) || peerMain == null || !Files.isDirectory(peerMain)) return;

        Path forgeMain = current == Platform.FORGE ? localMain : peerMain;
        Path neoMain = current == Platform.NEOFORGE ? localMain : peerMain;

        // 1. Mirrored Java source tree parity with explicit, justified platform-only exceptions
        Set<String> forgeJava = relativeFiles(forgeMain.resolve("java"), ".java");
        Set<String> neoJava = relativeFiles(neoMain.resolve("java"), ".java");
        Set<String> allowedNeoOnlyJava = Set.of(
                "com/otectus/immersivetanning/mixin/MerchantOfferAccessor.java",
                "com/otectus/immersivetanning/network/ClientPayloadHandler.java",
                "com/otectus/immersivetanning/registry/ModDataComponents.java"
        );
        Set<String> forgeOnlyJava = new java.util.TreeSet<>(forgeJava);
        forgeOnlyJava.removeAll(neoJava);
        Set<String> neoOnlyJava = new java.util.TreeSet<>(neoJava);
        neoOnlyJava.removeAll(forgeJava);
        assertEquals(Set.of(), forgeOnlyJava, "No unmirrored Forge-only Java classes should exist");
        assertEquals(allowedNeoOnlyJava, neoOnlyJava, "NeoForge-only Java classes must match the exact justified exception manifest");

        // 2. Normalized datapack content parity
        Set<String> forgeData = normalizedDataFiles(forgeMain.resolve("resources/data"));
        Set<String> neoData = normalizedDataFiles(neoMain.resolve("resources/data"));
        Set<String> forgeOnlyData = new java.util.TreeSet<>(forgeData);
        forgeOnlyData.removeAll(neoData);
        Set<String> neoOnlyData = new java.util.TreeSet<>(neoData);
        neoOnlyData.removeAll(forgeData);
        assertEquals(Set.of("data/forge/loot_modifiers/global_loot_modifiers.json"), forgeOnlyData,
                "Forge-only datapack files must match the exact justified exception manifest");
        assertEquals(Set.of("data/c/tags/item/leathers.json", "data/neoforge/loot_modifiers/global_loot_modifiers.json"), neoOnlyData,
                "NeoForge-only datapack files must match the exact justified exception manifest");

        // 3. Mixin configuration parity
        com.google.gson.JsonObject forgeMixins = com.google.gson.JsonParser.parseString(
                Files.readString(forgeMain.resolve("resources/immersive_tanning.mixins.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        com.google.gson.JsonObject neoMixins = com.google.gson.JsonParser.parseString(
                Files.readString(neoMain.resolve("resources/immersive_tanning.mixins.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(forgeMixins.getAsJsonArray("client"), neoMixins.getAsJsonArray("client"), "Client mixin lists must match");
        Set<String> fCommonMixins = jsonArrayToSet(forgeMixins.getAsJsonArray("mixins"));
        Set<String> nCommonMixins = jsonArrayToSet(neoMixins.getAsJsonArray("mixins"));
        nCommonMixins.remove("MerchantOfferAccessor");
        assertEquals(fCommonMixins, nCommonMixins, "Common mixin lists must match aside from MerchantOfferAccessor");

        // 4. CameraMixin priority & packet limit parity
        String forgeCam = Files.readString(forgeMain.resolve("java/com/otectus/immersivetanning/mixin/client/CameraMixin.java"), StandardCharsets.UTF_8);
        String neoCam = Files.readString(neoMain.resolve("java/com/otectus/immersivetanning/mixin/client/CameraMixin.java"), StandardCharsets.UTF_8);
        assertTrue(forgeCam.contains("priority = 1500") && neoCam.contains("priority = 1500"),
                "Both CameraMixin implementations must use priority = 1500");

        // 5. ServerConfig & ClientConfig key and default parity
        for (String cfg : List.of("ServerConfig.java", "ClientConfig.java")) {
            java.util.Map<String, String> fDefs = extractConfigDefinitions(
                    Files.readString(forgeMain.resolve("java/com/otectus/immersivetanning/config/" + cfg), StandardCharsets.UTF_8));
            java.util.Map<String, String> nDefs = extractConfigDefinitions(
                    Files.readString(neoMain.resolve("java/com/otectus/immersivetanning/config/" + cfg), StandardCharsets.UTF_8));
            assertEquals(fDefs, nDefs, cfg + " config keys and defaults must match across Forge and NeoForge");
        }

        // 6. Language key parity across platforms and across all 5 locales
        Set<String> enKeys = jsonKeys(forgeMain.resolve("resources/assets/immersive_tanning/lang/en_us.json"));
        for (String locale : List.of("en_us.json", "es_es.json", "pt_br.json", "ru_ru.json", "zh_cn.json")) {
            Set<String> fKeys = jsonKeys(forgeMain.resolve("resources/assets/immersive_tanning/lang/" + locale));
            Set<String> nKeys = jsonKeys(neoMain.resolve("resources/assets/immersive_tanning/lang/" + locale));
            assertEquals(fKeys, nKeys, locale + " key sets must match across Forge and NeoForge");
            assertEquals(enKeys, fKeys, locale + " key set must match en_us.json");
        }
    }

    private static Set<String> relativeFiles(Path root, String suffix) throws IOException {
        Set<String> out = new java.util.TreeSet<>();
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path p : walk.filter(Files::isRegularFile).toList()) {
                String rel = root.relativize(p).toString().replace('\\', '/');
                if (rel.endsWith(suffix)) out.add(rel);
            }
        }
        return out;
    }

    private static Set<String> normalizedDataFiles(Path dataRoot) throws IOException {
        Set<String> out = new java.util.TreeSet<>();
        try (Stream<Path> walk = Files.walk(dataRoot)) {
            for (Path p : walk.filter(Files::isRegularFile).toList()) {
                String rel = "data/" + dataRoot.relativize(p).toString().replace('\\', '/');
                String[] parts = rel.split("/");
                if (parts.length >= 3) {
                    switch (parts[2]) {
                        case "recipes" -> parts[2] = "recipe";
                        case "loot_tables" -> parts[2] = "loot_table";
                        case "advancements" -> parts[2] = "advancement";
                        case "tags" -> {
                            if (parts.length >= 4) {
                                parts[3] = switch (parts[3]) {
                                    case "items" -> "item";
                                    case "blocks" -> "block";
                                    case "entity_types" -> "entity_type";
                                    case "damage_types" -> "damage_type";
                                    default -> parts[3];
                                };
                            }
                        }
                        default -> {}
                    }
                }
                out.add(String.join("/", parts));
            }
        }
        return out;
    }

    private static Set<String> jsonArrayToSet(com.google.gson.JsonArray arr) {
        Set<String> out = new java.util.TreeSet<>();
        for (var el : arr) out.add(el.getAsString());
        return out;
    }

    private static Set<String> jsonKeys(Path jsonFile) throws IOException {
        com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(
                Files.readString(jsonFile, StandardCharsets.UTF_8)).getAsJsonObject();
        return new java.util.TreeSet<>(obj.keySet());
    }

    private static java.util.Map<String, String> extractConfigDefinitions(String source) {
        java.util.Map<String, String> defs = new java.util.TreeMap<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "\\.(?:define|defineInRange|defineList|defineListAllowEmpty|defineEnum)\\s*\\(\\s*\"([^\"]+)\"\\s*,\\s*([^,\\)\\n]+)")
                .matcher(source);
        while (m.find()) {
            defs.put(m.group(1), m.group(2).trim());
        }
        return defs;
    }

    // ------------------------------------------------------------------ fixture helpers

    private interface JarMutator {
        void accept(JarOutputStream jos) throws IOException;
    }

    private static void buildDisposableJar(
            Platform platform,
            Path targetJar,
            Path resourcesDir,
            Path classesDir,
            Predicate<String> includeEntry,
            JarMutator extra
    ) throws IOException {
        Manifest mf = new Manifest();
        mf.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        mf.getMainAttributes().putValue("Implementation-Version", expectedVersion());
        mf.getMainAttributes().putValue("MixinConfigs", "immersive_tanning.mixins.json");

        try (OutputStream out = Files.newOutputStream(targetJar);
             JarOutputStream jos = new JarOutputStream(out, mf)) {
            Set<String> added = new java.util.HashSet<>();
            added.add("META-INF/MANIFEST.MF");
            for (Path root : List.of(resourcesDir, classesDir)) {
                if (!Files.isDirectory(root)) continue;
                try (Stream<Path> walk = Files.walk(root)) {
                    for (Path file : walk.filter(Files::isRegularFile).sorted(Comparator.naturalOrder()).toList()) {
                        String rel = root.relativize(file).toString().replace('\\', '/');
                        if (rel.equals("META-INF/MANIFEST.MF") || !includeEntry.test(rel) || !added.add(rel)) continue;
                        jos.putNextEntry(new JarEntry(rel));
                        jos.write(Files.readAllBytes(file));
                        jos.closeEntry();
                    }
                }
            }
            if (platform == Platform.FORGE && added.add("immersive_tanning.refmap.json")) {
                jos.putNextEntry(new JarEntry("immersive_tanning.refmap.json"));
                jos.write("{}".getBytes(StandardCharsets.UTF_8));
                jos.closeEntry();
            }
            if (extra != null) extra.accept(jos);
        }
    }

    private static byte[] generateServerClassWithClientRef() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL,
                "com/otectus/immersivetanning/util/LeakyServerHelper", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "badLambda", "(Lnet/minecraft/client/gui/GuiGraphics;)V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 1);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static Path copyResourcesForPlatform(Path dest, Platform targetPlatform) throws IOException {
        Platform current = activePlatform();
        Path source = current == targetPlatform ? processedResources()
                : (peerResources() != null && Files.isDirectory(peerResources()) ? peerResources() : processedResources());
        Path copy = copyDir(source, dest);
        // Ensure descriptor properties are expanded if copied from raw peer src/main/resources
        Path desc = copy.resolve(targetPlatform.requiredDescriptor);
        if (Files.isRegularFile(desc)) {
            String text = Files.readString(desc, StandardCharsets.UTF_8)
                    .replace("${mod_id}", "immersive_tanning")
                    .replace("${mod_name}", "Immersive Tanning")
                    .replace("${mod_version}", expectedVersion())
                    .replace("${mod_license}", "GPL-3.0")
                    .replace("${mod_authors}", "Otectus")
                    .replace("${minecraft_version_range}", "[1.20.1,1.22)")
                    .replace("${forge_version_range}", "[47,)")
                    .replace("${neo_version_range}", "[21.1.150,21.2)")
                    .replace("${loader_version_range}", "[4,)")
                    .replace("${jei_version_range}", "[15,)")
                    .replace("${jade_version_range}", "[11,)");
            Files.writeString(desc, text, StandardCharsets.UTF_8);
        }
        return copy;
    }

    private static Path copyDir(Path src, Path dst) throws IOException {
        try (Stream<Path> walk = Files.walk(src)) {
            for (Path p : walk.toList()) {
                Path target = dst.resolve(src.relativize(p));
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target);
                }
            }
        }
        return dst;
    }

    private static void assertViolation(ValidationResult res, Predicate<Violation> predicate, String message) {
        assertFalse(res.isValid(), () -> message + " — expected failure, got PASS");
        assertTrue(res.violations().stream().anyMatch(predicate),
                () -> message + " — none of the violations matched:\n" + res.formatReport());
    }
}
