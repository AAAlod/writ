package ke.writ;

import java.util.*;
import java.util.function.LongUnaryOperator;

/** Pure weighted-selection and source-validation rules. */
final class LootRules {
    /** A natural-drop candidate; an empty {@code sources} set means "any source that weights this pool". */
    record Candidate(String id, String rarity, int weight, Set<String> sources) {
        Candidate(String id, String rarity, int weight) { this(id, rarity, weight, Set.of()); }
        boolean eligibleAt(String sourceKey) { return sources.isEmpty() || sources.contains(sourceKey); }
    }
    enum Mode { BASE, APPEND, INDEPENDENT }

    // Keep declarations intact for inspection. Only a validated base can carry additions.
    record Source(String resourceId, String lootTable, double chance, Map<String, Integer> overrides,
                  boolean inheritGlobalWeights, Mode mode, Map<String, Integer> raw, List<Source> additions) {
        Source(String id, String target, double chance, Map<String, Integer> weights, boolean inherit) {
            this(id, target, chance, weights, inherit, Mode.BASE, weights, List.of());
        }
        Source(String resourceId, String lootTable, double chance, Map<String, Integer> overrides) {
            this(resourceId, lootTable, chance, overrides, true);
        }

        long weight(String pool, Map<String, Integer> global) {
            if (!global.containsKey(pool) || Objects.equals(overrides.get(pool), 0)) return 0;
            long total = effectiveWeight(pool, global, overrides, inheritGlobalWeights);
            for (var add : additions) total = Math.addExact(total, add.overrides.getOrDefault(pool, 0));
            return total;
        }
        boolean accepts(Candidate c, Map<String, Integer> global) {
            String pool = c.rarity();
            if (!global.containsKey(pool) || Objects.equals(overrides.get(pool), 0)) return false;
            if (effectiveWeight(pool, global, overrides, inheritGlobalWeights) > 0 && c.eligibleAt(key())) return true;
            for (var add : additions)
                if (add.overrides.getOrDefault(pool, 0) > 0 && c.eligibleAt(add.key())) return true;
            return false;
        }
        java.util.stream.Stream<Source> declarations() {
            return java.util.stream.Stream.concat(java.util.stream.Stream.of(this), additions.stream());
        }
        /** The ID presets use in {@code sources}: the file ID without its {@code loot/sources/} or {@code loot/bosses/} prefix. */
        String key() { return sourceKey(resourceId); }
    }
    static String sourceKey(String resourceId) {
        int colon = resourceId.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : resourceId.substring(0, colon), path = colon < 0 ? resourceId : resourceId.substring(colon + 1);
        for (String prefix : List.of("loot/sources/", "loot/bosses/")) if (path.startsWith(prefix)) return namespace + ":" + path.substring(prefix.length());
        return resourceId;
    }
    record Sources(Map<String, Source> enabled, Map<String, List<Source>> independent,
                   List<Source> declared, List<String> errors) {
        Sources(Map<String, Source> bases) { this(bases, Map.of(), List.copyOf(bases.values()), List.of()); }
        // Attach malformed non-base declarations only after collisions and rolls have been resolved.
        Sources withDiagnostics(List<Source> failed) {
            if (failed.isEmpty()) return this;
            var all = new ArrayList<>(declared);
            all.addAll(failed);
            return new Sources(enabled, independent, List.copyOf(all), errors);
        }
        Sources disabled() { return new Sources(Map.of(), Map.of(), declared, errors); }
        int independentCount() { return independent.values().stream().mapToInt(List::size).sum(); }
        List<Source> rolls() {
            var result = new ArrayList<>(enabled.values());
            independent.values().forEach(result::addAll);
            return List.copyOf(result);
        }
    }

