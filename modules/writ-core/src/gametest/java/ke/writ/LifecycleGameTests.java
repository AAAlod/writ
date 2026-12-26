package ke.writ;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.*;
import static ke.writ.ResourceLayerGameTests.trade;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class LifecycleGameTests {
    private static final ResourceLocation ID = ResourceLocation.parse("probe:sample");
    private static final String OFF = "{'enabled':false}";
    private static final String ON = "{'enabled':true}";
    private static final String BAN = "{'hard_disabled':true}";
    private static final String RELEASE = "{'hard_disabled':false}";
    private static final String NO_RANDOM = "{'random_writ':false}";
    private static final String SKIP = "'conditions':[{'type':'forge:mod_loaded','modid':'missing_probe'}]";
    private static final String POOL = "{'kind':'rarity','weight':1,'label':'N'}";

    static final class Packs implements AutoCloseable {
        final Presets presets = new Presets();
        final ResourceLayerGameTests.Fixture fixture;
        Packs() throws IOException {
            fixture = new ResourceLayerGameTests.Fixture(Files.createTempDirectory(Path.of("."), "writ-life-"));
            file(0, "writ/writs/loot/pools/n", POOL);
        }

        void file(int index, String path, String json) throws IOException {
            var file = fixture.root().resolve("p" + index + "/data/" + path + ".json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, json.replace((char) 39, '"'));
        }

        Presets.Snapshot load(String... layers) throws IOException {
            String[] names = new String[layers.length];
            for (int i = 0; i < layers.length; i++) {
                names[i] = "p" + i;
                fixture.folder(names[i], layers[i].replace((char) 39, '"'));
            }
            try (var manager = fixture.open(names)) {
                ReloadBaselineGameTests.load(presets, manager);
                return presets.currentSnapshot();
            }
        }

        public void close() throws IOException {
            try (var files = Files.walk(fixture.root())) {
                for (var file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
    }

    @GameTest(template = "empty")
    public static void documentedExamples(GameTestHelper h) throws IOException {
        var folder = Path.of("../examples");
        String path = "data/example/writs/presets/";
        var bread = ResourceLocation.parse("example:bread");
        try (var f = new Packs()) {
            f.file(0, "writ/writs/loot/pools/r", POOL);
            for (String name : java.util.List.of("apple", "bread"))
                f.file(0, "example/writs/presets/" + name,
                        Files.readString(folder.resolve("writ-basics/" + path + name + ".json")));
            var base = f.load(trade(8));
            var manual = base.presets().get(ResourceLocation.parse("example:apple"));
            var offer = base.presets().get(bread);
            h.assertTrue(manual.weight() == 0 && manual.maxUses() == 8 && manual.xp() == 1
                    && manual.multiplier() == 0.05F, "minimal preset defaults");
            var pie = offer.variants().get(0);
            h.assertTrue(base.canDistribute(bread) && offer.weight() == 1 && offer.xp() == 2
                    && pie.xp() == 3 && pie.maxUses() == 6 && pie.result().getCount() == 1, "full example");
            f.file(1, "example/writs/presets/bread", Files.readString(folder.resolve("writ-pause/" + path + "bread.json")));
            var paused = f.load(trade(8), OFF);
            h.assertTrue(!paused.canDistribute(bread) && paused.failure(bread) == null, "pause example");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void independentFlags(GameTestHelper h) throws IOException {
        try (var f = new Packs()) {
            var villager = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
            var p = f.presets;
            var old = p.contractFor(f.load(trade(8)), ID.toString());
            var s = f.load(trade(8), trade(16), OFF);
            h.assertTrue(!s.canDistribute(ID) && s.candidates().isEmpty() && p.contractFor(s, ID.toString()).isEmpty()
                    && p.offer(old, villager).getBaseCostA().getCount() == 16, "soft disable lost current price");
            h.assertFalse(Presets.canIssueResult(s, old), "R4 distributed disabled product");
            h.assertTrue(Presets.canIssueResult(s, new ItemStack(Writ.NORMAL.get())), "blank writ blocked");
            f.load(trade(8), OFF);
            h.assertTrue(p.offer(old, villager).getBaseCostA().getCount() == 8, "removed definition retained");
            s = f.load(trade(8), OFF, NO_RANDOM, ON);
            h.assertTrue(s.canDistribute(ID) && s.candidates().size() == 1 && !Presets.hasAnyUsableRandomCandidate(s),
                    "ordinary enable reset random flag");
            s = f.load(trade(8), OFF, NO_RANDOM, trade(16));
            h.assertTrue(Presets.hasAnyUsableRandomCandidate(s), "full definition did not reset both flags");
            var before = old.copy();
            s = f.load(trade(8), BAN, trade(16), ON);
            h.assertTrue("preset_disabled".equals(p.resolveOffer(old, villager).failure()) && !s.canDistribute(ID)
                    && "preset_disabled".equals(p.switchVariant(old, false).failure())
                    && ItemStack.matches(old, before), "hard disable bypassed");
            s = f.load(trade(8), BAN, trade(16), RELEASE);
            h.assertTrue(s.canDistribute(ID) && p.offer(old, villager).getBaseCostA().getCount() == 16, "release failed");
            s = f.load(trade(8), OFF, BAN, RELEASE);
            h.assertTrue(!s.canDistribute(ID) && p.offer(old, villager) != null, "release erased ordinary disable");
            s = f.load(trade(8), BAN, "{" + SKIP + ",'hard_disabled':false}");
            h.assertTrue("preset_disabled".equals(s.failure(ID)), "skipped release removed ban");
            s = f.load(trade(8), "{", trade(16));
            h.assertTrue(s.invalidPresets().contains(ID) && s.layers().errors().get(0).contains("checking hard_disabled"),
                    "R1 ignored ambiguous layer");
            s = f.load(trade(8), "{", trade(16), RELEASE);
            h.assertTrue(s.canDistribute(ID), "R1 read past release");
            h.assertTrue(f.load("{'trade':42}", trade(16)).canDistribute(ID), "shadowed trade checked");
            h.assertTrue("preset_missing".equals(f.load(ON).failure(ID)), "state created basis");
            for (String bad : List.of("{}", "{'conditions':[]}", "{'enabled':true,'weight':2}",
                    "{'enabled':null}", "{'random_writ':0}", "{'hard_disabled':'false'}",
                    "{'conditions':[{'type':'absent:bad'}]}", "{'conditions':false}", "{'condition':[]}")) {
                h.assertTrue(f.load(trade(8), bad).invalidPresets().contains(ID), "fell through " + bad);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void participatingVariants(GameTestHelper h) throws IOException {
        try (var f = new Packs()) {
            var villager = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
            String optional = "{" + SKIP + ",'trade':{'weigth':1,'result':'absent:none'}}";
            h.assertTrue("preset_conditions".equals(f.load(optional).failure(ID)), "unmet treated as invalid");
            h.assertTrue(f.load(trade(8), optional).canDistribute(ID), "condition did not fall through");
            String base = "{'weight':1,'trade':{'cost_a':'minecraft:emerald','result':'minecraft:apple'},'variants':[";
            String option = "'id':'other','trade':{'result':'writ:random_writ'}";
            var s = f.load(base + "{" + option + "}]}", OFF);
            var held = new ItemStack(Writ.NORMAL.get());
            held.getOrCreateTag().putString("preset_id", ID.toString());
            h.assertTrue(Presets.selectVariant(s, s.presets().get(ID), held, "other"), "ordinary disable blocked reselect");
            h.assertTrue(f.presets.offer(held, villager).getResult().is(Writ.RANDOM.get()), "wrong selected product");
            s = f.load(base + "{" + option + "}]}");
            h.assertFalse(Presets.hasAnyUsableRandomCandidate(s), "writ variant entered random pool");
            s = f.load(base + "{" + SKIP + "," + option + ",'max_uses':-1}]}");
            h.assertTrue(Presets.hasAnyUsableRandomCandidate(s) && s.presets().get(ID).variants().isEmpty(),
                    "skipped option validated or excluded random");
            h.assertTrue("variant_invalid".equals(f.presets.resolveOffer(held, villager).failure())
                    && held.getTag().contains("selected_variant"), "silently substituted default");
            h.assertTrue(Presets.selectVariant(s, s.presets().get(ID), held, "") && f.presets.offer(held, villager) != null,
                    "sole default could not be selected");
            h.assertTrue(f.load(base + "{'conditions':[{'type':'missing:type'}]," + option + "}]}").invalidPresets().contains(ID),
                    "invalid variant condition ignored");
            h.assertTrue(f.load(base + "{'enabled':false,'villager_xp':-1," + option + "}]}").invalidPresets().contains(ID),
                    "disabled variant bypassed validation");
            // Construct a finished product in this isolated snapshot without relaxing reserved NBT keys.
            s = f.load("{'trade':{'cost_a':'minecraft:paper','result':'writ:trade_writ'}}");
            if (s.presets().containsKey(ID)) {
                var product = s.presets().get(ID).result();
                product.getOrCreateTag().putString("preset_id", "probe:missing");
                h.assertTrue("result_blocked".equals(f.presets.resolveOffer(held, villager).failure()), "R4 missing result");
                product.getTag().putString("preset_id", ID.toString());
                h.assertTrue(f.presets.offer(held, villager) != null, "R4 recursed");
            } else h.fail("missing normal writ");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void conditionalSources(GameTestHelper h) throws IOException {
        try (var f = new Packs()) {
            String table = "probe:chests/test";
            String boss = "minecraft:wither";
            String chestPath = "probe/writs/loot/sources/chest";
            String bossPath = "probe/writs/loot/bosses/boss";
            String poolPath = "probe/writs/loot/pools/rare";
            String only = "'contract_drop_chance':1,'pool_weights':{'probe:rare':4}";
            String skip = "{" + SKIP + "}";
            f.file(0, "probe/loot_tables/chests/test", "{}");
            f.file(0, chestPath, "{'loot_table':'" + table + "'," + only + "}");
            f.file(0, bossPath, "{'entity':'" + boss + "'," + only + "}");
            f.file(0, poolPath, skip);
            f.file(1, chestPath, skip);
            f.file(1, bossPath, skip);
            f.file(1, poolPath, skip);
            var s = f.load(trade(8), ON);
            var chest = s.sources().get(table);
            var source = s.bosses().get(boss);
            h.assertTrue(chest != null && source != null && chest.chance() == 1 && chest.overrides().isEmpty()
                    && !chest.inheritGlobalWeights() && !source.inheritGlobalWeights(), "all filtered restored globals");
            f.file(0, chestPath, "{'loot_table':'" + table + "'," + only.replace("4}", "4,'n':2}") + "}");
            s = f.load(trade(8), ON);
            h.assertTrue(s.sources().get(table).overrides().equals(Map.of("writ:n", 2)), "partial filtering lost weights");
            f.file(0, poolPath, POOL);
            s = f.load(trade(8), ON);
            h.assertTrue(s.pools().containsKey("probe:rare") && s.bosses().get(boss).overrides().get("probe:rare") == 4,
                    "lower pool not restored");
            f.file(1, poolPath, "{'conditions':[{'type':'probe:unknown'}]}");
            s = f.load(trade(8), ON);
            h.assertTrue(!s.pools().containsKey("probe:rare") && s.sources().isEmpty() && s.bosses().isEmpty(),
                    "invalid pool treated as skipped");
            f.file(0, poolPath, skip);
            f.file(1, poolPath, skip);
            f.file(0, chestPath, skip);
            var restricted = trade(8).replaceFirst("[{]", "{'sources':['probe:chest'],");
            s = f.load(restricted, ON);
            h.assertTrue(s.sources().isEmpty() && !Presets.hasAnyUsableRandomCandidate(s)
                    && s.presets().get(ID).sources().equals(Set.of("probe:chest")), "skipped source opened access");
            s = f.load(trade(8).replace("\"n\"", "\"probe:rare\""), ON);
            h.assertTrue(s.candidates().isEmpty() && s.canDistribute(ID), "skipped pool blocked manual use");
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "isolated_lifecycle_sign", timeoutTicks = 600)
    public static void signingAfterReload(GameTestHelper h) throws IOException {
        var server = h.getLevel().getServer();
        var folder = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("datapacks/baseline-tests/data/probe/writs/presets");
        Files.createDirectories(folder);
        var file = folder.resolve("lifecycle_sign.json");
        var id = ResourceLocation.parse("probe:lifecycle_sign");
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
        villager.setVillagerData(villager.getVillagerData().setProfession(net.minecraft.world.entity.npc.VillagerProfession.FARMER));
        villager.setVillagerXp(1);
        var player = h.makeMockSurvivalPlayer();
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var held = new ItemStack(Writ.NORMAL.get(), 2);
        held.getOrCreateTag().putString("preset_id", id.toString());
        player.setItemInHand(hand, held);
        var before = held.copy();
        var offers = villager.getOffers().createTag().copy();
        var data = villager.getPersistentData().copy();
        TestRestore.Action restore = () -> Files.deleteIfExists(file);
        TestRestore.Action verify = () -> h.assertFalse(Presets.INSTANCE.currentSnapshot().presets().containsKey(id),
                "lifecycle test preset not removed");
        Files.writeString(file, trade(8).replaceFirst("[{]", "{\"hard_disabled\":true,"), StandardOpenOption.CREATE_NEW);
        server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((ignored, error) -> server.execute(() -> {
            try {
                if (error != null) throw new IllegalStateException(error);
                h.assertTrue("preset_disabled".equals(Presets.INSTANCE.currentSnapshot().failure(id)), "ban not loaded");
                Writ.sign(player, villager, held, hand);
                h.assertTrue(ItemStack.matches(held, before) && villager.getOffers().createTag().equals(offers)
                        && data.equals(villager.getPersistentData()), "rejected signing mutated item, offers or counters");
                Files.writeString(file, trade(16).replaceFirst("[{]", "{\"enabled\":false,"));
                server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((unused, failure) -> server.execute(() -> {
                    try {
                        if (failure != null) throw new IllegalStateException(failure);
                        h.assertFalse(Presets.INSTANCE.currentSnapshot().canDistribute(id), "soft disable not loaded");
                        Writ.sign(player, villager, held, hand);
                        var list = villager.getOffers();
                        h.assertTrue(held.getCount() == 1 && list.get(list.size() - 1).getBaseCostA().getCount() == 16
                                && villager.getPersistentData().getCompound(Writ.ID).getInt("normalAppliedCount") == 1,
                                "old writ not signed at current price");
                        var saved = list.createTag().copy();
                        TestRestore.finish(h, restore, () -> {
                            verify.run();
                            h.assertTrue(saved.equals(villager.getOffers().createTag()), "removal changed signed offer");
                        }, null);
                    } catch (Throwable e) { TestRestore.finish(h, restore, verify, e); }
                }));
            } catch (Throwable e) { TestRestore.finish(h, restore, verify, e); }
        }));
    }
}
