package ke.writ;

import java.io.IOException;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraftforge.gametest.*;
import static ke.writ.ResourceLayerGameTests.trade;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class SourceCompositionGameTests {
    private static final String CHEST = "probe/writs/loot/sources/";
    private static final String BOSS = "probe/writs/loot/bosses/";
    private static final String TABLE = "'loot_table':'probe:t',";
    private static final String ENTITY = "'entity':'minecraft:pig',";
    private static final String SKIP = "{'conditions':[{'type':'forge:mod_loaded','modid':'missing_probe'}]}";
    private static final String EXTRA = "'mode':'independent','contract_drop_chance':1,'pool_weights':{'n':1}}";
    private static final String ADD = "'mode':'append','pool_weights':{'n':2}}";
    private static final String BASE = "'contract_drop_chance':0.5,'pool_weights':{'probe:skip':4}}";

    private static LifecycleGameTests.Packs fixture() throws IOException {
        var f = new LifecycleGameTests.Packs();
        f.file(0, "probe/loot_tables/t", "{}");
        f.file(0, "probe/loot_tables/u", "{}");
        f.file(0, "probe/writs/loot/pools/skip", SKIP);
        return f;
    }

    private static String only(String key) {
        return trade(8).replaceFirst("[{]", "{'sources':['probe:" + key + "'],");
    }

    @GameTest(template = "empty")
    public static void partialConflictAndReorderedContributions(GameTestHelper h) throws IOException {
        try (var f = fixture()) {
            String both = "{'loot_tables':['probe:t','probe:u'],";
            f.file(0, CHEST + "main", both + BASE);
            f.file(1, CHEST + "one", both + ADD);
            f.file(2, CHEST + "two", both + ADD.replace(":2", ":3"));
            f.file(2, CHEST + "other", "{" + TABLE + BASE);
            f.file(2, CHEST + "free", "{" + TABLE + EXTRA);
            f.file(2, CHEST + "broken", "{" + TABLE + "'mode':'append','contract_drop_chance':1}");
            String preset = only("one");
            var s = f.load(preset, preset, preset);
            var u = s.sources().get("probe:u");
            h.assertTrue(s.sources().size() == 1 && u != null && u.chance() == 0.5 && u.raw().containsKey("probe:skip")
                    && u.overrides().isEmpty() && !u.inheritGlobalWeights() && u.weight("writ:n", s.rarities()) == 5,
                    "R2 failed or conflict leaked across targets");
            h.assertTrue(s.chests().independentCount() == 1 && Presets.hasAnyUsableRandomCandidate(s)
                    && s.chests().errors().stream().anyMatch(e -> e.contains("broken")), "conflict killed independent or append");
            try (var manager = f.fixture.open("p0", "p2", "p1")) {
                ReloadBaselineGameTests.load(f.presets, manager);
                h.assertTrue(s.chests().equals(f.presets.currentSnapshot().chests()), "pack order changed contributions");
            }
            f.file(2, CHEST + "other", SKIP);
            f.file(2, CHEST + "one", "{" + TABLE + ADD.replace(":2", ":-1"));
            s = f.load(preset, preset, preset);
            h.assertTrue(s.sources().size() == 2 && s.sources().get("probe:t").weight("writ:n", s.rarities()) == 3
                    && !Presets.hasAnyUsableRandomCandidate(s), "invalid append reused lower file or opened candidate");
            f.file(2, CHEST + "one", SKIP);
            s = f.load(preset, preset, preset);
            h.assertTrue(Presets.hasAnyUsableRandomCandidate(s), "condition fallback failed");
            f.file(2, CHEST + "main", both + BASE.replace("0.5", "0"));
            s = f.load(preset, preset, preset);
            h.assertFalse(Presets.hasAnyUsableRandomCandidate(s), "zero chance left shared candidate reachable");
            s = f.load(preset);
            h.assertTrue(!Presets.hasAnyUsableRandomCandidate(s) && s.chests().independentCount() == 0
                    && s.sources().get("probe:t").weight("writ:n", s.rarities()) == 0, "removed pack left stale weights");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void crossCategoryIsolation(GameTestHelper h) throws IOException {
        try (var f = fixture()) {
            String base = "'contract_drop_chance':1}";
            f.file(0, BOSS + "same", "{" + ENTITY + base);
            f.file(0, CHEST + "same", "{" + TABLE + EXTRA);
            f.file(0, "writ/writs/loot/sources/general", "{" + TABLE + EXTRA);
            var s = f.load(only("same"));
            h.assertTrue(s.chests().rolls().isEmpty() && s.chests().errors().size() == 2 && s.bosses().size() == 1
                    && !Presets.hasAnyUsableRandomCandidate(s), "new chest stole boss key or virtual key");
            f.file(0, BOSS + "same", "{" + ENTITY + EXTRA);
            s = f.load(only("same"));
            h.assertTrue(s.chests().rolls().isEmpty() && s.entities().rolls().isEmpty(), "two new colliding keys survived");
            f.file(0, CHEST + "same", "{" + TABLE + EXTRA.replace("'n'", "'unknown'"));
            s = f.load(only("same"));
            h.assertTrue(s.entities().independentCount() == 1 && s.chests().rolls().isEmpty(), "unknown pool poisoned separate category");
            f.file(0, CHEST + "same", SKIP);
            s = f.load(only("same"));
            h.assertTrue(s.entities().independentCount() == 1 && !Presets.hasAnyUsableRandomCandidate(s), "boss enlarged random pool");
            f.file(0, BOSS + "same", SKIP);
            f.file(0, CHEST + "same", "{" + TABLE + EXTRA);
            s = f.load(only("same"));
            h.assertTrue(s.sources().isEmpty() && Presets.hasAnyUsableRandomCandidate(s), "independent-only chest unreachable");
            f.file(0, BOSS + "same", "{" + ENTITY + base);
            f.file(0, CHEST + "same", "{" + TABLE + base);
            s = f.load(only("same"));
            h.assertTrue(s.sources().size() == 1 && s.bosses().size() == 1 && Presets.hasAnyUsableRandomCandidate(s),
                    "legacy same-key behavior changed");
            f.file(0, BOSS + "same", "{" + ENTITY + EXTRA);
            s = f.load(only("same"));
            h.assertTrue(s.sources().size() == 1 && s.entities().rolls().isEmpty(), "new boss stole chest key");
        }
        h.succeed();
    }

    private static class CountRandom extends LegacyRandomSource {
        int chances, selections;
        CountRandom() { super(1); }
        @Override public double nextDouble() { chances++; return 0; }
        @Override public long nextLong() { selections++; return 0; }
    }

    @GameTest(template = "empty")
    public static void chestSettlementOrder(GameTestHelper h) throws IOException {
        try (var f = fixture()) {
            f.file(0, CHEST + "main", "{" + TABLE + BASE);
            f.file(0, CHEST + "one", "{" + TABLE + ADD);
            f.file(0, CHEST + "two", "{" + TABLE + ADD);
            f.file(0, CHEST + "a", "{" + TABLE + EXTRA);
            f.file(0, "aaa/writs/loot/sources/z", "{" + TABLE + EXTRA);
            f.file(0, "probe/writs/presets/first", only("a").replace("probe:a", "aaa:z"));
            f.file(0, "probe/writs/presets/second", only("a"));
            f.file(0, "probe/writs/presets/general", only("general").replace("'sources'", "'general_loot':true,'sources'"));
            var s = f.load(only("one"));
            var rng = new CountRandom();
            var loot = new ArrayList<ItemStack>();
            ChestLoot.roll(loot, s, "probe:t", true, rng);
            var ids = loot.stream().map(stack -> stack.getTag().getString("preset_id")).toList();
            h.assertTrue(rng.chances == 6 && rng.selections == 12 && ids.equals(List.of("probe:sample", "probe:sample",
                    "probe:general", "probe:general", "probe:first", "probe:second")), "wrong chest sequence " + ids);
            f.file(0, CHEST + "main", "{" + TABLE + BASE.replace("0.5", "0"));
            s = f.load(only("one"));
            loot.clear();
            ChestLoot.roll(loot, s, "probe:t", false, rng);
            h.assertTrue(loot.size() == 2 && rng.chances == 10 && rng.selections == 16, "zero base stopped independent rolls");
            f.file(0, "writ/writs/loot/pools/n", "{'kind':'rarity','weight':1,'label':'N','disabled':true}");
            s = f.load(only("one"));
            loot.clear();
            ChestLoot.roll(loot, s, "probe:t", true, rng);
            h.assertTrue(loot.isEmpty() && rng.chances == 16 && rng.selections == 16, "disabled pool rolled");
        }
        h.succeed();
    }
}
