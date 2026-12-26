package ke.writ;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntUnaryOperator;

final class ChaosSampler {
    static final Set<String> HARD_DENY = Set.of("minecraft:air", "minecraft:command_block", "minecraft:chain_command_block", "minecraft:repeating_command_block", "minecraft:command_block_minecart", "minecraft:structure_block", "minecraft:structure_void", "minecraft:jigsaw", "writ:trade_writ", "writ:random_writ", "writ:chaos_writ");
    record Pair(String payment, String result) { }
    private final List<String> payment, result;
    private final Map<String, Set<String>> exclusions;
    ChaosSampler(ChaosPools.Pools pools) {
        this(pools.payment(), pools.result(), pools.exclusions());
    }
    Map<String, Set<String>> exclusions() { return exclusions; }
    boolean pays(String id) { return payment.contains(id); }
    boolean produces(String id) { return result.contains(id); }
    ChaosSampler(Collection<String> ids) { this(ids, ids); }
    ChaosSampler(Collection<String> payment, Collection<String> result) { this(payment, result, Map.of()); }
    private ChaosSampler(Collection<String> payment, Collection<String> result, Map<String, Set<String>> exclusions) {
        this.exclusions = exclusions;
        this.payment = clean(payment); this.result = clean(result);
    }
    private static List<String> clean(Collection<String> ids) { return ids.stream().filter(id -> !HARD_DENY.contains(id)).distinct().sorted().toList(); }
    int size() { return payment.size(); }
    int resultSize() { return result.size(); }
    Optional<Pair> sample(IntUnaryOperator nextInt) {
        if (payment.isEmpty() || result.isEmpty()) return Optional.empty();
        return Optional.of(new Pair(payment.get(nextInt.applyAsInt(payment.size())), result.get(nextInt.applyAsInt(result.size()))));
    }
}
