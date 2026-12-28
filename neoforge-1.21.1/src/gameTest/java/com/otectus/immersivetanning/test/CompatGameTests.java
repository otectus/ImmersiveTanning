package com.otectus.immersivetanning.test;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.blockentity.TannersRackBlockEntity;
import com.otectus.immersivetanning.config.ServerConfig;
import com.otectus.immersivetanning.effect.LeatherworkEffects;
import com.otectus.immersivetanning.hide.HideData;
import com.otectus.immersivetanning.hide.HideItems;
import com.otectus.immersivetanning.hide.HideSize;
import com.otectus.immersivetanning.hide.HideSourceLoader;
import com.otectus.immersivetanning.item.RawHideItem;
import com.otectus.immersivetanning.leather.Finish;
import com.otectus.immersivetanning.leather.LeatherworkData;
import com.otectus.immersivetanning.loot.HideDrops;
import com.otectus.immersivetanning.station.BenchStationLogic;
import com.otectus.immersivetanning.recipe.EquipmentSeams;
import com.otectus.immersivetanning.recipe.TanningData;
import com.otectus.immersivetanning.registry.ModBlocks;
import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.registry.ModTags;
import com.otectus.immersivetanning.compat.villager.TanningVillagerTrades;
import com.otectus.immersivetanning.trait.HideTraitLoader;
import com.otectus.immersivetanning.trait.TraitEffects;
import com.otectus.immersivetanning.trait.TraitRef;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * Modpack integration: hides through Forge entity tags and the drops fallback, foreign hides on the rack, carcass
 * kills, trait damage tags, loot functions, village trades, bench experience and tag-chosen seams. The test datapack
 * (src/gameTest/resources) stands vanilla content in for modded content.
 */
