package ke.writ;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReloadStatsTest {
    @Test void countsFilesNotExpandedTablesAndReportsChain() {
        var pools = Map.of("a", new PoolData.Pool("a", 1, "rarity", "A", null), "b", new PoolData.Pool("b", 0, "purpose", "B", null, true));
        var unlock = new LootRules.Candidate("unlock", "a", 1);
        var sources = List.of(new LootRules.Source("x:file", "x:first", 1, Map.of()), new LootRules.Source("x:file", "x:second", 1, Map.of()));
        var stats = ReloadStats.calculate(pools, 3, List.of(unlock), sources, 2, List.of(), 1, ObtainMode.TRADE, true, List.of(unlock), Map.of("a", 1, "b", 0), false);
        assertEquals(2, stats.pools()); assertEquals(1, stats.disabled()); assertEquals(1, stats.natural()); assertEquals(2, stats.manualOnly());
        assertEquals(1, stats.sourcesEnabled()); assertEquals(2, stats.sourcesTotal()); assertEquals(0, stats.bossesEnabled()); assertEquals(1, stats.bossesTotal()); assertEquals("reachable", stats.tradeChain());
        assertEquals("pending", ReloadStats.calculate(pools, 0, List.of(), List.of(), 0, List.of(), 0, ObtainMode.TRADE, false, List.of(), Map.of(), false).tradeChain());
        assertEquals("not-applicable", ReloadStats.calculate(pools, 0, List.of(), List.of(), 0, List.of(), 0, ObtainMode.CRAFT_9, true, List.of(), Map.of(), false).tradeChain());
        assertEquals("reachable", ReloadStats.calculate(pools, 1, List.of(unlock), List.of(), 0, List.of(), 0, ObtainMode.TRADE, true, List.of(unlock), Map.of("a", 1), true).tradeChain());
        assertEquals("unreachable", ReloadStats.calculate(pools, 1, List.of(unlock), List.of(), 0, List.of(), 0, ObtainMode.TRADE, true, List.of(unlock), Map.of("a", 1), false).tradeChain());
    }
    @Test void sourceTotalsUseDistinctFilesAndKeepModesSeparate() {
        var a = new LootRules.Source("x:a", "x:first", 0, Map.of(), false, LootRules.Mode.APPEND, Map.of(), List.of());
        var b = new LootRules.Source("x:b", "x:first", 1, Map.of(), true, LootRules.Mode.BASE, Map.of(), List.of(a));
        var rolls = List.of(b, new LootRules.Source("x:b", "x:second", 1, Map.of()));
        assertEquals(1, ReloadStats.files(rolls, LootRules.Mode.BASE));
        assertEquals(1, ReloadStats.files(rolls, LootRules.Mode.APPEND));
        assertEquals(0, ReloadStats.files(rolls, LootRules.Mode.INDEPENDENT));
    }
}
