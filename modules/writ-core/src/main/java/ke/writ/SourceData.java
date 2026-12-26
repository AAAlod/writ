package ke.writ;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

final class SourceData {
    static LootRules.Mode mode(JsonObject json) {
        return switch (GsonHelper.getAsString(json, "mode", "base")) {
            case "base" -> LootRules.Mode.BASE;
            case "append" -> LootRules.Mode.APPEND;
            case "independent" -> LootRules.Mode.INDEPENDENT;
            default -> throw new IllegalArgumentException("mode must be base, append or independent");
        };
    }

    static LootRules.Source parse(String resource, String target, JsonObject json, Set<String> skippedPools) {
        var mode = mode(json);
        boolean append = mode == LootRules.Mode.APPEND;
        if (append && json.has("contract_drop_chance"))
            throw new IllegalArgumentException("append shares the base contract_drop_chance; omit it");
        double chance = append ? 0 : GsonHelper.getAsDouble(json, "contract_drop_chance");
        boolean inherit = json.has("inherit_global_weights") ? PoolData.inheritGlobalWeights(json) : mode == LootRules.Mode.BASE;
        if (append && inherit) throw new IllegalArgumentException("append cannot inherit global weights");
        var raw = PoolData.overrides(json);
        var filtered = new java.util.TreeMap<>(raw);
        filtered.keySet().removeAll(skippedPools);
        // A filtered explicit list must never turn into an implicit global roll.
        return new LootRules.Source(resource, target, chance, Map.copyOf(filtered),
                inherit && (raw.isEmpty() || !filtered.isEmpty()), mode, raw, List.of());
    }

    static LootRules.Source failed(String resource, String target, JsonObject json, LootRules.Mode mode) {
        Map<String, Integer> raw;
        try {
            raw = PoolData.overrides(json);
        } catch (RuntimeException invalidWeights) {
            // No unambiguous weight map. Keep the original parse error and target.
            raw = Map.of();
        }
        return new LootRules.Source(resource, target, Double.NaN, Map.of(), mode == LootRules.Mode.BASE, mode, raw, List.of());
    }

    static List<String> tables(JsonObject json) {
        boolean single = json.has("loot_table"), multiple = json.has("loot_tables");
        if (single == multiple) throw new IllegalArgumentException("exactly one of loot_table or loot_tables is required");
        List<String> result = new ArrayList<>();
        if (single) result.add(table(json.get("loot_table")));
        else {
            for (JsonElement value : GsonHelper.getAsJsonArray(json, "loot_tables")) result.add(table(value));
            if (result.isEmpty()) throw new IllegalArgumentException("loot_tables must not be empty");
        }
        if (new HashSet<>(result).size() != result.size()) throw new IllegalArgumentException("duplicate loot table in source");
        return List.copyOf(result);
    }
    private static String table(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("loot table must be a string");
        return new ResourceLocation(value.getAsString()).toString();
    }
    static void validateBossFields(JsonObject json) {
        if (json.has("entities")) throw new IllegalArgumentException("entities is not supported; use entity");
    }
}
