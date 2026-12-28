package com.otectus.immersivetanning.validation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Shared, headless, platform-aware asset, datapack, localization, physical-side bytecode, and final distributable JAR
 * validator for Immersive Tanning across Forge 1.20.1 (Java 17) and NeoForge 1.21.1 (Java 21).
 *
 * <p>Kept strictly in {@code src/test/java} so zero validator code ever ships in production artifacts.</p>
 */
public final class AssetAndArchiveValidator {
    public static final String MOD_ID = "immersive_tanning";

    /** Deterministic ARGB SHA-256 pixel fingerprints from {@code art/tanning_art.py}. */
    public static final String AWL_ICON_ARGB_SHA256 = "524367a2ae6c4cbca09ce2f5057a4799fd8edf5a7cef66ad2321faffcd5460a5";
    public static final String KNIFE_ICON_ARGB_SHA256 = "4a340e26de41b56a115b5a65247602bd5726d749ce8f4f835956309e66948e33";
    public static final String TOOL_MATERIALS_ARGB_SHA256 = "e5ba86226746f5a37638362e0f5c473d3d546aede4b8625266a14ce3e417e301";

    private static final Set<String> FORGE_LOADERS = Set.of(
            "forge:separate_transforms", "forge:empty", "forge:elements",
            "forge:composite", "forge:item-layers", "forge:fluid_container", "forge:obj");

    private static final Set<String> NEOFORGE_LOADERS = Set.of(
            "neoforge:separate_transforms", "neoforge:empty", "neoforge:elements",
            "neoforge:composite", "neoforge:item_layers", "neoforge:fluid_container", "neoforge:obj");

    private static final Set<String> KNOWN_VANILLA_PARENTS = Set.of(
            "builtin/generated", "builtin/entity",
            "item/generated", "item/handheld", "item/handheld_rod", "item/template_spawn_egg",
            "block/block", "block/thin_block", "block/cube", "block/cube_all",
            "block/cube_column", "block/cube_column_horizontal", "block/cube_bottom_top",
            "block/orientable", "block/orientable_with_bottom", "block/cross", "block/carpet");

    private static final Set<String> RETIRED_TEXTURES = Set.of(
            "assets/immersive_tanning/textures/gui/stone.png",
            "assets/immersive_tanning/textures/gui/slot.png");

    private static final List<String> FORBIDDEN_ARCHIVE_PREFIXES = List.of(
            "com/otectus/immersivetanning/smoketest/",
            "com/otectus/immersivetanning/test/",
            "com/otectus/immersivetanning/validation/",
            "org/junit/",
            "mezz/jei/",
            "snownee/jade/");

    private static final List<String> FORBIDDEN_JAR_SUFFIXES = List.of(
            "-sources.jar", "-dev.jar", "-slim.jar", "-smoketest.jar", "-gametest.jar", "-test.jar");

    private static final Pattern UNEXPANDED_PLACEHOLDER = Pattern.compile("\\$\\{[A-Za-z0-9_.-]+}");
    private static final Pattern FORMAT_SPECIFIER = Pattern.compile("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z%]");

    public enum Platform {
        FORGE("forge", "forge:separate_transforms", FORGE_LOADERS, "META-INF/mods.toml", "META-INF/neoforge.mods.toml", true),
        NEOFORGE("neoforge", "neoforge:separate_transforms", NEOFORGE_LOADERS, "META-INF/neoforge.mods.toml", "META-INF/mods.toml", false);

        public final String id;
        public final String separateTransformsLoader;
        public final Set<String> allowedLoaders;
        public final String requiredDescriptor;
        public final String forbiddenDescriptor;
        public final boolean pluralDatapackDirs;

        Platform(String id, String separateTransformsLoader, Set<String> allowedLoaders,
                 String requiredDescriptor, String forbiddenDescriptor, boolean pluralDatapackDirs) {
            this.id = id;
            this.separateTransformsLoader = separateTransformsLoader;
            this.allowedLoaders = allowedLoaders;
            this.requiredDescriptor = requiredDescriptor;
            this.forbiddenDescriptor = forbiddenDescriptor;
            this.pluralDatapackDirs = pluralDatapackDirs;
        }

        public static Platform fromString(String raw) {
            String norm = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
            if ("forge".equals(norm)) return FORGE;
            if ("neoforge".equals(norm)) return NEOFORGE;
            throw new IllegalArgumentException("Unknown platform '" + raw + "' (expected 'forge' or 'neoforge')");
        }
    }

    public record Violation(
            String platform,
            String itemId,
            String path,
            String field,
            String expected,
            String actual,
            String detail
    ) {
        @Override
        public String toString() {
            return String.format(Locale.ROOT,
                    "[platform=%s] [item=%s] path=%s | field=%s | expected=%s | actual=%s%s",
                    platform, itemId, path, field, expected, actual,
                    detail == null || detail.isEmpty() ? "" : " (" + detail + ")");
        }
    }

    public record ValidationResult(
            Platform platform,
            String sourceLabel,
            Set<String> discoveredItems,
            Set<String> discoveredBlocks,
            List<Violation> violations
    ) {
        public boolean isValid() {
            return violations.isEmpty();
        }

        public String formatReport() {
            StringBuilder sb = new StringBuilder();
            sb.append("Immersive Tanning Asset & Archive Validation [").append(platform.id).append("] -> ").append(sourceLabel).append('\n');
            sb.append("Discovered items (").append(discoveredItems.size()).append("): ").append(discoveredItems).append('\n');
            sb.append("Discovered blocks (").append(discoveredBlocks.size()).append("): ").append(discoveredBlocks).append('\n');
            if (violations.isEmpty()) {
                sb.append("RESULT: PASS (0 violations)\n");
            } else {
                sb.append("RESULT: FAIL (").append(violations.size()).append(" violation(s)):\n");
                for (Violation v : violations) {
                    sb.append("  - ").append(v).append('\n');
                }
            }
            return sb.toString();
        }
    }

    /** Narrowly scoped rule for any item rendered via a custom BEWLR without a standard model JSON (currently empty). */
    private static final Set<String> CUSTOM_RENDERED_ITEMS = Set.of();

    public static ValidationResult validateDirectory(
            Platform platform,
            String expectedVersion,
            Path resourcesRoot,
            Path classesRoot,
            Path peerResourcesRoot,
            Set<String> extraExpectedItems
    ) throws IOException {
        try (ResourceTree tree = new DirectoryTree(resourcesRoot, classesRoot)) {
            return validateTree(platform, expectedVersion, tree, peerResourcesRoot, extraExpectedItems, false, resourcesRoot.toString());
        }
    }

    public static ValidationResult validateArchive(
            Platform platform,
            String expectedVersion,
            Path jarPath,
            Path peerResourcesRoot
    ) throws IOException {
        List<Violation> preViolations = new ArrayList<>();
        String fileName = jarPath.getFileName().toString();
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        if (!Files.isRegularFile(jarPath)) {
            preViolations.add(new Violation(platform.id, "<archive>", jarPath.toString(), "jarFile",
                    "existing regular .jar file", "MISSING", "Archive file does not exist"));
            return new ValidationResult(platform, jarPath.toString(), Set.of(), Set.of(), preViolations);
        }
        if (!lowerName.endsWith(".jar")) {
            preViolations.add(new Violation(platform.id, "<archive>", fileName, "jarName", "*.jar", fileName, "Not a .jar archive"));
        }
        for (String forbiddenSuffix : FORBIDDEN_JAR_SUFFIXES) {
            if (lowerName.endsWith(forbiddenSuffix)) {
                preViolations.add(new Violation(platform.id, "<archive>", fileName, "classifier",
                        "distributable release JAR (no dev/sources/smoketest classifier)", fileName,
                        "Refusing to validate non-release archive"));
            }
        }

        inspectRawZipEntries(platform, jarPath, preViolations);

        try (ArchiveTree tree = new ArchiveTree(jarPath)) {
            ValidationResult base = validateTree(platform, expectedVersion, tree, peerResourcesRoot, Set.of(), true, jarPath.toString());
            if (preViolations.isEmpty()) return base;
            List<Violation> combined = new ArrayList<>(preViolations);
            combined.addAll(base.violations());
            return new ValidationResult(platform, jarPath.toString(), base.discoveredItems(), base.discoveredBlocks(), List.copyOf(combined));
        }
    }

    private static void inspectRawZipEntries(Platform platform, Path jarPath, List<Violation> violations) throws IOException {
        Set<String> exactSeen = new HashSet<>();
        Map<String, String> lowerSeen = new HashMap<>();
        try (InputStream fis = Files.newInputStream(jarPath);
             ZipInputStream zis = new ZipInputStream(fis, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if (!exactSeen.add(name)) {
                    violations.add(new Violation(platform.id, "<archive>", name, "zipEntry",
                            "unique archive entry", "duplicate entry '" + name + "'", "Duplicate entry in JAR"));
                }
                if (!entry.isDirectory()) {
                    String lower = name.toLowerCase(Locale.ROOT);
                    String prev = lowerSeen.putIfAbsent(lower, name);
                    if (prev != null && !prev.equals(name)) {
                        violations.add(new Violation(platform.id, "<archive>", name, "zipEntryCase",
                                "case-distinct archive path", "collides with '" + prev + "'",
                                "Case-colliding archive entries break Windows/macOS extraction"));
                    }
                }
            }
        }
    }