    // Resolve both categories together, before either can claim an ambiguous short key.
    static Set<String> collisions(List<Source> chests, List<Source> bosses, Set<String> pools,
                                  Set<String> tables, Set<String> entities, List<String> warnings) {
        var byKey = new TreeMap<String, Map<String, Mode>>();
        for (var group : List.of(chests, bosses)) for (var source : group) {
            // Malformed additions cannot veto an unrelated valid declaration in the other category.
            if (source.mode != Mode.BASE && problem(source, pools, group == chests ? tables : entities, "target") != null) continue;
            byKey.computeIfAbsent(source.key(), k -> new TreeMap<>()).put(source.resourceId(), source.mode());
        }
        var rejected = new HashSet<String>();
        byKey.forEach((key, files) -> {
            if (files.size() == 1 && !key.equals("writ:general")) return;
            boolean legacy = files.values().stream().allMatch(m -> m == Mode.BASE);
            warnings.add((legacy ? "legacy source key collision " : "ambiguous source key ") + key + ": " + files.keySet());
            files.forEach((id, mode) -> { if (mode != Mode.BASE) rejected.add(id); });
        });
        return Set.copyOf(rejected);
    }
    static boolean naturallyEligible(ObtainMode mode, Set<String> modes, boolean chaosResult) {
        return modes.contains(mode.name()) && (mode != ObtainMode.CRAFT_9 || !chaosResult);
    }
    static Sources validateSources(Collection<Source> input, Set<String> rarities, Set<String> knownTables) {
        return validate(input, rarities, knownTables, "loot table", Set.of(), List.of());
    }
    static Sources validateBosses(Collection<Source> input, Set<String> rarities, Set<String> knownEntities) {
        return validate(input, rarities, knownEntities, "entity", Set.of(), List.of());
    }
    static Sources validate(Collection<Source> input, Set<String> rarities, Set<String> knownTables, String kind,
                            Set<String> rejected, List<String> parseErrors) {
        Map<String, List<Source>> grouped = new TreeMap<>();
        var errors = new ArrayList<>(parseErrors);
        for (Source s : input.stream().sorted(Comparator.comparing(Source::key)).toList()) {
            if (rejected.contains(s.resourceId())) {
                errors.add(s.resourceId() + ": ambiguous source key " + s.key() + "; use another ID");
                continue;
            }
            grouped.computeIfAbsent(s.lootTable(), k -> new ArrayList<>()).add(s);
        }
        Map<String, Source> result = new TreeMap<>();
        Map<String, List<Source>> independent = new TreeMap<>();
        grouped.forEach((id, sources) -> {
            var bases = sources.stream().filter(s -> s.mode == Mode.BASE).toList();
            boolean conflict = bases.size() > 1;
            if (conflict) errors.add(id + ": conflicting sources " + bases.stream().map(Source::resourceId).toList());
            Source base = null;
            var additions = new ArrayList<Source>();
            var separate = new ArrayList<Source>();
            for (Source s : sources) {
                if (conflict && s.mode == Mode.BASE) continue;
                String error = problem(s, rarities, knownTables, kind);
                if (error != null) { errors.add(s.resourceId() + ": " + error); continue; }
                switch (s.mode) {
                    case BASE -> base = s;
                    case APPEND -> additions.add(s);
                    case INDEPENDENT -> separate.add(s);
                }
            }
            if (!separate.isEmpty()) independent.put(id, List.copyOf(separate));
            if (base == null) {
                for (var add : additions) errors.add(add.resourceId + ": no valid base for " + id);
            } else {
                result.put(id, new Source(base.resourceId, id, base.chance, base.overrides,
                        base.inheritGlobalWeights, Mode.BASE, base.raw, List.copyOf(additions)));
            }
        });
        return new Sources(Map.copyOf(result), Map.copyOf(independent), List.copyOf(input), List.copyOf(errors));
    }