@GameTestHolder(ImmersiveTanning.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CompatGameTests {

    @GameTest(template = "empty")
    public static void forgeEntityTagsDropHides(GameTestHelper h) {
        HideSourceLoader.HideSource ravager = HideSourceLoader.forEntity(EntityType.RAVAGER);
        h.assertTrue(ravager != null && ravager.size() == HideSize.LARGE, "An animal in #forge:cow drops a large hide like a cow");
        HideSourceLoader.HideSource apex = HideSourceLoader.all().stream().filter(s -> s.trait() != null && s.trait().getPath().equals("ironhide"))
                .findFirst().orElse(null);
        h.assertTrue(apex != null && apex.traitRef() != null && apex.traitRef().strength() > 1.5F, "Apex creatures carry a stronger trait");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void foreignHidesMountOnTheRack(GameTestHelper h) {
        var level = h.getLevel();
        HideData rabbit = HideItems.resolve(level, new ItemStack(Items.RABBIT_HIDE)).orElse(null);
        h.assertTrue(rabbit != null && rabbit.size() == HideSize.SMALL && !rabbit.isFleshed(), "Rabbit hide mounts as a small raw hide");
        HideData membrane = HideItems.resolve(level, new ItemStack(Items.PHANTOM_MEMBRANE)).orElse(null);
        h.assertTrue(membrane != null && membrane.trait() != null && membrane.trait().id().equals(ImmersiveTanning.id("lightweight")),
                "A mounting recipe can give the hide a trait");
        h.assertTrue(HideItems.resolve(level, new ItemStack(Items.BONE)).isEmpty(), "Other items are not hides");
        h.assertTrue(HideItems.recipe(level, new ItemStack(ModItems.rawHide(HideSize.LARGE))).isEmpty()
                && HideItems.isMountable(level, new ItemStack(ModItems.rawHide(HideSize.LARGE))), "Raw hides need no recipe");

        h.setBlock(TestSupport.STATION, ModBlocks.TANNERS_RACK.get());
        TannersRackBlockEntity rack = (TannersRackBlockEntity) level.getBlockEntity(h.absolutePos(TestSupport.STATION));
        FakePlayer player = TestSupport.player(h);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PHANTOM_MEMBRANE, 2));
        TestSupport.use(h, player);
        h.assertTrue(rack.mode() == TannersRackBlockEntity.Mode.RAW && rack.hide().size() == HideSize.SMALL
                && rack.hide().trait() != null, "The membrane is laid on the beam as a small lightweight hide");
        h.assertTrue(player.getMainHandItem().getCount() == 1, "One membrane is used");
        ItemStack back = rack.takeRaw();
        h.assertTrue(back.getItem() instanceof RawHideItem raw && raw.size() == HideSize.SMALL, "Taken back, it is an ordinary raw hide");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void carcassKillsLeaveTheSkinToTheButcher(GameTestHelper h) {
        Cow cow = EntityType.COW.create(h.getLevel());
        FakePlayer player = TestSupport.player(h);
        HideSourceLoader.HideSource source = HideSourceLoader.forEntity(EntityType.COW);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_HOE));
        h.assertTrue(HideDrops.butcheredAsCarcass(cow, player), "A carcass tool on a carcass animal is a carcass kill");
        List<ItemStack> loot = new ArrayList<>(List.of(new ItemStack(Items.LEATHER, 2), new ItemStack(Items.BEEF)));
        HideDrops.apply(loot, cow, source, player, 0, h.getLevel().getRandom());
        h.assertTrue(loot.size() == 1 && loot.get(0).is(Items.BEEF), "A carcass kill drops neither leather nor a hide");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        h.assertTrue(!HideDrops.butcheredAsCarcass(cow, player), "A sword kill is not a carcass kill");
        loot = new ArrayList<>(List.of(new ItemStack(Items.LEATHER, 2)));
        HideDrops.apply(loot, cow, source, player, 0, h.getLevel().getRandom());
        h.assertTrue(loot.size() == 1 && loot.get(0).is(ModItems.rawHide(HideSize.LARGE)), "A sword kill drops the hide instead of leather");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_HOE));
        cow.setBaby(true);
        h.assertTrue(!HideDrops.butcheredAsCarcass(cow, player), "Calves are never carcasses");
        h.assertTrue(!HideDrops.butcheredAsCarcass(EntityType.STRIDER.create(h.getLevel()), player), "Animals without a skin keep their hide");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void dropsWithoutALootTableGetHides(GameTestHelper h) {
        var level = h.getLevel();
        Cow cow = EntityType.COW.create(level);
        cow.setPos(h.absoluteVec(TestSupport.STATION.getCenter()));
        List<ItemEntity> drops = new ArrayList<>();
        drops.add(new ItemEntity(level, cow.getX(), cow.getY(), cow.getZ(), new ItemStack(Items.LEATHER, 3)));
        drops.add(new ItemEntity(level, cow.getX(), cow.getY(), cow.getZ(), new ItemStack(Items.BEEF)));
        HideDrops.onLivingDrops(new LivingDropsEvent(cow, level.damageSources().generic(), drops, true));
        h.assertTrue(drops.size() == 2 && drops.stream().anyMatch(e -> e.getItem().is(ModItems.rawHide(HideSize.LARGE)))
                && drops.stream().noneMatch(e -> e.getItem().is(Items.LEATHER)), "Custom leather drops become the hide");

        drops.add(new ItemEntity(level, cow.getX(), cow.getY(), cow.getZ(), new ItemStack(Items.LEATHER)));
        HideDrops.onLivingDrops(new LivingDropsEvent(cow, level.damageSources().generic(), drops, true));
        h.assertTrue(drops.stream().filter(e -> e.getItem().is(ModItems.rawHide(HideSize.LARGE))).count() == 1
                && drops.stream().noneMatch(e -> e.getItem().is(Items.LEATHER) || e.getItem().is(ModItems.BINDING_LEATHER.get())),
                "Drops that already hold a hide get no second one, and leather dropped on top of it goes");

        Zombie zombie = EntityType.ZOMBIE.create(level);
        List<ItemEntity> zombieDrops = new ArrayList<>();
        zombieDrops.add(new ItemEntity(level, 0, 0, 0, new ItemStack(Items.LEATHER)));
        HideDrops.onLivingDrops(new LivingDropsEvent(zombie, level.damageSources().generic(), zombieDrops, true));
        h.assertTrue(zombieDrops.get(0).getItem().is(ModItems.BINDING_LEATHER.get()), "Other mobs' custom leather becomes Binding Leather");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void traitsResistTheirDamageTags(GameTestHelper h) {
        var damageTypes = h.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        h.assertTrue(is(damageTypes, DamageTypes.LAVA, ModTags.RESISTED_BY_HEATPROOF), "Heatproof resists fire damage");
        h.assertTrue(is(damageTypes, DamageTypes.FREEZE, ModTags.RESISTED_BY_INSULATING), "Insulating resists freezing");
        h.assertTrue(is(damageTypes, DamageTypes.DROWN, ModTags.RESISTED_BY_WATER_RESISTANT), "Water-Resistant resists drowning");
        h.assertTrue(!is(damageTypes, DamageTypes.FALL, ModTags.RESISTED_BY_HEATPROOF), "Falling is not heat");
        TraitRef heatproof = HideTraitLoader.get(ImmersiveTanning.id("heatproof"));
        h.assertTrue(TraitEffects.get(heatproof.effect()).damageMultiplier(h.getLevel().damageSources().lava(), heatproof) < 1F,
                "A heatproof piece reduces lava damage");
        TraitRef ironhide = HideTraitLoader.get(ImmersiveTanning.id("ironhide"));
        Object[] args = TraitEffects.get(ironhide.effect()).descriptionArgs(ironhide);
        h.assertTrue(args.length == 1 && "40".equals(args[0]), "Descriptions state the trait's own strength, got " + List.of(args));
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void lootFunctionsMakeLeatherworkAndTrophies(GameTestHelper h) {
        var server = h.getLevel().getServer();
        LootParams params = new LootParams.Builder(h.getLevel()).create(LootContextParamSets.EMPTY);
        List<ItemStack> boots = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ImmersiveTanning.id("test/village_boots"))).getRandomItems(params);
        LeatherworkData data = boots.isEmpty() ? null : LeatherworkData.get(boots.get(0)).orElse(null);
        h.assertTrue(data != null && data.finish() == Finish.HARNESS && data.integrity() == 80 && data.workmanship() >= 88
                && data.trait() != null && data.trait().id().equals(ImmersiveTanning.id("tough")), "set_leatherwork writes the piece");
        List<ItemStack> hides = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ImmersiveTanning.id("test/trophy_hide"))).getRandomItems(params);
        HideData hide = hides.isEmpty() ? null : HideData.of(hides.get(0), HideSize.LARGE);
        h.assertTrue(hides.size() == 1 && hides.get(0).getCount() == 2 && hide.trait() != null
                && hide.trait().id().equals(ImmersiveTanning.id("insulating")), "set_hide_trait makes trophy hides");
        h.assertTrue(ItemStack.isSameItemSameComponents(hides.get(0), ModItems.rawHide(HideSize.LARGE).create(hide.trait())),
                "Trophy hides from loot stack with dropped ones");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void leatherworkersTradeTheCraft(GameTestHelper h) {
        Villager villager = EntityType.VILLAGER.create(h.getLevel());
        var trades = VillagerTrades.TRADES.get(VillagerProfession.LEATHERWORKER);
        h.assertTrue(offers(trades.get(1), villager, h).stream().anyMatch(o -> o.getResult().is(ModItems.TANNERS_KNIFE.get())),
                "Novice leatherworkers sell the Tanner's Knife");
        h.assertTrue(offers(trades.get(1), villager, h).stream().anyMatch(o -> o.getBaseCostA().is(ModItems.rawHide(HideSize.MEDIUM))),
                "Leatherworkers buy hides");
        List<MerchantOffer> journeyman = offers(trades.get(3), villager, h);
        h.assertTrue(journeyman.stream().anyMatch(o -> o.getResult().is(Items.LEATHER_BOOTS) && LeatherworkData.has(o.getResult())),
                "Journeymen sell village leatherwork");
        h.assertTrue(offers(trades.get(5), villager, h).stream().filter(o -> o.getResult().is(Items.SADDLE) || o.getResult().is(Items.LEATHER_BOOTS)
                || o.getResult().is(Items.LEATHER_HELMET)).allMatch(o -> LeatherworkData.has(o.getResult())), "Master offers are leatherwork too");

        // SE-023: wrapping an upstream leatherworker offer must preserve specialPriceDiff.
        Int2ObjectOpenHashMap<List<VillagerTrades.ItemListing>> synthetic = new Int2ObjectOpenHashMap<>();
        for (int tier = 1; tier <= 5; tier++) synthetic.put(tier, new ArrayList<>());
        synthetic.get(3).add((trader, random) -> {
            MerchantOffer base = new MerchantOffer(new ItemCost(Items.EMERALD, 6), new ItemStack(Items.LEATHER_BOOTS), 3, 10, 0.2F);
            base.setSpecialPriceDiff(-3);
            return base;
        });
        TanningVillagerTrades.onVillagerTrades(new VillagerTradesEvent(synthetic, VillagerProfession.LEATHERWORKER, h.getLevel().registryAccess()));
        MerchantOffer wrapped = synthetic.get(3).get(0).getOffer(villager, h.getLevel().getRandom());
        h.assertTrue(wrapped != null && LeatherworkData.has(wrapped.getResult()), "Wrapped leatherworker offer becomes village leatherwork");
        h.assertTrue(wrapped.getSpecialPriceDiff() == -3, "Wrapped leatherworker offer preserves specialPriceDiff, got " + wrapped.getSpecialPriceDiff());
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void mixedTagsAreNotEquipment(GameTestHelper h) {
        Ingredient leather = Ingredient.of(Items.LEATHER);
        Ingredient arrows = Ingredient.of(Items.ARROW, Items.BOW);
        NonNullList<Ingredient> quiver = NonNullList.of(Ingredient.EMPTY, leather, leather, arrows, leather);
        var recipe = new ShapedRecipe("", CraftingBookCategory.EQUIPMENT, new ShapedRecipePattern(2, 2, quiver, java.util.Optional.empty()),
                new ItemStack(Items.LEATHER_BOOTS));
        List<String> notes = new ArrayList<>();
        h.assertTrue(TanningData.detect(ImmersiveTanning.id("test/quiver"), recipe, new ItemStack(Items.LEATHER_BOOTS), notes) != null,
                "An ingredient that merely includes a damageable item is an auxiliary, got " + notes);
        NonNullList<Ingredient> upgrade = NonNullList.of(Ingredient.EMPTY, leather, Ingredient.of(Items.IRON_BOOTS));
        var upgradeRecipe = new ShapedRecipe("", CraftingBookCategory.EQUIPMENT, new ShapedRecipePattern(2, 1, upgrade, java.util.Optional.empty()),
                new ItemStack(Items.LEATHER_BOOTS));
        h.assertTrue(TanningData.detect(ImmersiveTanning.id("test/upgrade"), upgradeRecipe, new ItemStack(Items.LEATHER_BOOTS), notes) == null, "A piece of gear as an ingredient is an upgrade");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void progressionHooks(GameTestHelper h) {
        h.assertTrue(BenchStationLogic.benchExperience(new LeatherworkData(Finish.SUPPLE, 50, 50, null, null)) == 4, "Standard work gives the base experience");
        h.assertTrue(BenchStationLogic.benchExperience(new LeatherworkData(Finish.SUPPLE, 100, 100, null, null)) == 6, "Masterwork gives half again");
        h.assertTrue(BenchStationLogic.benchExperience(new LeatherworkData(Finish.SUPPLE, 0, 0, null, null)) == 2, "Crude work gives half");
        h.assertTrue(EquipmentSeams.classify(new ItemStack(Items.CARROT_ON_A_STICK)).equals(ImmersiveTanning.id("saddle")),
                "An item tag picks the seam");
        h.assertTrue(new ItemStack(ModItems.TANNERS_KNIFE.get()).is(net.minecraft.tags.ItemTags.create(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "skinning_knives"))),
                "The Tanner's Knife is a skinning knife");
        h.succeed();
    }

    private static boolean is(net.minecraft.core.Registry<DamageType> registry, ResourceKey<DamageType> key, net.minecraft.tags.TagKey<DamageType> tag) {
        return registry.getHolderOrThrow(key).is(tag);
    }

    private static List<MerchantOffer> offers(VillagerTrades.ItemListing[] listings, Villager villager, GameTestHelper h) {
        List<MerchantOffer> out = new ArrayList<>();
        for (VillagerTrades.ItemListing listing : listings) {
            MerchantOffer offer = listing.getOffer(villager, h.getLevel().getRandom());
            if (offer != null) out.add(offer);
        }
        return out;
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void mobCargoAndEquipmentAreProtectedOnDeath(GameTestHelper h) {
        FakePlayer player = TestSupport.player(h);
        Donkey donkey = h.spawn(EntityType.DONKEY, TestSupport.STATION.above());
        donkey.setTamed(true);
        donkey.getSlot(499).set(new ItemStack(Items.CHEST));
        ItemStack packLeather = new ItemStack(Items.LEATHER, 2);
        packLeather.set(DataComponents.CUSTOM_NAME, Component.literal("Pack Leather"));
        ItemStack carriedHide = new ItemStack(ModItems.rawHide(HideSize.SMALL), 1);
        donkey.getSlot(500).set(packLeather.copy());
        donkey.getSlot(501).set(carriedHide.copy());

        Zombie zombie = h.spawn(EntityType.ZOMBIE, TestSupport.STATION.east(2).above());
        ItemStack heldLeather = new ItemStack(Items.LEATHER, 1);
        heldLeather.set(DataComponents.CUSTOM_NAME, Component.literal("Worn Leather"));
        zombie.setItemSlot(EquipmentSlot.MAINHAND, heldLeather.copy());
        zombie.setDropChance(EquipmentSlot.MAINHAND, 1.0F);

        donkey.hurt(h.getLevel().damageSources().playerAttack(player), 1000F);
        zombie.hurt(h.getLevel().damageSources().playerAttack(player), 1000F);

        h.runAfterDelay(2, () -> {
            List<ItemEntity> drops = h.getEntities(EntityType.ITEM, TestSupport.STATION, 5);
            boolean keptPackLeather = drops.stream().anyMatch(e -> e.getItem().is(Items.LEATHER)
                    && e.getItem().getCount() == 2 && "Pack Leather".equals(e.getItem().getHoverName().getString()));
            boolean keptCarriedHide = drops.stream().anyMatch(e -> e.getItem().is(ModItems.rawHide(HideSize.SMALL)));
            boolean droppedOwnHide = drops.stream().anyMatch(e -> e.getItem().is(ModItems.rawHide(HideSize.LARGE)));
            boolean keptHeldLeather = drops.stream().anyMatch(e -> e.getItem().is(Items.LEATHER)
                    && "Worn Leather".equals(e.getItem().getHoverName().getString()));
            h.assertTrue(keptPackLeather, "Donkey's chested vanilla leather is preserved untouched, got " + drops.stream().map(ItemEntity::getItem).toList());
            h.assertTrue(keptCarriedHide && droppedOwnHide, "Donkey keeps its carried small hide AND drops its own biological large hide");
            h.assertTrue(keptHeldLeather, "Zombie's held vanilla leather is preserved untouched");
            drops.forEach(ItemEntity::discard);
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void lsoThermalBonusFollowsTraitWorkmanshipAndConfig(GameTestHelper h) {
        ItemStack boots = new ItemStack(Items.LEATHER_BOOTS);
        TraitRef insulating = HideTraitLoader.get(ImmersiveTanning.id("insulating"));
        TraitRef heatproof = HideTraitLoader.get(ImmersiveTanning.id("heatproof"));
        TraitRef water = HideTraitLoader.get(ImmersiveTanning.id("water_resistant"));
        boolean origEnabled = ServerConfig.LSO_ENABLED.get();
        boolean origScaled = ServerConfig.LSO_SCALE_WITH_WORKMANSHIP.get();
        try {
            ServerConfig.LSO_ENABLED.set(true);
            ServerConfig.LSO_SCALE_WITH_WORKMANSHIP.set(true);
            LeatherworkData insHigh = new LeatherworkData(Finish.HARNESS, 90, 100, insulating, "Tester");
            LeatherworkData insLow = new LeatherworkData(Finish.HARNESS, 20, 10, insulating, "Tester");
            double coldHigh = LeatherworkEffects.thermalResistanceBonus(boots, insHigh, TraitEffects.INSULATING);
            double coldLow = LeatherworkEffects.thermalResistanceBonus(boots, insLow, TraitEffects.INSULATING);
            h.assertTrue(coldHigh > coldLow && coldLow > 0.0, "Insulating cold bonus scales with workmanship: " + coldHigh + " vs " + coldLow);
            h.assertTrue(LeatherworkEffects.thermalResistanceBonus(boots, insHigh, TraitEffects.HEATPROOF) == 0.0, "Insulating grants no heat resistance");

            LeatherworkData heatData = new LeatherworkData(Finish.HARDENED, 80, 90, heatproof, "Tester");
            h.assertTrue(LeatherworkEffects.thermalResistanceBonus(boots, heatData, TraitEffects.HEATPROOF) > 0.0
                    && LeatherworkEffects.thermalResistanceBonus(boots, heatData, TraitEffects.INSULATING) == 0.0, "Heatproof grants heat resistance only");

            LeatherworkData waterData = new LeatherworkData(Finish.SUPPLE, 80, 90, water, "Tester");
            h.assertTrue(LeatherworkEffects.thermalResistanceBonus(boots, waterData, TraitEffects.INSULATING) == 0.0
                    && LeatherworkEffects.thermalResistanceBonus(boots, waterData, TraitEffects.HEATPROOF) == 0.0, "Water-Resistant grants no thermal attribute");

            ServerConfig.LSO_SCALE_WITH_WORKMANSHIP.set(false);
            double flatHigh = LeatherworkEffects.thermalResistanceBonus(boots, insHigh, TraitEffects.INSULATING);
            double flatLow = LeatherworkEffects.thermalResistanceBonus(boots, insLow, TraitEffects.INSULATING);
            h.assertTrue(Math.abs(flatHigh - flatLow) < 1.0E-6, "Flat thermal bonus ignores workmanship when scaling is disabled");

            ServerConfig.LSO_ENABLED.set(false);
            h.assertTrue(LeatherworkEffects.thermalResistanceBonus(boots, insHigh, TraitEffects.INSULATING) == 0.0, "Disabling LSO compat zeros thermal bonuses");
        } finally {
            ServerConfig.LSO_ENABLED.set(origEnabled);
            ServerConfig.LSO_SCALE_WITH_WORKMANSHIP.set(origScaled);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void saddleInteractPreservesLeatherworkData(GameTestHelper h) {
        Horse horse = h.spawn(EntityType.HORSE, TestSupport.STATION.above());
        horse.setTamed(true);
        FakePlayer player = TestSupport.player(h);
        ItemStack saddle = new ItemStack(Items.SADDLE);
        new LeatherworkData(Finish.HARNESS, 92, 95, HideTraitLoader.get(ImmersiveTanning.id("tough")), "Saddler").apply(saddle);
        player.setItemInHand(InteractionHand.MAIN_HAND, saddle);
        player.interactOn(horse, InteractionHand.MAIN_HAND);
        ItemStack equipped = horse.getSlot(400).get();
        LeatherworkData data = LeatherworkData.get(equipped).orElse(null);
        h.assertTrue(horse.isSaddled() && equipped.is(Items.SADDLE) && data != null
                && data.finish() == Finish.HARNESS && data.integrity() == 92 && data.workmanship() == 95
                && data.trait() != null && data.trait().id().equals(ImmersiveTanning.id("tough")),
                "Right-clicking a tamed horse with a crafted saddle preserves its LeatherworkData");
        horse.discard();
        h.succeed();
    }

    private CompatGameTests() {}
}