    private static ValidationResult validateTree(
            Platform platform,
            String expectedVersion,
            ResourceTree tree,
            Path peerResourcesRoot,
            Set<String> extraExpectedItems,
            boolean isArchive,
            String label
    ) throws IOException {
        List<Violation> violations = new ArrayList<>();

        Set<String> discoveredItems = new TreeSet<>(discoverRegisteredItems(platform, tree, violations));
        if (extraExpectedItems != null) discoveredItems.addAll(extraExpectedItems);
        Set<String> discoveredBlocks = new TreeSet<>(discoverRegisteredBlocks(platform, tree, violations));

        if (discoveredItems.isEmpty()) {
            violations.add(new Violation(platform.id, "<registry>", "com/otectus/immersivetanning/registry/ModItems.class",
                    "ITEMS", ">= 1 registered item", "0", "Failed to discover registered items from compiled classes"));
        }
        if (discoveredBlocks.isEmpty()) {
            violations.add(new Violation(platform.id, "<registry>", "com/otectus/immersivetanning/registry/ModBlocks.class",
                    "BLOCKS", ">= 1 registered block", "0", "Failed to discover registered blocks from compiled classes"));
        }

        if (isArchive) {
            validateArchiveMetadataAndClasses(platform, expectedVersion, tree, violations);
        } else {
            validatePhysicalSideIsolation(platform, tree, violations);
        }

        validateModDescriptor(platform, expectedVersion, tree, violations);
        validateRetiredAndPlaceholderFiles(platform, tree, violations);

        Map<String, JsonObject> parsedModels = new LinkedHashMap<>();
        Set<String> allModelPaths = tree.listFiles("assets/" + MOD_ID + "/models/", ".json");
        for (String modelFile : allModelPaths) {
            JsonObject obj = readStrictJsonObject(platform, "<model>", modelFile, tree, violations);
            if (obj != null) {
                String modelKey = modelFile.substring(("assets/" + MOD_ID + "/models/").length(), modelFile.length() - ".json".length());
                parsedModels.put(modelKey, obj);
            }
        }

        // Track referenced non-entry item models to catch unexplained orphans.
        Set<String> referencedItemModels = new HashSet<>();

        // 1. Validate every registered block's blockstate + block loot table.
        String lootDir = platform.pluralDatapackDirs ? "loot_tables/blocks/" : "loot_table/blocks/";
        for (String blockId : discoveredBlocks) {
            String fullBlockId = MOD_ID + ":" + blockId;
            String bsPath = "assets/" + MOD_ID + "/blockstates/" + blockId + ".json";
            if (!tree.existsExact(bsPath)) {
                violations.add(new Violation(platform.id, fullBlockId, bsPath, "blockstate",
                        "existing blockstate JSON", "MISSING", null));
            } else {
                JsonObject bs = readStrictJsonObject(platform, fullBlockId, bsPath, tree, violations);
                if (bs != null) {
                    validateBlockstate(platform, fullBlockId, bsPath, bs, parsedModels, violations);
                }
            }

            String lootPath = "data/" + MOD_ID + "/" + lootDir + blockId + ".json";
            if (!tree.existsExact(lootPath)) {
                violations.add(new Violation(platform.id, fullBlockId, lootPath, "loot_table",
                        "existing block loot table JSON", "MISSING", null));
            } else {
                readStrictJsonObject(platform, fullBlockId, lootPath, tree, violations);
            }
        }

        // 2. Validate every registered item's entry model.
        for (String itemId : discoveredItems) {
            String fullItemId = MOD_ID + ":" + itemId;
            if (CUSTOM_RENDERED_ITEMS.contains(itemId)) continue;
            String itemModelPath = "assets/" + MOD_ID + "/models/item/" + itemId + ".json";
            if (!tree.existsExact(itemModelPath)) {
                violations.add(new Violation(platform.id, fullItemId, itemModelPath, "entryModel",
                        "existing item model JSON for registered item", "MISSING", null));
            }
            referencedItemModels.add("item/" + itemId);
        }

        // 3. Validate all owned models (item + block + nested/inline + parent chains + textures + PNG decoding).
        Map<String, ImageStats> imageCache = new HashMap<>();
        for (Map.Entry<String, JsonObject> entry : parsedModels.entrySet()) {
            String modelKey = entry.getKey();
            String modelPath = "assets/" + MOD_ID + "/models/" + modelKey + ".json";
            String ownerItem = modelKey.startsWith("item/") ? MOD_ID + ":" + modelKey.substring("item/".length()) : MOD_ID + ":" + modelKey;
            validateModelObject(platform, ownerItem, modelPath, modelKey, entry.getValue(), parsedModels,
                    referencedItemModels, tree, imageCache, violations, new ArrayDeque<>());
        }

        for (String modelKey : parsedModels.keySet()) {
            if (modelKey.startsWith("item/") && !referencedItemModels.contains(modelKey)) {
                violations.add(new Violation(platform.id, MOD_ID + ":" + modelKey.substring(5),
                        "assets/" + MOD_ID + "/models/" + modelKey + ".json", "orphanModel",
                        "registered item or referenced parent/override model", "unreferenced item model", null));
            }
        }

        // 4. Protect Awl and Tanner's Knife specifically.
        validateProtectedTool(platform, "awl", AWL_ICON_ARGB_SHA256, 5, parsedModels, tree, imageCache, violations);
        validateProtectedTool(platform, "tanners_knife", KNIFE_ICON_ARGB_SHA256, 8, parsedModels, tree, imageCache, violations);
        validateSharedMaterialSheet(platform, tree, imageCache, violations);

        // 5. Datapack structure, recipes, advancements, work patterns, and lang files.
        validateDatapackLayoutAndJson(platform, tree, violations);
        validateLangFiles(platform, discoveredItems, discoveredBlocks, tree, violations);

        // 6. Compare shared art and models against peer platform resources when provided.
        if (peerResourcesRoot != null && Files.isDirectory(peerResourcesRoot)) {
            validateCrossPlatformParity(platform, tree, peerResourcesRoot, violations);
        }

        return new ValidationResult(platform, label, Collections.unmodifiableSet(discoveredItems),
                Collections.unmodifiableSet(discoveredBlocks), List.copyOf(violations));
    }

    // ------------------------------------------------------------------ bytecode registry & side-safety discovery