    private static String problem(Source s, Set<String> pools, Set<String> known, String kind) {
        if (!known.contains(s.lootTable)) return "unknown " + kind + " " + s.lootTable;
        if (!Double.isFinite(s.chance) || s.chance < 0 || s.chance > 1) return "invalid chance " + s.chance;
        if (!pools.containsAll(s.overrides.keySet())) return "unknown pool in " + s.overrides.keySet();
        if (s.overrides.values().stream().anyMatch(w -> w < 0)) return "negative pool weight";
        return null;
    }
    /** Natural candidates that no enabled source can produce; each is a dead drop weight. */
    static List<String> unreachable(Collection<Candidate> candidates, Map<String, Integer> global, Collection<Source> sources) {
        return candidates.stream().filter(c -> sources.stream().noneMatch(s -> reachableAt(c, global, s))).map(Candidate::id).distinct().sorted().toList();
    }
    static Optional<String> select(List<Candidate> candidates, Map<String, Integer> global, Map<String, Integer> overrides, LongUnaryOperator random) {
        return select(candidates, global, overrides, true, random);
    }
    static int effectiveWeight(String pool, Map<String, Integer> global, Map<String, Integer> overrides, boolean inheritGlobalWeights) {
        if (!global.containsKey(pool)) return 0;
        return overrides.containsKey(pool) ? overrides.get(pool) : inheritGlobalWeights ? global.get(pool) : 0;
    }
    /** Pool-only selection that ignores preset source restrictions (pure pool arithmetic). */
    static Optional<String> select(List<Candidate> candidates, Map<String, Integer> global, Map<String, Integer> overrides, boolean inheritGlobalWeights, LongUnaryOperator random) {
        return prepare(candidates, global, overrides, inheritGlobalWeights, null).pick(random);
    }
    /** Source-aware selection: apply the same contributor restrictions as reachability. */
    static Optional<String> select(List<Candidate> candidates, Map<String, Integer> global, Source source, LongUnaryOperator random) {
        return prepare(candidates, global, source.overrides(), source.inheritGlobalWeights(), source).pick(random);
    }
    /** True when the source can ever produce this candidate: positive chance, positive pool weight and a matching source list. */
    static boolean reachableAt(Candidate candidate, Map<String, Integer> global, Source source) {
        return candidate.weight() > 0 && source.chance() > 0 && source.accepts(candidate, global);
    }

    record Tier(String pool, long weight, List<Candidate> entries, long total) { }

    record Draw(List<Tier> tiers, long total) {
        Optional<String> pick(LongUnaryOperator random) {
            if (tiers.isEmpty()) return Optional.empty();
            long roll = random.applyAsLong(total);
            for (var tier : tiers) {
                roll -= tier.weight;
                if (roll >= 0) continue;
                long pick = random.applyAsLong(tier.total);
                for (var c : tier.entries) {
                    pick -= c.weight();
                    if (pick < 0) return Optional.of(c.id());
                }
                break;
            }
            throw new IllegalStateException("random source returned invalid index");
        }
    }

    // Build once per reload or acquisition-mode change. No RNG is consumed during preparation.
    record Rolls(Map<Source, Draw> draws, Set<String> reachableFromChests) {
        static Rolls build(Sources chests, Sources entities, List<Candidate> candidates, Map<String, Integer> global) {
            var draws = new HashMap<Source, Draw>();
            var reachable = new HashSet<String>();
            for (var category : List.of(chests, entities)) for (var source : category.rolls()) {
                var draw = prepare(candidates, global, source.overrides, source.inheritGlobalWeights, source);
                draws.put(source, draw);
                if (category == chests && source.chance > 0)
                    for (var tier : draw.tiers) for (var c : tier.entries) reachable.add(c.id());
            }
            return new Rolls(Map.copyOf(draws), Set.copyOf(reachable));
        }
    }

    private static Draw prepare(List<Candidate> candidates, Map<String, Integer> global, Map<String, Integer> overrides,
                                boolean inherit, Source source) {
        Map<String, List<Candidate>> grouped = new TreeMap<>();
        // Each candidate enters once even when several contributors qualify it.
        for (Candidate c : candidates) {
            if (c.weight() <= 0) continue;
            if (source == null ? effectiveWeight(c.rarity(), global, overrides, inherit) <= 0
                    : !source.accepts(c, global)) continue;
            grouped.computeIfAbsent(c.rarity(), k -> new ArrayList<>()).add(c);
        }
        var tiers = new ArrayList<Tier>();
        long sum = 0;
        for (var entry : grouped.entrySet()) {
            String pool = entry.getKey();
            long weight = source == null ? effectiveWeight(pool, global, overrides, inherit) : source.weight(pool, global);
            sum = Math.addExact(sum, weight);
            var members = entry.getValue();
            members.sort(Comparator.comparing(Candidate::id));
            long total = 0;
            for (var c : members) total = Math.addExact(total, c.weight());
            tiers.add(new Tier(pool, weight, List.copyOf(members), total));
        }
        return new Draw(List.copyOf(tiers), sum);
    }
}
