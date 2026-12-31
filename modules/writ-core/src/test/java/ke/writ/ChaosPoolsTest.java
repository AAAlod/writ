package ke.writ;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ChaosPoolsTest {
    @Test void structureItemsAreDeniedButOtherCreativeItemsRemainAvailable() {
        var allowed = List.of("minecraft:barrier", "minecraft:debug_stick", "minecraft:light");
        var denied = List.of("minecraft:structure_block", "minecraft:structure_void", "minecraft:jigsaw");
        var all = new ArrayList<>(allowed); all.addAll(denied);
        for (var pools : List.of(ChaosPools.build(all, List.of(), null, null, id -> List.of(id)),
                                 ChaosPools.build(all, List.of(), all, all, id -> List.of(id)))) {
            assertEquals(allowed, pools.payment()); assertEquals(allowed, pools.result());
            var sampler = new ChaosSampler(pools.payment(), pools.result());
            for (int i = 0; i < allowed.size(); i++) {
                final int index = i;
                var pair = sampler.sample(bound -> index).orElseThrow();
                assertEquals(allowed.get(i), pair.payment()); assertEquals(allowed.get(i), pair.result());
            }
        }
    }
    @Test void poolsResolveTagsExcludeDenyAndEmptyAllow() {
        var all = List.of("test:a", "test:b", "test:c", "minecraft:command_block", "writ:chaos_writ");
        Map<String, Collection<String>> entries = Map.of("#writ:chaos_exclusions", List.of(),
                "#writ:chaos_payment_exclusions", List.of(), "#writ:chaos_result_exclusions", List.of(),
                "#test:tag", List.of("test:a", "test:b"), "test:b", List.of("test:b"), "minecraft:command_block", List.of("minecraft:command_block"), "writ:chaos_writ", List.of("writ:chaos_writ"));
        var pools = ChaosPools.build(all, List.of("test:b", "missing"), List.of("#test:tag", "minecraft:command_block", "writ:chaos_writ"), null, entries::get);
        assertEquals(List.of("test:a"), pools.payment());
        assertEquals(List.of("test:a", "test:c"), pools.result());
        assertEquals(List.of("unknown item or tag: missing"), pools.warnings());
        assertTrue(ChaosPools.build(all, List.of(), List.of(), null, entries::get).payment().isEmpty());
        assertTrue(new ChaosSampler(List.of(), List.of("test:a")).sample(i -> 0).isEmpty());
    }
    @Test void allowListsUseIndexedMembershipAndPreserveOrderAndDiagnostics() {
        var all = new ArrayList<>(List.of("z", "b", "a", "a")) {
            @Override public boolean contains(Object id) { throw new AssertionError("registry scan for " + id); }
        };
        Map<String, List<String>> tags = Map.of("#pick", List.of("z", "absent", "a"), "#writ:chaos_exclusions", List.of(),
                "#writ:chaos_payment_exclusions", List.of("z"), "#writ:chaos_result_exclusions", List.of());
        for (var pay : Arrays.asList(null, List.<String>of(), List.of("#pick", "unknown"))) {
            for (var result : Arrays.asList(null, List.<String>of(), List.of("#pick", "unknown"))) {
                var pools = ChaosPools.build(all, List.of(), pay, result, tags::get);
                assertEquals(ChaosPools.build(List.of("a", "b", "z"), List.of(), pay, result, tags::get), pools);
                assertEquals(pay == null ? List.of("a", "b") : pay.isEmpty() ? List.of() : List.of("a"), pools.payment());
                assertEquals(result == null ? List.of("a", "b", "z") : result.isEmpty() ? List.of() : List.of("a", "z"), pools.result());
                assertEquals(pay == null ? null : pay.isEmpty() ? Set.of("a", "b", "z") : Set.of("b"), pools.exclusions().get("!payment_allow"));
                assertEquals(result == null ? null : result.isEmpty() ? Set.of("a", "b", "z") : Set.of("b"), pools.exclusions().get("!result_allow"));
                boolean unknown = pay != null && !pay.isEmpty() || result != null && !result.isEmpty();
                assertEquals(unknown ? List.of("unknown item or tag: unknown") : List.of(), pools.warnings());
            }
        }
    }

    @Test void offerParametersMustBeValid() {
        assertDoesNotThrow(() -> PresetChecks.trade(12, 0, .05f));
        assertThrows(IllegalArgumentException.class, () -> PresetChecks.trade(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> PresetChecks.trade(1, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> PresetChecks.trade(1, 0, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> PresetChecks.trade(1, 0, -1));
    }

    @Test void tagsVetoBothWhitelistsWithoutChangingOtherWeights() {
        var all = List.of("old", "both", "pay", "out", "cross", "minecraft:barrier", "minecraft:shulker_box",
                "minecraft:pig_spawn_egg", "writ:resonance_device", "minecraft:command_block");
        var tags = Map.of("#writ:chaos_exclusions", List.of("both", "both"),
                "#writ:chaos_payment_exclusions", List.of("pay", "cross", "both"),
                "#writ:chaos_result_exclusions", List.of("out", "cross", "out"));
        var pools = ChaosPools.build(all, List.of("old"), all, all, id -> tags.getOrDefault(id, List.of(id)));
        assertEquals(List.of("minecraft:barrier", "minecraft:pig_spawn_egg", "minecraft:shulker_box", "out",
                "writ:resonance_device"), pools.payment());
        assertEquals(List.of("minecraft:barrier", "minecraft:pig_spawn_egg", "minecraft:shulker_box", "pay",
                "writ:resonance_device"), pools.result());
        var empty = ChaosPools.build(all, List.of("old"), null, null, id -> id.startsWith("#") ? List.of() : List.of(id));
        var expected = all.stream().filter(id -> !id.equals("old") && !id.equals("minecraft:command_block")).sorted().toList();
        assertEquals(expected, empty.payment());
        assertEquals(expected, empty.result());
        assertEquals(11, ChaosSampler.HARD_DENY.size());
    }
}