    private static Set<String> discoverRegisteredItems(Platform platform, ResourceTree tree, List<Violation> violations) throws IOException {
        byte[] modItemsBytes = tree.readClassBytes("com/otectus/immersivetanning/registry/ModItems.class");
        if (modItemsBytes == null) {
            violations.add(new Violation(platform.id, "<registry>", "com/otectus/immersivetanning/registry/ModItems.class",
                    "classFile", "compiled ModItems.class", "MISSING", null));
            return Set.of();
        }
        Set<String> hideSizes = readEnumSerializedNames(tree, "com/otectus/immersivetanning/hide/HideSize.class");
        Set<String> finishes = readEnumSerializedNames(tree, "com/otectus/immersivetanning/leather/Finish.class");

        Set<String> items = new LinkedHashSet<>();
        boolean[] sawHideLoop = {false};
        boolean[] sawFinishLoop = {false};

        ClassReader cr = new ClassReader(modItemsBytes);
        cr.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    private String lastLdcString;

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (value instanceof String s) {
                            if (s.endsWith("_hide") && !s.equals("scraped_hide") && !s.equals("wet_tanned_hide")) {
                                sawHideLoop[0] = true;
                            } else if (s.endsWith("_leather") && !s.equals("binding_leather")) {
                                sawFinishLoop[0] = true;
                            } else {
                                lastLdcString = s;
                            }
                        }
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String indyName, String indyDesc, Handle bsm, Object... bsmArgs) {
                        for (Object arg : bsmArgs) {
                            if (arg instanceof String recipe) {
                                if (recipe.contains("_hide")) sawHideLoop[0] = true;
                                if (recipe.contains("_leather")) sawFinishLoop[0] = true;
                            }
                        }
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                        if (mName.startsWith("register") && owner.contains("DeferredRegister") && lastLdcString != null) {
                            if (!lastLdcString.isEmpty() && lastLdcString.matches("[a-z0-9_]+")) {
                                items.add(lastLdcString);
                            }
                            lastLdcString = null;
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

        if (sawHideLoop[0]) {
            for (String s : hideSizes) items.add(s + "_hide");
        }
        if (sawFinishLoop[0]) {
            for (String f : finishes) items.add(f + "_leather");
        }
        return items;
    }

    private static Set<String> discoverRegisteredBlocks(Platform platform, ResourceTree tree, List<Violation> violations) throws IOException {
        byte[] modBlocksBytes = tree.readClassBytes("com/otectus/immersivetanning/registry/ModBlocks.class");
        if (modBlocksBytes == null) {
            violations.add(new Violation(platform.id, "<registry>", "com/otectus/immersivetanning/registry/ModBlocks.class",
                    "classFile", "compiled ModBlocks.class", "MISSING", null));
            return Set.of();
        }
        Set<String> blocks = new LinkedHashSet<>();
        ClassReader cr = new ClassReader(modBlocksBytes);
        cr.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    private String lastLdcString;

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (value instanceof String s) lastLdcString = s;
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                        if (mName.startsWith("register") && owner.contains("DeferredRegister") && lastLdcString != null) {
                            if (lastLdcString.matches("[a-z0-9_]+")) blocks.add(lastLdcString);
                            lastLdcString = null;
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return blocks;
    }

    private static Set<String> readEnumSerializedNames(ResourceTree tree, String classPath) throws IOException {
        byte[] bytes = tree.readClassBytes(classPath);
        if (bytes == null) return Set.of();
        Set<String> enumNames = new LinkedHashSet<>();
        ClassReader cr = new ClassReader(bytes);
        String internalName = classPath.substring(0, classPath.length() - ".class".length());
        String enumDesc = "L" + internalName + ";";
        cr.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if ((access & Opcodes.ACC_ENUM) != 0 && enumDesc.equals(descriptor)) {
                    enumNames.add(name.toLowerCase(Locale.ROOT));
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return enumNames;
    }

    private static void validateArchiveMetadataAndClasses(
            Platform platform, String expectedVersion, ResourceTree tree, List<Violation> violations) throws IOException {
        for (String entry : tree.allEntries()) {
            for (String forbiddenPrefix : FORBIDDEN_ARCHIVE_PREFIXES) {
                if (entry.startsWith(forbiddenPrefix)) {
                    violations.add(new Violation(platform.id, "<archive>", entry, "bundledClass",
                            "production mod classes/resources only", entry,
                            "Test or compileOnly dependency class leaked into release JAR"));
                }
            }
        }

        byte[] manifestBytes = tree.readResourceBytes("META-INF/MANIFEST.MF");
        if (manifestBytes == null) {
            violations.add(new Violation(platform.id, "<archive>", "META-INF/MANIFEST.MF", "manifest",
                    "present MANIFEST.MF", "MISSING", null));
        } else {
            Manifest mf = new Manifest(new ByteArrayInputStream(manifestBytes));
            String implVersion = mf.getMainAttributes().getValue("Implementation-Version");
            if (expectedVersion != null && !expectedVersion.isEmpty() && !expectedVersion.equals(implVersion)) {
                violations.add(new Violation(platform.id, "<archive>", "META-INF/MANIFEST.MF", "Implementation-Version",
                        expectedVersion, String.valueOf(implVersion), null));
            }
            String mixinConfigs = mf.getMainAttributes().getValue("MixinConfigs");
            if (!"immersive_tanning.mixins.json".equals(mixinConfigs)) {
                violations.add(new Violation(platform.id, "<archive>", "META-INF/MANIFEST.MF", "MixinConfigs",
                        "immersive_tanning.mixins.json", String.valueOf(mixinConfigs), null));
            }
        }

        if (platform == Platform.FORGE && !tree.existsExact("immersive_tanning.refmap.json")) {
            violations.add(new Violation(platform.id, "<archive>", "immersive_tanning.refmap.json", "mixinRefmap",
                    "present Forge Mixin refmap", "MISSING", null));
        }
        if (platform == Platform.NEOFORGE && !tree.existsExact("META-INF/enumextensions.json")) {
            violations.add(new Violation(platform.id, "<archive>", "META-INF/enumextensions.json", "enumExtensions",
                    "present NeoForge enumextensions.json", "MISSING", null));
        }

        validatePhysicalSideIsolation(platform, tree, violations);
    }

    private static void validatePhysicalSideIsolation(Platform platform, ResourceTree tree, List<Violation> violations) throws IOException {
        for (String classFile : tree.listClassFiles()) {
            if (!classFile.startsWith("com/otectus/immersivetanning/")) continue;
            if (classFile.startsWith("com/otectus/immersivetanning/client/")
                    || classFile.startsWith("com/otectus/immersivetanning/mixin/client/")) {
                continue;
            }
            byte[] bytes = tree.readClassBytes(classFile);
            if (bytes == null) continue;
            Set<String> clientRefs = findForbiddenClientReferences(bytes);
            for (String ref : clientRefs) {
                violations.add(new Violation(platform.id, "<server-safety>", classFile, "bytecodeReference",
                        "no net/minecraft/client, com/mojang/blaze3d, or client/ references in common classes",
                        ref, "Dedicated server classloading hazard"));
            }
        }
    }

    private static Set<String> findForbiddenClientReferences(byte[] classBytes) {
        Set<String> bad = new LinkedHashSet<>();
        ClassReader cr = new ClassReader(classBytes);
        cr.accept(new ClassVisitor(Opcodes.ASM9) {
            private void checkInternal(String internalName) {
                if (internalName == null) return;
                if (internalName.startsWith("[")) {
                    checkType(Type.getType(internalName));
                    return;
                }
                if (internalName.startsWith("net/minecraft/client/")
                        || internalName.startsWith("com/mojang/blaze3d/")
                        || internalName.startsWith("com/otectus/immersivetanning/client/")) {
                    // DistExecutor / FMLEnvironment Supplier lambda bridges on Forge still reference ClientSetup/ClientPacketHandler
                    // ONLY via separate client-only inner supplier or method call? Wait: on Forge, DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientSetup::init)
                    // puts ClientSetup in a nested lambda method ONLY if directly referenced; let's check what Forge actually compiles!
                    bad.add(internalName);
                }
            }

            private void checkDesc(String desc) {
                if (desc == null) return;
                checkType(Type.getType(desc));
            }

            private void checkType(Type type) {
                if (type == null) return;
                switch (type.getSort()) {
                    case Type.OBJECT -> checkInternal(type.getInternalName());
                    case Type.ARRAY -> checkType(type.getElementType());
                    case Type.METHOD -> {
                        checkType(type.getReturnType());
                        for (Type arg : type.getArgumentTypes()) checkType(arg);
                    }
                    default -> {}
                }
            }

            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                checkInternal(superName);
                if (interfaces != null) for (String itf : interfaces) checkInternal(itf);
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                checkDesc(descriptor);
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                checkDesc(descriptor);
                if (exceptions != null) for (String ex : exceptions) checkInternal(ex);
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        checkInternal(type);
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fName, String fDesc) {
                        checkInternal(owner);
                        checkDesc(fDesc);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean isInterface) {
                        checkInternal(owner);
                        checkDesc(mDesc);
                    }

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (value instanceof Type t) checkType(t);
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String indyName, String indyDesc, Handle bsm, Object... bsmArgs) {
                        checkDesc(indyDesc);
                        checkInternal(bsm.getOwner());
                        checkDesc(bsm.getDesc());
                        for (Object arg : bsmArgs) {
                            if (arg instanceof Type t) checkType(t);
                            else if (arg instanceof Handle h) {
                                // DistExecutor double-supplier pattern `() -> () -> ClientClass.method()` puts the actual
                                // client call inside the inner lambda; however ANY direct `net/minecraft/client/*` or `com/mojang/blaze3d/*`
                                // type in common class bytecode descriptors/handles is ALWAYS forbidden on dedicated servers!
                                checkInternal(h.getOwner());
                                checkDesc(h.getDesc());
                            }
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

        // Allow Forge's DistExecutor double-lambda target ONLY to our own `com/otectus/immersivetanning/client/*` bridge
        // entrypoints (`ClientSetup`, `ClientPacketHandler`, `WorkArmPose`, `TanningJadeClient`), NEVER to `net/minecraft/client/*`
        // or `com/mojang/blaze3d/*`, and NEVER to `StationFocus` directly from common code!
        bad.removeIf(ref -> ref.equals("com/otectus/immersivetanning/client/ClientSetup")
                || ref.equals("com/otectus/immersivetanning/client/ClientPacketHandler")
                || ref.equals("com/otectus/immersivetanning/client/station/WorkArmPose")
                || ref.equals("com/otectus/immersivetanning/client/compat/jade/TanningJadeClient"));
        return bad;
    }

    // ------------------------------------------------------------------ metadata & placeholders

    private static void validateModDescriptor(
            Platform platform, String expectedVersion, ResourceTree tree, List<Violation> violations) throws IOException {
        if (tree.existsExact(platform.forbiddenDescriptor)) {
            violations.add(new Violation(platform.id, "<metadata>", platform.forbiddenDescriptor, "descriptor",
                    "only " + platform.requiredDescriptor, "found wrong-loader " + platform.forbiddenDescriptor, null));
        }
        if (!tree.existsExact(platform.requiredDescriptor)) {
            violations.add(new Violation(platform.id, "<metadata>", platform.requiredDescriptor, "descriptor",
                    "existing " + platform.requiredDescriptor, "MISSING", null));
            return;
        }
        String text = tree.readUtf8(platform.requiredDescriptor);
        Matcher m = UNEXPANDED_PLACEHOLDER.matcher(text);
        if (m.find()) {
            violations.add(new Violation(platform.id, "<metadata>", platform.requiredDescriptor, "placeholder",
                    "expanded metadata properties", m.group(), "Unexpanded Gradle property placeholder"));
        }
        if (!text.contains("modId=\"" + MOD_ID + "\"")) {
            violations.add(new Violation(platform.id, "<metadata>", platform.requiredDescriptor, "modId",
                    MOD_ID, "missing modId=\"" + MOD_ID + "\"", null));
        }
        if (expectedVersion != null && !expectedVersion.isEmpty() && !text.contains("version=\"" + expectedVersion + "\"")) {
            violations.add(new Violation(platform.id, "<metadata>", platform.requiredDescriptor, "version",
                    expectedVersion, "version mismatch in " + platform.requiredDescriptor, null));
        }
    }

    private static void validateRetiredAndPlaceholderFiles(
            Platform platform, ResourceTree tree, List<Violation> violations) throws IOException {
        for (String retired : RETIRED_TEXTURES) {
            if (tree.existsExact(retired)) {
                violations.add(new Violation(platform.id, "<retired>", retired, "texture",
                        "ABSENT (retired Stoneborn texture)", "PRESENT", null));
            }
        }
        for (String jsonPath : tree.listFiles("", ".json")) {
            if (!jsonPath.startsWith("assets/") && !jsonPath.startsWith("data/") && !jsonPath.endsWith(".mixins.json") && !jsonPath.equals("META-INF/enumextensions.json")) {
                continue;
            }
            String content = tree.readUtf8(jsonPath);
            Matcher m = UNEXPANDED_PLACEHOLDER.matcher(content);
            if (m.find()) {
                violations.add(new Violation(platform.id, "<resource>", jsonPath, "placeholder",
                        "no unexpanded ${...} placeholder", m.group(), null));
            }
        }
        if (tree.existsExact("pack.mcmeta")) {
            String mcmeta = tree.readUtf8("pack.mcmeta");
            Matcher m = UNEXPANDED_PLACEHOLDER.matcher(mcmeta);
            if (m.find()) {
                violations.add(new Violation(platform.id, "<metadata>", "pack.mcmeta", "placeholder",
                        "expanded pack.mcmeta", m.group(), null));
            }
            readStrictJsonObject(platform, "<metadata>", "pack.mcmeta", tree, violations);
        } else {
            violations.add(new Violation(platform.id, "<metadata>", "pack.mcmeta", "pack.mcmeta",
                    "existing pack.mcmeta", "MISSING", null));
        }
    }

    // ------------------------------------------------------------------ models, blockstates & textures

    private static void validateBlockstate(
            Platform platform,
            String blockId,
            String bsPath,
            JsonObject bs,
            Map<String, JsonObject> parsedModels,
            List<Violation> violations
    ) {
        List<JsonObject> modelEntries = new ArrayList<>();
        if (bs.has("variants") && bs.get("variants").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : bs.getAsJsonObject("variants").entrySet()) {
                collectVariantModels(e.getValue(), modelEntries);
            }
        }
        if (bs.has("multipart") && bs.get("multipart").isJsonArray()) {
            for (JsonElement part : bs.getAsJsonArray("multipart")) {
                if (part.isJsonObject() && part.getAsJsonObject().has("apply")) {
                    collectVariantModels(part.getAsJsonObject().get("apply"), modelEntries);
                }
            }
        }
        if (modelEntries.isEmpty()) {
            violations.add(new Violation(platform.id, blockId, bsPath, "variants/multipart",
                    "at least one blockstate model entry", "0 entries", null));
        }
        for (JsonObject entry : modelEntries) {
            if (!entry.has("model") || !entry.get("model").isJsonPrimitive()) {
                violations.add(new Violation(platform.id, blockId, bsPath, "variants.*.model",
                        "string model reference", String.valueOf(entry.get("model")), null));
                continue;
            }
            String modelRef = entry.get("model").getAsString();
            verifyModelReference(platform, blockId, bsPath, "variants.model", modelRef, parsedModels, null, violations);
        }
    }

    private static void collectVariantModels(JsonElement el, List<JsonObject> out) {
        if (el.isJsonObject()) {
            out.add(el.getAsJsonObject());
        } else if (el.isJsonArray()) {
            for (JsonElement child : el.getAsJsonArray()) {
                if (child.isJsonObject()) out.add(child.getAsJsonObject());
            }
        }
    }

    private static void validateModelObject(
            Platform platform,
            String ownerId,
            String filePath,
            String fieldPrefix,
            JsonObject model,
            Map<String, JsonObject> parsedModels,
            Set<String> referencedItemModels,
            ResourceTree tree,
            Map<String, ImageStats> imageCache,
            List<Violation> violations,
            Deque<String> inlineChain
    ) throws IOException {
        // 1. Loader validation
        if (model.has("loader")) {
            String loaderField = qualifyField(fieldPrefix, "loader");
            if (!model.get("loader").isJsonPrimitive()) {
                violations.add(new Violation(platform.id, ownerId, filePath, loaderField,
                        platform.allowedLoaders.toString(), String.valueOf(model.get("loader")), "Loader must be a string"));
            } else {
                String loader = model.get("loader").getAsString();
                if (!platform.allowedLoaders.contains(loader)) {
                    String expected = loader.endsWith(":separate_transforms")
                            ? platform.separateTransformsLoader
                            : "one of " + platform.allowedLoaders;
                    violations.add(new Violation(platform.id, ownerId, filePath, loaderField,
                            expected, loader, "Unsupported or wrong-platform model loader"));
                }
            }
        }

        // 2. Parent reference & cycle check + effective merged textures
        Map<String, String> mergedTextures = new LinkedHashMap<>();
        if (model.has("parent")) {
            String parentField = qualifyField(fieldPrefix, "parent");
            if (!model.get("parent").isJsonPrimitive()) {
                violations.add(new Violation(platform.id, ownerId, filePath, parentField,
                        "string model parent ID", String.valueOf(model.get("parent")), null));
            } else {
                String parentRef = model.get("parent").getAsString();
                verifyModelReference(platform, ownerId, filePath, parentField, parentRef, parsedModels, referencedItemModels, violations);
                collectInheritedTextures(platform, ownerId, filePath, parentField, parentRef, parsedModels, mergedTextures, violations);
            }
        }

        if (model.has("textures")) {
            if (!model.get("textures").isJsonObject()) {
                violations.add(new Violation(platform.id, ownerId, filePath, qualifyField(fieldPrefix, "textures"),
                        "JSON object", String.valueOf(model.get("textures")), null));
            } else {
                for (Map.Entry<String, JsonElement> tex : model.getAsJsonObject("textures").entrySet()) {
                    if (!tex.getValue().isJsonPrimitive()) {
                        violations.add(new Violation(platform.id, ownerId, filePath,
                                qualifyField(fieldPrefix, "textures." + tex.getKey()),
                                "string texture path or #alias", String.valueOf(tex.getValue()), null));
                    } else {
                        mergedTextures.put(tex.getKey(), tex.getValue().getAsString());
                    }
                }
            }
        }

        // Resolve every texture entry (following #alias chains) and validate local PNG files
        for (String texKey : mergedTextures.keySet()) {
            resolveTextureVariable(platform, ownerId, filePath, qualifyField(fieldPrefix, "textures." + texKey),
                    "#" + texKey, mergedTextures, tree, imageCache, violations);
        }

        // 3. Elements face texture references
        if (model.has("elements")) {
            if (!model.get("elements").isJsonArray()) {
                violations.add(new Violation(platform.id, ownerId, filePath, qualifyField(fieldPrefix, "elements"),
                        "JSON array", String.valueOf(model.get("elements")), null));
            } else {
                JsonArray elements = model.getAsJsonArray("elements");
                for (int i = 0; i < elements.size(); i++) {
                    if (!elements.get(i).isJsonObject()) continue;
                    JsonObject el = elements.get(i).getAsJsonObject();
                    if (!el.has("faces") || !el.get("faces").isJsonObject()) continue;
                    for (Map.Entry<String, JsonElement> faceEntry : el.getAsJsonObject("faces").entrySet()) {
                        if (!faceEntry.getValue().isJsonObject()) continue;
                        JsonObject face = faceEntry.getValue().getAsJsonObject();
                        String faceField = qualifyField(fieldPrefix, "elements[" + i + "].faces." + faceEntry.getKey() + ".texture");
                        if (!face.has("texture") || !face.get("texture").isJsonPrimitive()) {
                            violations.add(new Violation(platform.id, ownerId, filePath, faceField,
                                    "#textureVariable", "MISSING", null));
                        } else {
                            String texRef = face.get("texture").getAsString();
                            if (!texRef.startsWith("#")) {
                                violations.add(new Violation(platform.id, ownerId, filePath, faceField,
                                        "#textureVariable reference", texRef, null));
                            } else {
                                resolveTextureVariable(platform, ownerId, filePath, faceField, texRef,
                                        mergedTextures, tree, imageCache, violations);
                            }
                        }
                    }
                }
            }
        }

        // 4. Item overrides
        if (model.has("overrides") && model.get("overrides").isJsonArray()) {
            JsonArray overrides = model.getAsJsonArray("overrides");
            for (int i = 0; i < overrides.size(); i++) {
                if (!overrides.get(i).isJsonObject()) continue;
                JsonObject ov = overrides.get(i).getAsJsonObject();
                String ovField = qualifyField(fieldPrefix, "overrides[" + i + "].model");
                if (!ov.has("model") || !ov.get("model").isJsonPrimitive()) {
                    violations.add(new Violation(platform.id, ownerId, filePath, ovField,
                            "string model ID", String.valueOf(ov.get("model")), null));
                } else {
                    verifyModelReference(platform, ownerId, filePath, ovField, ov.get("model").getAsString(),
                            parsedModels, referencedItemModels, violations);
                }
            }
        }

        // 5. Nested inline models (separate_transforms base & perspectives, composite children/parts)
        if (inlineChain.size() < 8) {
            if (model.has("base") && model.get("base").isJsonObject()) {
                inlineChain.push("base");
                validateModelObject(platform, ownerId, filePath, qualifyField(fieldPrefix, "base"),
                        model.getAsJsonObject("base"), parsedModels, referencedItemModels, tree, imageCache, violations, inlineChain);
                inlineChain.pop();
            }
            for (String mapKey : List.of("perspectives", "children", "parts")) {
                if (model.has(mapKey) && model.get(mapKey).isJsonObject()) {
                    for (Map.Entry<String, JsonElement> sub : model.getAsJsonObject(mapKey).entrySet()) {
                        if (sub.getValue().isJsonObject()) {
                            inlineChain.push(mapKey + "." + sub.getKey());
                            validateModelObject(platform, ownerId, filePath,
                                    qualifyField(fieldPrefix, mapKey + "." + sub.getKey()),
                                    sub.getValue().getAsJsonObject(), parsedModels, referencedItemModels, tree, imageCache, violations, inlineChain);
                            inlineChain.pop();
                        }
                    }
                }
            }
        }
    }

    private static void verifyModelReference(
            Platform platform,
            String ownerId,
            String filePath,
            String field,
            String modelRef,
            Map<String, JsonObject> parsedModels,
            Set<String> referencedItemModels,
            List<Violation> violations
    ) {
        ResourceId id = parseResourceId(modelRef);
        if (id == null) {
            violations.add(new Violation(platform.id, ownerId, filePath, field,
                    "valid ResourceLocation", modelRef, "Malformed model identifier"));
            return;
        }
        if (MOD_ID.equals(id.namespace)) {
            if (!parsedModels.containsKey(id.path)) {
                violations.add(new Violation(platform.id, ownerId, filePath, field,
                        "assets/" + MOD_ID + "/models/" + id.path + ".json", "MISSING",
                        "Unresolved local model reference '" + modelRef + "'"));
            } else if (referencedItemModels != null && id.path.startsWith("item/")) {
                referencedItemModels.add(id.path);
            }
        } else if ("minecraft".equals(id.namespace)) {
            if (!KNOWN_VANILLA_PARENTS.contains(id.path)) {
                violations.add(new Violation(platform.id, ownerId, filePath, field,
                        "known vanilla model parent", modelRef, "Unrecognized vanilla model reference"));
            }
        } else {
            violations.add(new Violation(platform.id, ownerId, filePath, field,
                    MOD_ID + ":* or minecraft:* model", modelRef, "Unscoped external model namespace"));
        }
    }

    private static void collectInheritedTextures(
            Platform platform,
            String ownerId,
            String startPath,
            String field,
            String startParentRef,
            Map<String, JsonObject> parsedModels,
            Map<String, String> outTextures,
            List<Violation> violations
    ) {
        List<String> chain = new ArrayList<>();
        Set<String> visited = new LinkedHashSet<>();
        String currentRef = startParentRef;
        while (currentRef != null) {
            ResourceId id = parseResourceId(currentRef);
            if (id == null || !MOD_ID.equals(id.namespace)) break;
            if (!visited.add(id.path)) {
                violations.add(new Violation(platform.id, ownerId, startPath, field,
                        "acyclic parent hierarchy", String.join(" -> ", visited) + " -> " + id.path,
                        "Model parent cycle detected"));
                return;
            }
            JsonObject parentObj = parsedModels.get(id.path);
            if (parentObj == null) break;
            chain.add(id.path);
            if (parentObj.has("parent") && parentObj.get("parent").isJsonPrimitive()) {
                currentRef = parentObj.get("parent").getAsString();
            } else {
                currentRef = null;
            }
        }
        // Merge from highest ancestor down so child overrides ancestor.
        for (int i = chain.size() - 1; i >= 0; i--) {
            JsonObject ancestor = parsedModels.get(chain.get(i));
            if (ancestor != null && ancestor.has("textures") && ancestor.get("textures").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : ancestor.getAsJsonObject("textures").entrySet()) {
                    if (e.getValue().isJsonPrimitive()) {
                        outTextures.put(e.getKey(), e.getValue().getAsString());
                    }
                }
            }
        }
    }

    private static String resolveTextureVariable(
            Platform platform,
            String ownerId,
            String filePath,
            String field,
            String initialRef,
            Map<String, String> mergedTextures,
            ResourceTree tree,
            Map<String, ImageStats> imageCache,
            List<Violation> violations
    ) throws IOException {
        String cur = initialRef;
        Set<String> chain = new LinkedHashSet<>();
        while (cur.startsWith("#")) {
            String key = cur.substring(1);
            if (!chain.add(key)) {
                violations.add(new Violation(platform.id, ownerId, filePath, field,
                        "acyclic texture alias chain", "#" + String.join(" -> #", chain) + " -> #" + key,
                        "Texture alias cycle"));
                return null;
            }
            String next = mergedTextures.get(key);
            if (next == null) {
                violations.add(new Violation(platform.id, ownerId, filePath, field,
                        "defined texture variable '#" + key + "'", "UNDEFINED (available: " + mergedTextures.keySet() + ")",
                        "Broken texture alias"));
                return null;
            }
            cur = next;
        }
        ResourceId texId = parseResourceId(cur);
        if (texId == null) {
            violations.add(new Violation(platform.id, ownerId, filePath, field,
                    "valid texture ResourceLocation", cur, "Malformed texture location"));
            return null;
        }
        if (MOD_ID.equals(texId.namespace)) {
            String pngPath = "assets/" + MOD_ID + "/textures/" + texId.path + ".png";
            inspectPng(platform, ownerId, pngPath, field + " -> " + cur, tree, imageCache, violations);
        } else if (!"minecraft".equals(texId.namespace)) {
            violations.add(new Violation(platform.id, ownerId, filePath, field,
                    MOD_ID + ":* or minecraft:* texture", cur, "Unscoped external texture namespace"));
        }
        return cur;
    }

    private record ImageStats(int width, int height, int transparentPixels, int opaquePixels, String argbSha256) {}

    private static ImageStats inspectPng(
            Platform platform,
            String ownerId,
            String pngPath,
            String fieldChain,
            ResourceTree tree,
            Map<String, ImageStats> cache,
            List<Violation> violations
    ) throws IOException {
        if (cache.containsKey(pngPath)) return cache.get(pngPath);
        if (!tree.existsExact(pngPath)) {
            violations.add(new Violation(platform.id, ownerId, pngPath, fieldChain,
                    "existing PNG texture (exact case)", "MISSING", null));
            cache.put(pngPath, null);
            return null;
        }
        byte[] bytes = tree.readResourceBytes(pngPath);
        if (bytes == null || bytes.length < 8
                || (bytes[0] & 0xFF) != 0x89 || bytes[1] != 0x50 || bytes[2] != 0x4E || bytes[3] != 0x47) {
            violations.add(new Violation(platform.id, ownerId, pngPath, fieldChain,
                    "valid PNG header & image stream", "corrupt/non-PNG bytes", null));
            cache.put(pngPath, null);
            return null;
        }
        BufferedImage img;
        try {
            img = ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (Exception e) {
            violations.add(new Violation(platform.id, ownerId, pngPath, fieldChain,
                    "decodable PNG image", "ImageIO decode exception: " + e.getMessage(), null));
            cache.put(pngPath, null);
            return null;
        }
        if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) {
            violations.add(new Violation(platform.id, ownerId, pngPath, fieldChain,
                    "decodable non-empty PNG image", "undecodable PNG", null));
            cache.put(pngPath, null);
            return null;
        }

        int w = img.getWidth();
        int h = img.getHeight();
        int transparent = 0;
        int visible = 0;
        MessageDigest md = sha256();
        putIntBigEndian(md, w);
        putIntBigEndian(md, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = img.getRGB(x, y);
                int alpha = (argb >>> 24) & 0xFF;
                if (alpha == 0) {
                    transparent++;
                    // Canonicalize fully-transparent pixels to 0x00000000 to match PIL's canvas((0,0,0,0)).
                    putIntBigEndian(md, 0);
                } else {
                    visible++;
                    putIntBigEndian(md, argb);
                }
            }
        }
        if (visible == 0) {
            violations.add(new Violation(platform.id, ownerId, pngPath, fieldChain,
                    "at least 1 non-transparent pixel", "blank (100% transparent) sprite", null));
        }
        ImageStats stats = new ImageStats(w, h, transparent, visible, hex(md.digest()));
        cache.put(pngPath, stats);
        return stats;
    }

    private static void validateProtectedTool(
            Platform platform,
            String id,
            String expectedIconDigest,
            int minHeldElements,
            Map<String, JsonObject> parsedModels,
            ResourceTree tree,
            Map<String, ImageStats> imageCache,
            List<Violation> violations
    ) throws IOException {
        String fullId = MOD_ID + ":" + id;
        String entryPath = "assets/" + MOD_ID + "/models/item/" + id + ".json";
        JsonObject entry = parsedModels.get("item/" + id);
        if (entry == null) {
            violations.add(new Violation(platform.id, fullId, entryPath, "model",
                    "parsed separate_transforms tool model", "MISSING_OR_INVALID", null));
            return;
        }

        // 1. Exact platform loader, front GUI light, matching particle sprite
        String actualLoader = getString(entry, "loader");
        if (!platform.separateTransformsLoader.equals(actualLoader)) {
            violations.add(new Violation(platform.id, fullId, entryPath, "loader",
                    platform.separateTransformsLoader, String.valueOf(actualLoader),
                    "Tool separate_transforms loader mismatch"));
        }
        String guiLight = getString(entry, "gui_light");
        if (!"front".equals(guiLight)) {
            violations.add(new Violation(platform.id, fullId, entryPath, "gui_light",
                    "front", String.valueOf(guiLight), null));
        }
        String expectedIconRef = MOD_ID + ":item/" + id;
        String particle = entry.has("textures") && entry.get("textures").isJsonObject()
                ? getString(entry.getAsJsonObject("textures"), "particle") : null;
        if (!expectedIconRef.equals(particle)) {
            violations.add(new Violation(platform.id, fullId, entryPath, "textures.particle",
                    expectedIconRef, String.valueOf(particle), null));
        }

        // 2. perspectives.gui -> minecraft:item/generated + layer0 = immersive_tanning:item/<id>
        JsonObject perspectives = entry.has("perspectives") && entry.get("perspectives").isJsonObject()
                ? entry.getAsJsonObject("perspectives") : null;
        JsonObject gui = perspectives != null && perspectives.has("gui") && perspectives.get("gui").isJsonObject()
                ? perspectives.getAsJsonObject("gui") : null;
        if (gui == null) {
            violations.add(new Violation(platform.id, fullId, entryPath, "perspectives.gui",
                    "object with parent=minecraft:item/generated and layer0=" + expectedIconRef, "MISSING", null));
        } else {
            String guiParent = getString(gui, "parent");
            if (!"minecraft:item/generated".equals(guiParent)) {
                violations.add(new Violation(platform.id, fullId, entryPath, "perspectives.gui.parent",
                        "minecraft:item/generated", String.valueOf(guiParent), null));
            }
            String layer0 = gui.has("textures") && gui.get("textures").isJsonObject()
                    ? getString(gui.getAsJsonObject("textures"), "layer0") : null;
            if (!expectedIconRef.equals(layer0)) {
                violations.add(new Violation(platform.id, fullId, entryPath, "perspectives.gui.textures.layer0",
                        expectedIconRef, String.valueOf(layer0), "Wrong or swapped GUI sprite reference"));
            }
        }

        // 3. base.parent -> immersive_tanning:item/<id>_held with solid 3D elements using tool_materials
        String expectedHeldRef = MOD_ID + ":item/" + id + "_held";
        JsonObject base = entry.has("base") && entry.get("base").isJsonObject() ? entry.getAsJsonObject("base") : null;
        String baseParent = base != null ? getString(base, "parent") : null;
        if (!expectedHeldRef.equals(baseParent)) {
            violations.add(new Violation(platform.id, fullId, entryPath, "base.parent",
                    expectedHeldRef, String.valueOf(baseParent), null));
        }
        String heldPath = "assets/" + MOD_ID + "/models/item/" + id + "_held.json";
        JsonObject held = parsedModels.get("item/" + id + "_held");
        if (held == null) {
            violations.add(new Violation(platform.id, fullId, heldPath, "base.parent -> item/" + id + "_held",
                    "existing 3D held mesh JSON", "MISSING", null));
        } else {
            int elementCount = held.has("elements") && held.get("elements").isJsonArray()
                    ? held.getAsJsonArray("elements").size() : 0;
            if (elementCount < minHeldElements) {
                violations.add(new Violation(platform.id, fullId, heldPath, "elements",
                        ">= " + minHeldElements + " 3D cuboids", String.valueOf(elementCount),
                        "Missing or flattened held tool geometry"));
            }
            String detailsTex = held.has("textures") && held.get("textures").isJsonObject()
                    ? getString(held.getAsJsonObject("textures"), "details") : null;
            if (!(MOD_ID + ":block/tool_materials").equals(detailsTex)) {
                violations.add(new Violation(platform.id, fullId, heldPath, "textures.details",
                        MOD_ID + ":block/tool_materials", String.valueOf(detailsTex), null));
            }
        }

        // 4. textures/item/<id>.png -> 16x16 transparent inventory icon matching canonical artwork (catches swapped PNGs)
        String iconPath = "assets/" + MOD_ID + "/textures/item/" + id + ".png";
        ImageStats stats = inspectPng(platform, fullId, iconPath, "textures/item/" + id + ".png", tree, imageCache, violations);
        if (stats != null) {
            if (stats.width != 16 || stats.height != 16) {
                violations.add(new Violation(platform.id, fullId, iconPath, "dimensions",
                        "16x16", stats.width + "x" + stats.height, null));
            }
            if (stats.transparentPixels == 0) {
                violations.add(new Violation(platform.id, fullId, iconPath, "transparency",
                        "transparent inventory icon background", "0 transparent pixels", null));
            }
            if (!expectedIconDigest.equals(stats.argbSha256)) {
                String hint = stats.argbSha256.equals(AWL_ICON_ARGB_SHA256) ? "matches awl.png instead!"
                        : stats.argbSha256.equals(KNIFE_ICON_ARGB_SHA256) ? "matches tanners_knife.png instead!"
                        : "pixel content differs from art/tanning_art.py";
                violations.add(new Violation(platform.id, fullId, iconPath, "argbSha256",
                        expectedIconDigest, stats.argbSha256, hint));
            }
        }
    }

    private static void validateSharedMaterialSheet(
            Platform platform,
            ResourceTree tree,
            Map<String, ImageStats> imageCache,
            List<Violation> violations
    ) throws IOException {
        String sheetPath = "assets/" + MOD_ID + "/textures/block/tool_materials.png";
        ImageStats stats = inspectPng(platform, MOD_ID + ":tool_materials", sheetPath,
                "textures/block/tool_materials.png", tree, imageCache, violations);
        if (stats != null) {
            if (stats.width != 16 || stats.height != 16) {
                violations.add(new Violation(platform.id, MOD_ID + ":tool_materials", sheetPath, "dimensions",
                        "16x16", stats.width + "x" + stats.height, null));
            }
            if (!TOOL_MATERIALS_ARGB_SHA256.equals(stats.argbSha256)) {
                violations.add(new Violation(platform.id, MOD_ID + ":tool_materials", sheetPath, "argbSha256",
                        TOOL_MATERIALS_ARGB_SHA256, stats.argbSha256, "Shared tool material sheet altered"));
            }
        }
    }

    // ------------------------------------------------------------------ datapacks & localization

    private static void validateDatapackLayoutAndJson(
            Platform platform, ResourceTree tree, List<Violation> violations) throws IOException {
        List<String> forbiddenPrefixes = platform.pluralDatapackDirs
                ? List.of("data/" + MOD_ID + "/recipe/", "data/" + MOD_ID + "/loot_table/",
                          "data/" + MOD_ID + "/advancement/", "data/" + MOD_ID + "/tags/item/",
                          "data/" + MOD_ID + "/tags/block/", "data/" + MOD_ID + "/tags/entity_type/")
                : List.of("data/" + MOD_ID + "/recipes/", "data/" + MOD_ID + "/loot_tables/",
                          "data/" + MOD_ID + "/advancements/", "data/" + MOD_ID + "/tags/items/",
                          "data/" + MOD_ID + "/tags/blocks/", "data/" + MOD_ID + "/tags/entity_types/");

        for (String entry : tree.allEntries()) {
            for (String badPrefix : forbiddenPrefixes) {
                if (entry.startsWith(badPrefix)) {
                    violations.add(new Violation(platform.id, "<datapack>", entry, "directoryConvention",
                            platform.pluralDatapackDirs ? "1.20.1 plural datapack folders" : "1.21.1 singular datapack folders",
                            badPrefix, "Datapack file in wrong-version directory is silently ignored by Minecraft"));
                }
            }
        }

        // Validate recipes
        String recipeDir = "data/" + MOD_ID + "/" + (platform.pluralDatapackDirs ? "recipes/" : "recipe/");
        for (String recipePath : tree.listFiles(recipeDir, ".json")) {
            JsonObject r = readStrictJsonObject(platform, "<recipe>", recipePath, tree, violations);
            if (r == null) continue;
            if (!r.has("type") || !r.get("type").isJsonPrimitive()) {
                violations.add(new Violation(platform.id, "<recipe>", recipePath, "type",
                        "recipe serializer ID", String.valueOf(r.get("type")), null));
            }
            if (platform == Platform.NEOFORGE) {
                if (r.has("conditions")) {
                    violations.add(new Violation(platform.id, "<recipe>", recipePath, "conditions",
                            "neoforge:conditions", "conditions", "Forge 1.20.1 conditions key ignored on NeoForge 1.21.1"));
                }
                checkConditionsArray(platform, recipePath, r.getAsJsonArray("neoforge:conditions"), "neoforge:", violations);
            } else {
                if (r.has("neoforge:conditions")) {
                    violations.add(new Violation(platform.id, "<recipe>", recipePath, "neoforge:conditions",
                            "conditions", "neoforge:conditions", "NeoForge conditions key ignored on Forge 1.20.1"));
                }
                checkConditionsArray(platform, recipePath, r.getAsJsonArray("conditions"), "forge:", violations);
            }
        }

        // Validate advancements (catches 1.21.1 silent DisplayInfo icon "item" vs "id" drop!)
        String advDir = "data/" + MOD_ID + "/" + (platform.pluralDatapackDirs ? "advancements/" : "advancement/");
        for (String advPath : tree.listFiles(advDir, ".json")) {
            JsonObject adv = readStrictJsonObject(platform, "<advancement>", advPath, tree, violations);
            if (adv == null) continue;
            if (adv.has("display") && adv.get("display").isJsonObject()) {
                JsonObject display = adv.getAsJsonObject("display");
                if (display.has("icon") && display.get("icon").isJsonObject()) {
                    JsonObject icon = display.getAsJsonObject("icon");
                    String requiredKey = platform == Platform.NEOFORGE ? "id" : "item";
                    String forbiddenKey = platform == Platform.NEOFORGE ? "item" : "id";
                    if (icon.has(forbiddenKey) || !icon.has(requiredKey)) {
                        violations.add(new Violation(platform.id, "<advancement>", advPath, "display.icon." + requiredKey,
                                "icon object with '" + requiredKey + "' key", icon.toString(),
                                platform == Platform.NEOFORGE
                                        ? "MC 1.21.1 ItemStack.STRICT_CODEC requires 'id'; 'item' silently drops DisplayInfo!"
                                        : "MC 1.20.1 Advancement DisplayInfo requires 'item'"));
                    }
                }
            }
        }

        // Validate work patterns
        String wpDir = "data/" + MOD_ID + "/" + MOD_ID + "/work_patterns/";
        for (String wpPath : tree.listFiles(wpDir, ".json")) {
            JsonObject wp = readStrictJsonObject(platform, "<work_pattern>", wpPath, tree, violations);
            if (wp != null) {
                validateWorkPatternJson(platform, wpPath, wp, violations);
            }
        }
    }

    private static void checkConditionsArray(
            Platform platform, String path, JsonArray conds, String expectedPrefix, List<Violation> violations) {
        if (conds == null) return;
        for (int i = 0; i < conds.size(); i++) {
            if (!conds.get(i).isJsonObject()) continue;
            String type = getString(conds.get(i).getAsJsonObject(), "type");
            if (type == null || (!type.startsWith(expectedPrefix) && !type.startsWith(MOD_ID + ":"))) {
                violations.add(new Violation(platform.id, "<recipe>", path, "conditions[" + i + "].type",
                        expectedPrefix + "*", String.valueOf(type), "Wrong-loader recipe condition"));
            }
        }
    }

    private static void validateWorkPatternJson(
            Platform platform, String path, JsonObject json, List<Violation> violations) {
        int schema = json.has("schema_version") && json.get("schema_version").isJsonPrimitive()
                ? json.get("schema_version").getAsInt() : 1;
        if (schema != 1) {
            violations.add(new Violation(platform.id, "<work_pattern>", path, "schema_version", "1", String.valueOf(schema), null));
            return;
        }
        if (!json.has("panels") || !json.get("panels").isJsonArray()) {
            violations.add(new Violation(platform.id, "<work_pattern>", path, "panels", "1-8 panel objects", "MISSING", null));
            return;
        }
        JsonArray panels = json.getAsJsonArray("panels");
        if (panels.isEmpty() || panels.size() > 8) {
            violations.add(new Violation(platform.id, "<work_pattern>", path, "panels.size", "1..8", String.valueOf(panels.size()), null));
            return;
        }
        Map<String, Integer> panelIndex = new HashMap<>();
        for (int i = 0; i < panels.size(); i++) {
            if (!panels.get(i).isJsonObject()) continue;
            String pid = getString(panels.get(i).getAsJsonObject(), "id");
            if (pid == null || panelIndex.put(pid, i) != null) {
                violations.add(new Violation(platform.id, "<work_pattern>", path, "panels[" + i + "].id",
                        "unique panel id", String.valueOf(pid), null));
            }
        }
        List<int[]> deps = new ArrayList<>();
        for (int i = 0; i < panels.size(); i++) {
            JsonObject p = panels.get(i).getAsJsonObject();
            if (!p.has("outline") || !p.get("outline").isJsonArray() || p.getAsJsonArray("outline").size() < 3) {
                violations.add(new Violation(platform.id, "<work_pattern>", path, "panels[" + i + "].outline",
                        ">= 3 [x,y] points", String.valueOf(p.get("outline")), null));
            } else {
                checkPointArray(platform, path, "panels[" + i + "].outline", p.getAsJsonArray("outline"), violations);
            }
            if (p.has("depends_on") && p.get("depends_on").isJsonArray()) {
                JsonArray da = p.getAsJsonArray("depends_on");
                int[] arr = new int[da.size()];
                Arrays.fill(arr, -1);
                for (int d = 0; d < da.size(); d++) {
                    String depName = da.get(d).getAsString();
                    Integer idx = panelIndex.get(depName);
                    if (idx == null || idx == i) {
                        violations.add(new Violation(platform.id, "<work_pattern>", path, "panels[" + i + "].depends_on",
                                "valid distinct panel id", depName, null));
                    } else {
                        arr[d] = idx;
                    }
                }
                deps.add(arr);
            } else {
                deps.add(new int[0]);
            }
        }
        int[] state = new int[panels.size()];
        for (int i = 0; i < panels.size(); i++) {
            if (state[i] == 0 && hasDepCycle(deps, i, state)) {
                violations.add(new Violation(platform.id, "<work_pattern>", path, "panels.depends_on",
                        "acyclic panel dependency graph", "cycle detected", null));
                break;
            }
        }
        if (!json.has("joins") || !json.get("joins").isJsonArray() || json.getAsJsonArray("joins").isEmpty()
                || json.getAsJsonArray("joins").size() > 8) {
            violations.add(new Violation(platform.id, "<work_pattern>", path, "joins", "1..8 joins",
                    String.valueOf(json.get("joins")), null));
        } else {
            int totalActions = 0;
            JsonArray joins = json.getAsJsonArray("joins");
            for (int j = 0; j < joins.size(); j++) {
                JsonObject join = joins.get(j).getAsJsonObject();
                int actions = join.has("actions") ? join.get("actions").getAsInt() : 4;
                if (actions < 1 || actions > 12) {
                    violations.add(new Violation(platform.id, "<work_pattern>", path, "joins[" + j + "].actions",
                            "1..12", String.valueOf(actions), null));
                }
                totalActions += actions;
                if (join.has("pull") && join.get("pull").isJsonObject()) {
                    JsonObject pull = join.getAsJsonObject("pull");
                    double min = pull.has("min") ? pull.get("min").getAsDouble() : 0.18;
                    double ideal = pull.has("ideal") ? pull.get("ideal").getAsDouble() : 0.25;
                    double max = pull.has("max") ? pull.get("max").getAsDouble() : 0.35;
                    if (!Double.isFinite(min) || !Double.isFinite(ideal) || !Double.isFinite(max)
                            || !(min > 0.02 && min < ideal && ideal < max && max <= 0.8)) {
                        violations.add(new Violation(platform.id, "<work_pattern>", path, "joins[" + j + "].pull",
                                "0.02 < min < ideal < max <= 0.8", min + "/" + ideal + "/" + max, null));
                    }
                }
            }
            if (totalActions > 20) {
                violations.add(new Violation(platform.id, "<work_pattern>", path, "joins.totalActions",
                        "<= 20", String.valueOf(totalActions), null));
            }
        }
        if (json.has("quality_weights") && json.get("quality_weights").isJsonObject()) {
            JsonObject w = json.getAsJsonObject("quality_weights");
            double wc = w.has("cutting") ? w.get("cutting").getAsDouble() : 0.25;
            double wa = w.has("assembly") ? w.get("assembly").getAsDouble() : 0.15;
            double ws = w.has("stitching") ? w.get("stitching").getAsDouble() : 0.6;
            if (!Double.isFinite(wc) || !Double.isFinite(wa) || !Double.isFinite(ws)
                    || wc < 0 || wc > 1 || wa < 0 || wa > 1 || ws < 0 || ws > 1 || (wc + wa + ws) <= 0) {
                violations.add(new Violation(platform.id, "<work_pattern>", path, "quality_weights",
                        "each in [0,1] and sum > 0", wc + "/" + wa + "/" + ws, null));
            }
        }
    }

    private static void checkPointArray(
            Platform platform, String path, String field, JsonArray pts, List<Violation> violations) {
        if (pts.size() > 32) {
            violations.add(new Violation(platform.id, "<work_pattern>", path, field, "<= 32 points",
                    String.valueOf(pts.size()), null));
            return;
        }
        for (int i = 0; i < pts.size(); i++) {
            if (!pts.get(i).isJsonArray() || pts.get(i).getAsJsonArray().size() != 2) {
                violations.add(new Violation(platform.id, "<work_pattern>", path, field + "[" + i + "]",
                        "[x, y] pair", String.valueOf(pts.get(i)), null));
                continue;
            }
            JsonArray pair = pts.get(i).getAsJsonArray();
            double x = pair.get(0).getAsDouble();
            double y = pair.get(1).getAsDouble();
            if (!Double.isFinite(x) || !Double.isFinite(y) || x < 0.0 || x > 1.0 || y < 0.0 || y > 1.0) {
                violations.add(new Violation(platform.id, "<work_pattern>", path, field + "[" + i + "]",
                        "finite coordinates in 0..1", "[" + x + ", " + y + "]", null));
            }
        }
    }

    private static boolean hasDepCycle(List<int[]> deps, int node, int[] state) {
        state[node] = 1;
        for (int next : deps.get(node)) {
            if (next < 0 || next >= state.length) continue;
            if (state[next] == 1) return true;
            if (state[next] == 0 && hasDepCycle(deps, next, state)) return true;
        }
        state[node] = 2;
        return false;
    }

    private static void validateLangFiles(
            Platform platform,
            Set<String> discoveredItems,
            Set<String> discoveredBlocks,
            ResourceTree tree,
            List<Violation> violations
    ) throws IOException {
        String enPath = "assets/" + MOD_ID + "/lang/en_us.json";
        if (!tree.existsExact(enPath)) {
            violations.add(new Violation(platform.id, "<lang>", enPath, "en_us.json", "existing en_us.json", "MISSING", null));
            return;
        }
        JsonObject en = readStrictJsonObject(platform, "<lang>", enPath, tree, violations);
        if (en == null) return;

        for (String block : discoveredBlocks) {
            String key = "block." + MOD_ID + "." + block;
            if (!en.has(key)) {
                violations.add(new Violation(platform.id, MOD_ID + ":" + block, enPath, key,
                        "translated block name", "MISSING", null));
            }
        }
        for (String item : discoveredItems) {
            if (discoveredBlocks.contains(item)) continue;
            String key = "item." + MOD_ID + "." + item;
            if (!en.has(key)) {
                violations.add(new Violation(platform.id, MOD_ID + ":" + item, enPath, key,
                        "translated item name", "MISSING", null));
            }
        }

        // Sounds subtitles check
        String soundsPath = "assets/" + MOD_ID + "/sounds.json";
        if (tree.existsExact(soundsPath)) {
            JsonObject sounds = readStrictJsonObject(platform, "<sounds>", soundsPath, tree, violations);
            if (sounds != null) {
                for (Map.Entry<String, JsonElement> e : sounds.entrySet()) {
                    if (!e.getValue().isJsonObject()) continue;
                    JsonObject sObj = e.getValue().getAsJsonObject();
                    String sub = getString(sObj, "subtitle");
                    if (sub != null && !en.has(sub)) {
                        violations.add(new Violation(platform.id, e.getKey(), soundsPath, "subtitle",
                                "key present in en_us.json", sub + " MISSING", null));
                    }
                    if (sObj.has("sounds") && sObj.get("sounds").isJsonArray()) {
                        for (JsonElement se : sObj.getAsJsonArray("sounds")) {
                            String soundRef = se.isJsonPrimitive() ? se.getAsString()
                                    : (se.isJsonObject() ? getString(se.getAsJsonObject(), "name") : null);
                            if (soundRef != null && soundRef.startsWith(MOD_ID + ":")) {
                                String oggPath = "assets/" + MOD_ID + "/sounds/" + soundRef.substring(MOD_ID.length() + 1) + ".ogg";
                                if (!tree.existsExact(oggPath)) {
                                    violations.add(new Violation(platform.id, e.getKey(), oggPath, "sounds.json -> " + soundRef,
                                            "existing .ogg file", "MISSING", null));
                                }
                            }
                        }
                    }
                }
            }
        }

        // Format specifier parity across all lang files
        Map<String, List<String>> enSpecs = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : en.entrySet()) {
            if (e.getValue().isJsonPrimitive()) {
                enSpecs.put(e.getKey(), extractFormatSpecifiers(e.getValue().getAsString()));
            }
        }
        for (String langPath : tree.listFiles("assets/" + MOD_ID + "/lang/", ".json")) {
            if (langPath.equals(enPath)) continue;
            JsonObject loc = readStrictJsonObject(platform, "<lang>", langPath, tree, violations);
            if (loc == null) continue;
            for (Map.Entry<String, JsonElement> e : loc.entrySet()) {
                if (!e.getValue().isJsonPrimitive()) continue;
                List<String> expected = enSpecs.get(e.getKey());
                if (expected == null) continue;
                List<String> actual = extractFormatSpecifiers(e.getValue().getAsString());
                if (!expected.equals(actual)) {
                    violations.add(new Violation(platform.id, "<lang>", langPath, e.getKey(),
                            "format specifiers " + expected, "format specifiers " + actual, null));
                }
            }
        }
    }

    private static List<String> extractFormatSpecifiers(String text) {
        List<String> specs = new ArrayList<>();
        Matcher m = FORMAT_SPECIFIER.matcher(text);
        int implicitIndex = 1;
        while (m.find()) {
            String token = m.group();
            if ("%%".equals(token) || "%n".equals(token)) continue;
            String pos = m.group(1);
            char conv = token.charAt(token.length() - 1);
            int idx = pos != null ? Integer.parseInt(pos.substring(0, pos.length() - 1)) : implicitIndex++;
            specs.add(idx + ":" + conv);
        }
        Collections.sort(specs);
        return specs;
    }

    // ------------------------------------------------------------------ cross-platform shared art & model parity

    private static void validateCrossPlatformParity(
            Platform platform, ResourceTree tree, Path peerResourcesRoot, List<Violation> violations) throws IOException {
        try (DirectoryTree peer = new DirectoryTree(peerResourcesRoot, null)) {
            Set<String> ourPngs = tree.listFiles("assets/" + MOD_ID + "/textures/", ".png");
            Set<String> peerPngs = peer.listFiles("assets/" + MOD_ID + "/textures/", ".png");
            for (String p : ourPngs) {
                if (!peerPngs.contains(p)) {
                    violations.add(new Violation(platform.id, "<parity>", p, "peerTexture",
                            "present in both Forge and NeoForge", "missing in peer", null));
                    continue;
                }
                byte[] a = tree.readResourceBytes(p);
                byte[] b = peer.readResourceBytes(p);
                if (!Arrays.equals(a, b)) {
                    violations.add(new Violation(platform.id, "<parity>", p, "sharedTextureBytes",
                            "byte-identical shared texture across platforms", "differs from peer", null));
                }
            }
            for (String p : peerPngs) {
                if (!ourPngs.contains(p)) {
                    violations.add(new Violation(platform.id, "<parity>", p, "peerTexture",
                            "present in both Forge and NeoForge", "missing locally", null));
                }
            }

            Set<String> ourModels = tree.listFiles("assets/" + MOD_ID + "/models/", ".json");
            Set<String> peerModels = peer.listFiles("assets/" + MOD_ID + "/models/", ".json");
            if (!ourModels.equals(peerModels)) {
                violations.add(new Violation(platform.id, "<parity>", "assets/" + MOD_ID + "/models/", "modelInventory",
                        peerModels.toString(), ourModels.toString(), "Model file set drifted between Forge and NeoForge"));
            }
            for (String mPath : ourModels) {
                if (!peerModels.contains(mPath)) continue;
                JsonObject ours = JsonParser.parseString(tree.readUtf8(mPath)).getAsJsonObject();
                JsonObject theirs = JsonParser.parseString(peer.readUtf8(mPath)).getAsJsonObject();
                boolean isSeparateTransformsTool = mPath.endsWith("/models/item/awl.json")
                        || mPath.endsWith("/models/item/tanners_knife.json");
                if (isSeparateTransformsTool) {
                    JsonObject oursNorm = ours.deepCopy();
                    JsonObject theirsNorm = theirs.deepCopy();
                    oursNorm.remove("loader");
                    theirsNorm.remove("loader");
                    if (!oursNorm.equals(theirsNorm)) {
                        violations.add(new Violation(platform.id, "<parity>", mPath, "modelBody",
                                "identical except platform loader", "body differs from peer", null));
                    }
                } else if (!ours.equals(theirs)) {
                    violations.add(new Violation(platform.id, "<parity>", mPath, "modelJson",
                            "identical shared model JSON across platforms", "differs from peer", null));
                }
            }
        }
    }

    // ------------------------------------------------------------------ JSON & resource tree helpers

    private static JsonObject readStrictJsonObject(
            Platform platform, String ownerId, String path, ResourceTree tree, List<Violation> violations) throws IOException {
        String raw = tree.readUtf8(path);
        if (raw == null) {
            violations.add(new Violation(platform.id, ownerId, path, "file", "readable UTF-8 JSON", "MISSING", null));
            return null;
        }
        try {
            JsonReader reader = new JsonReader(new StringReader(raw));
            reader.setLenient(false);
            JsonElement el = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                violations.add(new Violation(platform.id, ownerId, path, "json",
                        "single root JSON object", "trailing tokens after root value", null));
                return null;
            }
            if (!el.isJsonObject()) {
                violations.add(new Violation(platform.id, ownerId, path, "json",
                        "JSON object", el.getClass().getSimpleName(), null));
                return null;
            }
            return el.getAsJsonObject();
        } catch (JsonParseException | IOException | IllegalStateException e) {
            violations.add(new Violation(platform.id, ownerId, path, "jsonSyntax",
                    "valid strict JSON", e.getMessage(), null));
            return null;
        }
    }

