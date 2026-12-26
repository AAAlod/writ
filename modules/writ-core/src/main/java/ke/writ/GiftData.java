package ke.writ;

import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Winning declarations and diagnostics for one reload. Missing rates inherit the running server settings. */
record GiftData(Map<ResourceLocation, Mapping> mappings, Map<ResourceLocation, String> errors,
                Set<ResourceLocation> skipped) {
    static final String PREFIX = "hero_gifts/";
    static final GiftData EMPTY = new GiftData(Map.of(), Map.of(), Set.of());
    private static final Set<String> FIELDS = Set.of("conditions", "enabled", "loot_table", "loot_tables",
            "random_percent", "chaos_percent");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    record Rates(BigDecimal random, BigDecimal chaos) {
        BigDecimal total() { return random.add(chaos); }
        boolean valid() { return random.signum() >= 0 && chaos.signum() >= 0 && total().compareTo(HUNDRED) <= 0; }
        boolean integral() { return random.stripTrailingZeros().scale() <= 0 && chaos.stripTrailingZeros().scale() <= 0; }
    }

    record Mapping(boolean enabled, List<String> tables, BigDecimal random, BigDecimal chaos) {
        Rates resolve(Writ.HeroGiftParams global) {
            return new Rates(random == null ? BigDecimal.valueOf(global.randomPercent()) : random,
                    chaos == null ? BigDecimal.valueOf(global.chaosPercent()) : chaos);
        }

        String rateError(Writ.HeroGiftParams global) {
            if (!enabled || !global.valid()) return null;
            var rates = resolve(global);
            if (rates.valid()) return null;
            return "random_percent=" + rates.random + (random == null ? " (global)" : " (mapping)")
                    + ", chaos_percent=" + rates.chaos + (chaos == null ? " (global)" : " (mapping)")
                    + ", total=" + rates.total() + " exceeds 100";
        }
    }

    static ResourceLocation profession(ResourceLocation file) {
        return file.withPath(file.getPath().substring(PREFIX.length()));
    }

    static GiftData load(WritLayers layers, ResourceManager manager, Set<ResourceLocation> professions, Writ.HeroGiftParams global) {
        var mappings = new TreeMap<ResourceLocation, Mapping>();
        var errors = new TreeMap<>(layers.giftErrors);
        layers.objects.forEach((file, value) -> {
            if (!file.getPath().startsWith(PREFIX)) return;
            var id = profession(file);
            var origin = layers.definitionFor(file);
            try {
                if (!professions.contains(id)) throw new IllegalArgumentException("unknown or excluded profession " + id);
                var mapping = parse(value.getAsJsonObject(), table -> manager.getResource(
                        table.withPath("loot_tables/" + table.getPath() + ".json")).isPresent());
                mappings.put(id, mapping);
                String error = mapping.rateError(global);
                if (error != null) errors.put(id, origin + ": " + error);
            } catch (RuntimeException e) {
                errors.put(id, origin + ": " + e.getMessage());
            }
        });
        return new GiftData(Map.copyOf(mappings), Map.copyOf(errors), Set.copyOf(layers.skippedGifts));
    }

    static Mapping parse(JsonObject json, Predicate<ResourceLocation> exists) {
        for (String field : json.keySet()) if (!FIELDS.contains(field))
            throw new IllegalArgumentException("unknown hero gift field " + field);
        var flag = json.get("enabled");
        if (flag != null && (!flag.isJsonPrimitive() || !flag.getAsJsonPrimitive().isBoolean()))
            throw new IllegalArgumentException("enabled must be boolean");
        boolean enabled = flag == null || flag.getAsBoolean();
        boolean hasTable = json.has("loot_table") || json.has("loot_tables");
        if (enabled && !hasTable)
            throw new IllegalArgumentException("copy the original loot_table or loot_tables into this replacement");
        List<String> tables = hasTable ? SourceData.tables(json) : List.of();
        for (String table : tables) {
            var location = ResourceLocation.parse(table);
            if (location.getPath().isEmpty() || !exists.test(location))
                throw new IllegalArgumentException("missing gift loot table " + table);
        }
        return new Mapping(enabled, tables, percent(json, "random_percent"), percent(json, "chaos_percent"));
    }

    private static BigDecimal percent(JsonObject json, String field) {
        var value = json.get(field);
        if (value == null) return null;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            var n = value.getAsBigDecimal();
            if (n.signum() == 0) return BigDecimal.ZERO;
            if (n.signum() > 0 && n.compareTo(HUNDRED) <= 0 && n.doubleValue() > 0) return n;
        }
        throw new IllegalArgumentException(field + " must be a finite numeric percentage from 0 to 100");
    }
}
