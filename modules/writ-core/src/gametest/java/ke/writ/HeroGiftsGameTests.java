package ke.writ;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class HeroGiftsGameTests {
    // Frozen 1.3.1 whitelist, independent of the new data files.
    private static final java.util.Set<String> GIFT_TABLES = java.util.Set.of(
        "minecraft:gameplay/hero_of_the_village/armorer_gift",
        "minecraft:gameplay/hero_of_the_village/butcher_gift",
        "minecraft:gameplay/hero_of_the_village/cartographer_gift",
        "minecraft:gameplay/hero_of_the_village/cleric_gift",
        "minecraft:gameplay/hero_of_the_village/farmer_gift",
        "minecraft:gameplay/hero_of_the_village/fisherman_gift",
        "minecraft:gameplay/hero_of_the_village/fletcher_gift",
        "minecraft:gameplay/hero_of_the_village/leatherworker_gift",
        "minecraft:gameplay/hero_of_the_village/librarian_gift",
        "minecraft:gameplay/hero_of_the_village/mason_gift",
        "minecraft:gameplay/hero_of_the_village/shepherd_gift",
        "minecraft:gameplay/hero_of_the_village/toolsmith_gift",
        "minecraft:gameplay/hero_of_the_village/weaponsmith_gift");
    private static final ResourceLocation FARMER_GIFT = new ResourceLocation("minecraft", "gameplay/hero_of_the_village/farmer_gift");

    // TestRestore reports failures from a future; propagate them on a GameTest tick instead.
    private static GameTestHelper reportingHelper(GameTestHelper helper) throws Exception {
        var field = GameTestHelper.class.getDeclaredField("testInfo");
        field.setAccessible(true);
        return new GameTestHelper((GameTestInfo) field.get(helper)) {
            @Override public void fail(String message) {
                helper.runAfterDelay(1, () -> helper.fail(message));
            }
        };
    }
    private record Config(ForgeConfigSpec.BooleanValue enabled, ForgeConfigSpec.IntValue random,
                          ForgeConfigSpec.IntValue chaos, boolean oldEnabled, int oldRandom, int oldChaos) {
        static Config capture() throws Exception {
            var enabled = (ForgeConfigSpec.BooleanValue) field("HERO_GIFTS_ENABLED");
            var random = (ForgeConfigSpec.IntValue) field("HERO_GIFTS_RANDOM");
            var chaos = (ForgeConfigSpec.IntValue) field("HERO_GIFTS_CHAOS");
            return new Config(enabled, random, chaos, enabled.get(), random.get(), chaos.get());
        }
        private static Object field(String name) throws Exception {
            var field = Writ.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        }
        void set(boolean e, int r, int c) {
            enabled.set(e); random.set(r); chaos.set(c);
            Writ.refreshHeroGiftParameters();
        }
        void restore() { set(oldEnabled, oldRandom, oldChaos); }
    }
    private static Villager farmer(GameTestHelper h) {
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FARMER));
        return villager;
    }
    private static List<ItemStack> generate(GameTestHelper h, ResourceLocation id, Entity entity) {
        var params = new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, entity.position())
                .withParameter(LootContextParams.THIS_ENTITY, entity).create(LootContextParamSets.GIFT);
        return h.getLevel().getServer().getLootData().getLootTable(id).getRandomItems(params);
    }
    private static void original(GameTestHelper h, List<ItemStack> items, String description) {
        h.assertFalse(items.isEmpty(), description + " produced empty loot");
        h.assertTrue(items.stream().noneMatch(s -> s.is(Writ.NORMAL.get()) || s.is(Writ.RANDOM.get()) || s.is(Writ.CHAOS.get())), description + " produced a writ");
    }
    private static void replacement(GameTestHelper h, List<ItemStack> items, net.minecraft.world.item.Item item) {
        h.assertTrue(items.size() == 1 && items.get(0).is(item) && items.get(0).getCount() == 1 && items.get(0).getTag() == null, "wrong replacement: " + items);
    }

    @GameTest(template = "empty", batch = "isolated_heroGiftConfig")
    public static void heroGiftRealPathAndConfig(GameTestHelper h) throws Exception {
        var config = Config.capture();
        try {
            var villager = farmer(h);
            config.set(true, 100, 0);
            replacement(h, generate(h, FARMER_GIFT, villager), Writ.RANDOM.get());
            config.set(true, 0, 100);
            replacement(h, generate(h, FARMER_GIFT, villager), Writ.CHAOS.get());
            config.set(true, 0, 0);
            original(h, generate(h, FARMER_GIFT, villager), "zero rates");
            config.set(false, 100, 0);
            original(h, generate(h, FARMER_GIFT, villager), "disabled");
            config.set(true, 3, 98);
            h.assertFalse(Writ.heroGiftParameters().valid(), "over-100 config accepted");
            original(h, generate(h, FARMER_GIFT, villager), "invalid rates");
            config.set(true, 100, 0);
            original(h, generate(h, new ResourceLocation("minecraft", "gameplay/cat_morning_gift"), villager), "cat gift");
            var cow = h.spawn(EntityType.COW, new BlockPos(2, 1, 1));
            original(h, generate(h, FARMER_GIFT, cow), "cow");
            villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
            original(h, generate(h, FARMER_GIFT, villager), "profession mismatch");
            var chest = generate(h, new ResourceLocation("writ", "chests/test_white"), villager);
            h.assertTrue(chest.size() == 2 && chest.stream().allMatch(s -> s.is(Writ.NORMAL.get())), "chest loot changed: " + chest);
            // Commands can construct the same table/entity context without a player having Hero of the Village.
        } finally {
            config.restore();
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = "isolated_heroGiftRandomUnavailable")
    public static void heroGiftRandomUnavailable(GameTestHelper h) {
        h.runAfterDelay(20, () -> {
            try { randomUnavailable(h); } catch (Exception e) { h.fail("random setup failed: " + e); }
        });
    }
    private static void randomUnavailable(GameTestHelper h) throws Exception {
        var reporter = reportingHelper(h);
        var config = Config.capture();
        var server = h.getLevel().getServer();
        var base = server.getWorldPath(LevelResource.ROOT).resolve("datapacks/baseline-tests/data");
        var originals = new LinkedHashMap<Path, byte[]>();
        TestRestore.Action restore = () -> {
            try { for (var entry : originals.entrySet()) {
                if (entry.getValue() == null) Files.deleteIfExists(entry.getKey()); else Files.write(entry.getKey(), entry.getValue());
            }} finally { config.restore(); }
        };
        TestRestore.Action verify = () -> {
            h.assertTrue(Presets.hasAnyUsableRandomCandidate(Presets.INSTANCE.currentSnapshot()), "random candidates not restored");
            h.assertTrue(Writ.heroGiftParameters().equals(new Writ.HeroGiftParams(config.oldEnabled(), config.oldRandom(), config.oldChaos(), config.oldRandom() + config.oldChaos() <= 100)), "config not restored");
        };
        try {
            var snapshot = Presets.INSTANCE.currentSnapshot();
            for (var pool : snapshot.pools().values()) {
                if (!pool.kind().equals("rarity")) continue;
                var poolId = new ResourceLocation(pool.id());
                var path = base.resolve(poolId.getNamespace()).resolve("writs/loot/pools").resolve(poolId.getPath() + ".json");
                originals.put(path, Files.exists(path) ? Files.readAllBytes(path) : null);
                Files.createDirectories(path.getParent());
                var json = new com.google.gson.JsonObject();
                json.addProperty("weight", pool.weight()); json.addProperty("kind", "rarity");
                json.addProperty("label", pool.label()); json.addProperty("disabled", true);
                if (pool.translationKey() != null) json.addProperty("translation_key", pool.translationKey());
                Files.writeString(path, json.toString());
            }
            config.set(true, 100, 0);
            server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((unused, failure) -> {
              try { server.execute(() -> {
                try {
                    if (failure != null) throw new IllegalStateException("empty random pool reload", failure);
                    var current = Presets.INSTANCE.currentSnapshot();
                    h.assertTrue(Presets.randomCandidates(current, new ResourceLocation("minecraft", "farmer")).isEmpty(), "farmer candidates still available");
                    h.assertFalse(Presets.hasAnyUsableRandomCandidate(current), "random candidates still available");
                    original(h, generate(h, FARMER_GIFT, farmer(h)), "unavailable random pool");
                    TestRestore.finish(reporter, restore, verify, null);
                } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
              }); } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
            });
        } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = "isolated_heroGiftChaosUnavailable")
    public static void heroGiftChaosUnavailable(GameTestHelper h) {
        h.runAfterDelay(20, () -> {
            try { chaosUnavailable(h); } catch (Exception e) { h.fail("chaos setup failed: " + e); }
        });
    }
    private static void chaosUnavailable(GameTestHelper h) throws Exception {
        var reporter = reportingHelper(h);
        var config = Config.capture();
        var server = h.getLevel().getServer();
        var path = server.getWorldPath(LevelResource.ROOT).resolve("datapacks/baseline-tests/data/writ/writs/chaos/config.json");
        byte[] original = Files.readAllBytes(path);
        TestRestore.Action restore = () -> { try { Files.write(path, original); } finally { config.restore(); } };
        TestRestore.Action verify = () -> {
            var chaos = Presets.INSTANCE.currentSnapshot().chaos();
            h.assertTrue(chaos.size() > 0 && chaos.resultSize() > 0, "chaos pools not restored");
        };
        try {
            Files.writeString(path, "{\"payment_allow\":[],\"result_allow\":[\"minecraft:iron_ingot\"]}");
            config.set(true, 0, 100);
            server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((unused, failure) -> {
              try { server.execute(() -> {
                try {
                    if (failure != null) throw new IllegalStateException("empty chaos pool reload", failure);
                    var paymentEmpty = Presets.INSTANCE.currentSnapshot().chaos();
                    h.assertTrue(paymentEmpty.size() == 0 && paymentEmpty.resultSize() > 0, "expected empty payment pool and nonempty result pool");
                    original(h, generate(h, FARMER_GIFT, farmer(h)), "unavailable chaos payment pool");
                    Files.writeString(path, "{\"payment_allow\":[\"minecraft:iron_ingot\"],\"result_allow\":[]}");
                    server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((ignored, resultFailure) -> {
                      try { server.execute(() -> {
                        try {
                            if (resultFailure != null) throw new IllegalStateException("empty chaos result pool reload", resultFailure);
                            var resultEmpty = Presets.INSTANCE.currentSnapshot().chaos();
                            h.assertTrue(resultEmpty.size() > 0 && resultEmpty.resultSize() == 0, "expected nonempty payment pool and empty result pool");
                            original(h, generate(h, FARMER_GIFT, farmer(h)), "unavailable chaos result pool");
                            TestRestore.finish(reporter, restore, verify, null);
                        } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
                      }); } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
                    });
                } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
              }); } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
            });
        } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
    }
    @GameTest(template = "empty")
    public static void heroGiftModifierRegistered(GameTestHelper h) {
        h.assertTrue(ForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS.get().containsKey(new ResourceLocation("writ", "hero_gifts")), "hero gifts codec not registered");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void globalModifierResourceIncludesHeroGifts(GameTestHelper h) throws Exception {
        try (var stream = Writ.class.getResourceAsStream("/data/forge/loot_modifiers/global_loot_modifiers.json")) {
            h.assertTrue(stream != null, "global modifier resource missing");
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            h.assertFalse(json.get("replace").getAsBoolean(), "modifier list must not replace others");
            var entries = json.getAsJsonArray("entries");
            boolean chest = false, hero = false;
            for (var entry : entries) {
                chest |= entry.getAsString().equals("writ:chest_loot");
                hero |= entry.getAsString().equals("writ:hero_gifts");
            }
            h.assertTrue(chest && hero, "expected both global loot modifiers");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void heroGiftTableWhitelist(GameTestHelper h) {
        verifyDefaults(h, Presets.INSTANCE.currentSnapshot());
        h.succeed();
    }

    static void verifyDefaults(GameTestHelper h, Presets.Snapshot snapshot) {
        var gifts = snapshot.gifts();
        h.assertTrue(gifts.mappings().size() == 13 && gifts.errors().isEmpty(), "expected 13 hero gift mappings " + gifts);
        for (String table : GIFT_TABLES) {
            String name = table.substring(table.lastIndexOf('/') + 1, table.length() - "_gift".length());
            var mapping = gifts.mappings().get(ResourceLocation.parse("minecraft:" + name));
            h.assertTrue(mapping != null && mapping.enabled() && mapping.tables().equals(List.of(table))
                    && mapping.random() == null && mapping.chaos() == null, "changed 1.3.1 gift " + table);
        }
    }

    @GameTest(template = "empty", batch = "isolated_vanillaHeroThrow")
    public static void vanillaHeroThrow(GameTestHelper h) throws Exception {
        var config = Config.capture();
        try {
            config.set(true, 100, 0);
            var v = farmer(h);
            var hero = h.makeMockSurvivalPlayer();
            hero.setPos(v.getX() + 1, v.getY(), v.getZ());
            hero.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.HERO_OF_THE_VILLAGE, 600));
            v.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.NEAREST_VISIBLE_PLAYER, hero);
            class Gift extends net.minecraft.world.entity.ai.behavior.GiveGiftToHero {
                Gift() { super(100); }
                void runGift() {
                    long now = h.getLevel().getGameTime();
                    start(h.getLevel(), v, now);
                    tick(h.getLevel(), v, now + 21);
                    stop(h.getLevel(), v, now + 22);
                }
            }
            var area = v.getBoundingBox().inflate(3);
            var type = net.minecraft.world.entity.item.ItemEntity.class;
            var before = h.getLevel().getEntitiesOfClass(type, area);
            new Gift().runGift();
            var thrown = h.getLevel().getEntitiesOfClass(type, area).stream().filter(e -> !before.contains(e)).toList();
            replacement(h, thrown.stream().map(e -> e.getItem()).toList(), Writ.RANDOM.get());
            thrown.forEach(Entity::discard);
        } finally { config.restore(); }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = "isolated_giftMappings")
    public static void reloadGiftOverrides(GameTestHelper h) throws Exception {
        var config = Config.capture();
        var reporter = reportingHelper(h);
        var server = h.getLevel().getServer();
        var base = server.getWorldPath(LevelResource.ROOT).resolve("datapacks/baseline-tests/data/minecraft/writs/hero_gifts");
        var files = new java.util.ArrayList<Path>();
        TestRestore.Action restore = () -> {
            try { for (var path : files) Files.deleteIfExists(path); }
            finally { config.restore(); }
        };
        TestRestore.Action verify = () -> verifyDefaults(h, Presets.INSTANCE.currentSnapshot());
        try {
            Files.createDirectories(base);
            config.set(true, 8, 2);
            // Changing the config object alone must not change running settings at /reload.
            config.chaos().set(90);
            String tables = "'loot_tables':['" + FARMER_GIFT + "','minecraft:gameplay/cat_morning_gift']";
            var overrides = java.util.Map.of(
                    "farmer", "{" + tables + ",'enabled':true,'random_percent':100,'chaos_percent':0}",
                    "librarian", "{'loot_table':'" + FARMER_GIFT + "','chaos_percent':100,'random_percent':0}",
                    "cleric", "{'enabled':false}",
                    "mason", "{'random_percent':1}",
                    "fisherman", "{" + tables + ",'random_percent':99}",
                    "toolsmith", "{" + tables + ",'random_percent':60}",
                    "butcher", "{'loot_table':'probe:missing'}");
            var foreign = base.getParent().getParent().getParent().resolve("writ/writs/hero_gifts/farmer.json");
            Files.createDirectories(foreign.getParent());
            Files.writeString(foreign, overrides.get("librarian").replace((char) 39, '"'), java.nio.file.StandardOpenOption.CREATE_NEW);
            files.add(foreign);
            for (var entry : overrides.entrySet()) {
                var path = base.resolve(entry.getKey() + ".json");
                Files.writeString(path, entry.getValue().replace((char) 39, '"'), java.nio.file.StandardOpenOption.CREATE_NEW);
                files.add(path);
            }
            server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((unused, failure) -> server.execute(() -> {
                try {
                    if (failure != null) throw new IllegalStateException(failure);
                    var gifts = Presets.INSTANCE.currentSnapshot().gifts();
                    h.assertTrue(Writ.heroGiftParameters().chaosPercent() == 2, "reload refreshed startup config");
                    h.assertTrue(gifts.errors().size() == 3
                            && gifts.errors().get(ResourceLocation.parse("minecraft:fisherman")).contains("101")
                            && gifts.errors().get(ResourceLocation.parse("minecraft:mason")).contains("copy")
                            && gifts.errors().get(ResourceLocation.parse("minecraft:butcher")).contains("missing"),
                            "wrong isolated errors " + gifts.errors());
                    var v = farmer(h);
                    replacement(h, generate(h, FARMER_GIFT, v), Writ.RANDOM.get());
                    replacement(h, generate(h, ResourceLocation.parse("minecraft:gameplay/cat_morning_gift"), v), Writ.RANDOM.get());
                    config.set(false, 8, 2);
                    original(h, generate(h, FARMER_GIFT, v), "local enabled bypassed global switch");
                    config.set(true, 99, 2);
                    original(h, generate(h, FARMER_GIFT, v), "local rates bypassed invalid global");
                    config.set(true, 8, 2);
                    var foreignFarmer = ForgeRegistries.VILLAGER_PROFESSIONS.getValue(GiftProfessionFixture.ID);
                    h.assertTrue(foreignFarmer != null && foreignFarmer != VillagerProfession.FARMER, "fixture not registered");
                    v.setVillagerData(v.getVillagerData().setProfession(foreignFarmer));
                    replacement(h, generate(h, FARMER_GIFT, v), Writ.CHAOS.get());
                    v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
                    replacement(h, generate(h, FARMER_GIFT, v), Writ.CHAOS.get());
                    original(h, generate(h, ResourceLocation.parse("minecraft:gameplay/hero_of_the_village/librarian_gift"), v), "implicit fallback");
                    v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.FISHERMAN));
                    original(h, generate(h, FARMER_GIFT, v), "inherited sum exceeded 100");
                    config.set(true, 100, 0);
                    v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.CLERIC));
                    original(h, generate(h, ResourceLocation.parse("minecraft:gameplay/hero_of_the_village/cleric_gift"), v), "disabled mapping");
                    TestRestore.finish(reporter, restore, verify, null);
                } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
            }));
        } catch (Throwable e) { TestRestore.finish(reporter, restore, verify, e); }
    }

    @GameTest(template = "empty")
    public static void giftLayersAndWholeReplacement(GameTestHelper h) throws Exception {
        try (var packs = new LifecycleGameTests.Packs()) {
            String file = "minecraft/writs/hero_gifts/farmer";
            String low = "{'loot_table':'probe:first','random_percent':100,'chaos_percent':0}";
            String skip = "{'conditions':[{'type':'forge:mod_loaded','modid':'absent_probe'}],'loot_table':'missing:gift'}";
            String preset = ResourceLayerGameTests.trade(8).replaceFirst("[{]", "{'allowed_professions':['minecraft:librarian'],");
            var id = ResourceLocation.parse("minecraft:farmer");
            packs.file(0, "probe/loot_tables/first", "{}");
            packs.file(0, file, low);
            packs.file(1, file, skip);
            packs.file(1, "unknown/writs/hero_gifts/absent", skip);
            for (String name : List.of("none", "nitwit", "unknown")) packs.file(0, "minecraft/writs/hero_gifts/" + name, low);
            var s = packs.load(preset, preset);
            var mapping = s.gifts().mappings().get(id);
            h.assertTrue(mapping != null && mapping.tables().equals(List.of("probe:first"))
                    && s.gifts().skipped().contains(ResourceLocation.parse("unknown:absent"))
                    && s.gifts().errors().size() == 3, "condition or profession validation " + s.gifts());
            h.assertTrue(Presets.randomCandidates(s, id).isEmpty() && Presets.hasAnyUsableRandomCandidate(s),
                    "expected librarian-only random pool");
            var original = it.unimi.dsi.fastutil.objects.ObjectArrayList.of(new ItemStack(net.minecraft.world.item.Items.APPLE, 3),
                    new ItemStack(net.minecraft.world.item.Items.BREAD, 4));
            var global = new Writ.HeroGiftParams(true, 8, 2, true);
            var rng = net.minecraft.util.RandomSource.create(7);
            var reference = net.minecraft.util.RandomSource.create(7);
            var empty = new it.unimi.dsi.fastutil.objects.ObjectArrayList<ItemStack>();
            h.assertTrue(HeroGifts.replace(empty, s, mapping, global, rng) == empty, "empty gift replaced");
            replacement(h, HeroGifts.replace(original, s, mapping, global, rng), Writ.RANDOM.get());
            reference.nextInt(100);
            h.assertTrue(rng.nextLong() == reference.nextLong() && original.size() == 2 && original.get(1).getCount() == 4,
                    "integer roll count or input changed");
            packs.file(1, file, "{'loot_table':'probe:first','chaos_percent':0.5}");
            s = packs.load(preset, preset);
            mapping = s.gifts().mappings().get(id);
            h.assertTrue(mapping.random() == null && mapping.resolve(global).total().doubleValue() == 8.5,
                    "probability leaked from lower layer");
            HeroGifts.replace(original, s, mapping, global, rng);
            reference.nextDouble();
            h.assertTrue(rng.nextLong() == reference.nextLong(), "fractional roll count changed");
            for (String bad : List.of("{'enabled':true}", "{'conditions':[{'type':'probe:missing'}]}", "{")) {
                packs.file(1, file, bad);
                s = packs.load(preset, preset);
                h.assertTrue(!s.gifts().mappings().containsKey(id) && s.gifts().errors().containsKey(id),
                        "broken override revived previous or lower mapping");
            }
            packs.file(1, file, "{'enabled':false}");
            h.assertFalse(packs.load(preset, preset).gifts().mappings().get(id).enabled(), "disable ignored");
            h.assertTrue(packs.load(preset).gifts().mappings().get(id).enabled(), "removed override persisted");
        }
        h.succeed();
    }
}