    private record ResourceId(String namespace, String path) {}

    private static ResourceId parseResourceId(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        int colon = raw.indexOf(':');
        String ns = colon >= 0 ? raw.substring(0, colon) : "minecraft";
        String path = colon >= 0 ? raw.substring(colon + 1) : raw;
        if (colon >= 0 && raw.indexOf(':', colon + 1) >= 0) return null;
        if (!ns.matches("[a-z0-9_.-]+") || !path.matches("[a-z0-9_./-]+")) return null;
        return new ResourceId(ns, path);
    }

    private static String getString(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : null;
    }

    private static String qualifyField(String prefix, String field) {
        if (prefix == null || prefix.isEmpty()) return field;
        return prefix + "." + field;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void putIntBigEndian(MessageDigest md, int v) {
        md.update((byte) (v >>> 24));
        md.update((byte) (v >>> 16));
        md.update((byte) (v >>> 8));
        md.update((byte) v);
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >>> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private interface ResourceTree extends AutoCloseable {
        boolean existsExact(String relPath) throws IOException;
        byte[] readResourceBytes(String relPath) throws IOException;
        byte[] readClassBytes(String relClassPath) throws IOException;
        Set<String> listFiles(String prefix, String suffix) throws IOException;
        Set<String> listClassFiles() throws IOException;
        Set<String> allEntries() throws IOException;

        default String readUtf8(String relPath) throws IOException {
            byte[] b = readResourceBytes(relPath);
            return b == null ? null : new String(b, StandardCharsets.UTF_8);
        }

        @Override
        void close() throws IOException;
    }

    private static final class DirectoryTree implements ResourceTree {
        private final Path resourcesRoot;
        private final Path classesRoot;

        DirectoryTree(Path resourcesRoot, Path classesRoot) {
            this.resourcesRoot = Objects.requireNonNull(resourcesRoot).toAbsolutePath().normalize();
            this.classesRoot = classesRoot == null ? null : classesRoot.toAbsolutePath().normalize();
        }

        @Override
        public boolean existsExact(String relPath) throws IOException {
            Path resolved = resourcesRoot.resolve(relPath).normalize();
            if (!resolved.startsWith(resourcesRoot) || !Files.isRegularFile(resolved)) return false;
            Path realBase = resourcesRoot.toRealPath();
            Path realTarget = resolved.toRealPath();
            String actualRel = realBase.relativize(realTarget).toString().replace('\\', '/');
            return actualRel.equals(relPath);
        }

        @Override
        public byte[] readResourceBytes(String relPath) throws IOException {
            if (!existsExact(relPath)) return null;
            return Files.readAllBytes(resourcesRoot.resolve(relPath));
        }

        @Override
        public byte[] readClassBytes(String relClassPath) throws IOException {
            if (classesRoot == null) return null;
            Path p = classesRoot.resolve(relClassPath).normalize();
            if (!p.startsWith(classesRoot) || !Files.isRegularFile(p)) return null;
            return Files.readAllBytes(p);
        }

        @Override
        public Set<String> listFiles(String prefix, String suffix) throws IOException {
            Set<String> out = new TreeSet<>();
            if (!Files.isDirectory(resourcesRoot)) return out;
            try (Stream<Path> s = Files.walk(resourcesRoot)) {
                s.filter(Files::isRegularFile).forEach(p -> {
                    String rel = resourcesRoot.relativize(p).toString().replace('\\', '/');
                    if (rel.startsWith(prefix) && rel.endsWith(suffix)) out.add(rel);
                });
            }
            return out;
        }

        @Override
        public Set<String> listClassFiles() throws IOException {
            Set<String> out = new TreeSet<>();
            if (classesRoot == null || !Files.isDirectory(classesRoot)) return out;
            try (Stream<Path> s = Files.walk(classesRoot)) {
                s.filter(Files::isRegularFile).forEach(p -> {
                    String rel = classesRoot.relativize(p).toString().replace('\\', '/');
                    if (rel.endsWith(".class")) out.add(rel);
                });
            }
            return out;
        }

        @Override
        public Set<String> allEntries() throws IOException {
            return listFiles("", "");
        }

        @Override
        public void close() {}
    }

    /** Reads exclusively from a packaged JAR with zero fallback to filesystem sources. */
    private static final class ArchiveTree implements ResourceTree {
        private final ZipFile zip;
        private final Set<String> entries;

        ArchiveTree(Path jarPath) throws IOException {
            this.zip = new ZipFile(jarPath.toFile(), StandardCharsets.UTF_8);
            Set<String> names = new TreeSet<>();
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.isDirectory()) names.add(e.getName());
            }
            this.entries = Collections.unmodifiableSet(names);
        }

        @Override
        public boolean existsExact(String relPath) {
            return entries.contains(relPath);
        }

        @Override
        public byte[] readResourceBytes(String relPath) throws IOException {
            if (!entries.contains(relPath)) return null;
            ZipEntry e = zip.getEntry(relPath);
            if (e == null || e.isDirectory()) return null;
            try (InputStream in = zip.getInputStream(e)) {
                return in.readAllBytes();
            }
        }

        @Override
        public byte[] readClassBytes(String relClassPath) throws IOException {
            return readResourceBytes(relClassPath);
        }

        @Override
        public Set<String> listFiles(String prefix, String suffix) {
            Set<String> out = new TreeSet<>();
            for (String e : entries) {
                if (e.startsWith(prefix) && e.endsWith(suffix)) out.add(e);
            }
            return out;
        }

        @Override
        public Set<String> listClassFiles() {
            return listFiles("", ".class");
        }

        @Override
        public Set<String> allEntries() {
            return entries;
        }

        @Override
        public void close() throws IOException {
            zip.close();
        }
    }

    // ------------------------------------------------------------------ CLI entrypoint for Gradle validateReleaseJar

    public static void main(String[] args) throws IOException {
        Platform platform = null;
        String version = null;
        Path jarPath = null;
        Path peerResources = null;
        Path reportPath = null;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--platform" -> platform = Platform.fromString(args[++i]);
                case "--version" -> version = args[++i];
                case "--jar" -> jarPath = Path.of(args[++i]);
                case "--peer-resources" -> peerResources = Path.of(args[++i]);
                case "--report" -> reportPath = Path.of(args[++i]);
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }
        if (platform == null || jarPath == null) {
            throw new IllegalArgumentException("Usage: AssetAndArchiveValidator --platform <forge|neoforge> --version <ver> --jar <path> [--peer-resources <dir>] [--report <file>]");
        }

        ValidationResult result = validateArchive(platform, version, jarPath, peerResources);
        String report = result.formatReport();
        if (reportPath != null) {
            Files.createDirectories(reportPath.getParent());
            Files.writeString(reportPath, report, StandardCharsets.UTF_8);
        }
        System.out.print(report);
        if (!result.isValid()) {
            System.exit(1);
        }
    }

    private AssetAndArchiveValidator() {}
}
