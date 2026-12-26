package ke.writ;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;

final class PresetChecks {
    static final int CONTRACT_VERSION = 1;
    private PresetChecks() { }
    private static final Set<String> PRESET_FIELDS = Set.of("conditions", "enabled", "random_writ", "hard_disabled", "pool", "rarity", "weight", "loot_modes", "allowed_professions", "trade", "display_name", "display_translation_key", "default_variant_label", "default_variant_translation_key", "variants", "sources", "general_loot", "dynamic_result");
    private static final Set<String> TRADE_FIELDS = Set.of("cost_a", "cost_b", "result", "max_uses", "villager_xp", "price_multiplier");
    private static final Set<String> DYNAMIC_FIELDS = Set.of("tag", "exclude_tag");
    private static final Set<String> SLOTS = Set.of("cost_a", "cost_b", "result");
    private static final Set<String> ITEM_FIELDS = Set.of("item", "count", "nbt");
    private static final Map<String, String> ROOT_ERRORS = Map.ofEntries(
            Map.entry("allowed_profession", "allowed_professions"), Map.entry("professions", "allowed_professions"),
            Map.entry("profession", "allowed_professions"), Map.entry("allow_professions", "allowed_professions"),
            Map.entry("source", "sources"), Map.entry("loot_source", "sources"), Map.entry("loot_sources", "sources"),
            Map.entry("loot_mode", "loot_modes"), Map.entry("general_loots", "general_loot"),
            Map.entry("general_loot_enabled", "general_loot"), Map.entry("variant", "variants"),
            Map.entry("dynamic_results", "dynamic_result"), Map.entry("trades", "trade"),
            Map.entry("weights", "weight"), Map.entry("weigth", "weight"), Map.entry("pools", "pool"),
            Map.entry("display_names", "display_name"), Map.entry("display_translation_keys", "display_translation_key"),
            Map.entry("enable", "enabled"), Map.entry("hard_disable", "hard_disabled"),
            Map.entry("hardDisabled", "hard_disabled"), Map.entry("hardDisable", "hard_disabled"),
            Map.entry("random_writs", "random_writ"), Map.entry("randomWrit", "random_writ"),
            Map.entry("condition", "conditions"), Map.entry("disabled", "enabled (invert boolean)"),
            Map.entry("disable", "enabled (invert boolean)"), Map.entry("random_disabled", "random_writ (invert boolean)"));
    private static final Map<String, String> TRADE_ERRORS = Map.ofEntries(
            Map.entry("costA", "cost_a"), Map.entry("costB", "cost_b"), Map.entry("results", "result"),
            Map.entry("max_use", "max_uses"), Map.entry("maxUses", "max_uses"),
            Map.entry("villager_exp", "villager_xp"), Map.entry("villagerXp", "villager_xp"),
            Map.entry("villager_experience", "villager_xp"), Map.entry("priceMultiplier", "price_multiplier"),
            Map.entry("price_multipliers", "price_multiplier"), Map.entry("price_multiplayer", "price_multiplier"));
    private static final Map<String, String> DYNAMIC_ERRORS = Map.of("tags", "tag", "exclude_tags", "exclude_tag",
            "excluded_tag", "exclude_tag", "excludeTag", "exclude_tag");
    private static final Map<String, String> ITEM_ERRORS = Map.of("cout", "count", "counts", "count", "amount", "count");

    // Keep only presence, never JSON or arbitrary NBT. A replaced slot starts its own defaults.
    static Set<String> explicitFields(JsonObject json) {
        Set<String> paths = new HashSet<>(json.keySet());
        JsonObject trade = object(json, "trade");
        for (String key : trade.keySet()) paths.add("trade." + key);
        for (String slot : SLOTS) {
            for (String key : object(trade, slot).keySet()) paths.add("trade." + slot + "." + key);
        }
        return Set.copyOf(paths);
    }

    private static JsonObject object(JsonObject parent, String key) {
        return parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
    }

    private static void check(List<String> errors, JsonObject section, String path, Map<String, String> fixes) {
        for (String key : section.keySet()) {
            if (fixes.containsKey(key)) errors.add(path + key + " -> " + path + fixes.get(key));
        }
    }

    // Call on participating content only. Strict unknown variant keys are checked by parseVariants.
    static void validateFields(JsonObject json) {
        List<String> errors = new ArrayList<>();
        check(errors, json, "", ROOT_ERRORS);
        check(errors, object(json, "dynamic_result"), "dynamic_result.", DYNAMIC_ERRORS);
        JsonObject trade = object(json, "trade");
        check(errors, trade, "trade.", TRADE_ERRORS);
        for (String key : List.of("allowed_professions", "sources", "weight")) {
            if (trade.has(key)) errors.add("trade." + key + " -> " + key);
        }
        checkTrade(errors, json, "");
        if (json.has("variants") && json.get("variants").isJsonArray()) {
            var variants = json.getAsJsonArray("variants");
            for (int i = 0; i < variants.size(); i++) {
                if (!variants.get(i).isJsonObject()) continue;
                var variant = variants.get(i).getAsJsonObject();
                String path = "variants[" + i + "].";
                check(errors, variant, path, Map.of("enable", "enabled", "condition", "conditions",
                        "disable", "enabled (invert boolean)", "disabled", "enabled (invert boolean)"));
                for (String key : variant.keySet()) {
                    String fix = TRADE_ERRORS.get(key);
                    if (fix != null && !SLOTS.contains(fix)) errors.add(path + key + " -> " + path + fix);
                }
                checkTrade(errors, variant, path);
            }
        }
        if (!errors.isEmpty()) throw new IllegalArgumentException(String.join("; ", errors));
    }

    private static void checkTrade(List<String> errors, JsonObject container, String path) {
        JsonObject trade = object(container, "trade");
        for (String key : List.of("max_uses", "villager_xp", "price_multiplier")) {
            if (path.isEmpty() && container.has(key)) errors.add(key + " -> trade." + key);
            if (!path.isEmpty() && trade.has(key)) errors.add(path + "trade." + key + " -> " + path + key);
        }
        if (!path.isEmpty()) for (String key : trade.keySet()) {
            String fix = TRADE_ERRORS.get(key);
            if (fix != null && SLOTS.contains(fix)) errors.add(path + "trade." + key + " -> " + path + "trade." + fix);
        }
        for (String slot : SLOTS) check(errors, object(trade, slot), path + "trade." + slot + ".", ITEM_ERRORS);
    }

    static List<String> unknownFields(JsonObject json) {
        List<String> unknown = new ArrayList<>();
        unknown(unknown, json, "", PRESET_FIELDS);
        unknown(unknown, object(json, "trade"), "trade.", TRADE_FIELDS);
        unknown(unknown, object(json, "dynamic_result"), "dynamic_result.", DYNAMIC_FIELDS);
        unknownItems(unknown, json, "");
        if (json.has("variants") && json.get("variants").isJsonArray()) {
            var variants = json.getAsJsonArray("variants");
            for (int i = 0; i < variants.size(); i++) {
                if (variants.get(i).isJsonObject()) unknownItems(unknown, variants.get(i).getAsJsonObject(), "variants[" + i + "].");
            }
        }
        return List.copyOf(unknown);
    }

    private static void unknownItems(List<String> unknown, JsonObject json, String path) {
        JsonObject trade = object(json, "trade");
        for (String slot : SLOTS) unknown(unknown, object(trade, slot), path + "trade." + slot + ".", ITEM_FIELDS);
    }

    private static void unknown(List<String> unknown, JsonObject section, String path, Set<String> allowed) {
        section.keySet().stream().filter(k -> !allowed.contains(k)).sorted().forEach(k -> unknown.add(path + k));
    }

    static int integer(JsonObject json, String key, int fallback) {
        if (!json.has(key)) return fallback;
        var value = json.get(key);
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                int n = value.getAsBigDecimal().intValueExact();
                if (n >= 0) return n;
            } catch (ArithmeticException | NumberFormatException ignored) { }
        }
        throw new IllegalArgumentException(key + ": expected non-negative integer");
    }

    static float multiplier(JsonObject json, float fallback) {
        var value = json.get("price_multiplier");
        if (value == null) return fallback;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            float n = value.getAsFloat();
            if (Float.isFinite(n) && value.getAsBigDecimal().signum() >= 0) return n == 0f ? 0f : n;
        }
        throw new IllegalArgumentException("price_multiplier: expected finite non-negative number");
    }

    static boolean supportedContract(boolean hasId, boolean hasIntVersion, int version) {
        return hasId && (!hasIntVersion || version == CONTRACT_VERSION);
    }
    static void weight(int weight) { if (weight < 0) throw new IllegalArgumentException("negative weight"); }
    static void displayName(String name) { if (name != null && name.isEmpty()) throw new IllegalArgumentException("display_name must not be empty"); }
    static void item(String id, boolean exists, boolean empty, int count, int maxStack) {
        if (!exists || empty || count < 1 || count > maxStack) throw new IllegalArgumentException("invalid item or count: " + id + " x " + count);
    }
    static void trade(int uses, int xp, float multiplier) {
        if (uses <= 0) throw new IllegalArgumentException("max_uses: expected positive integer");
        if (xp < 0) throw new IllegalArgumentException("villager_xp: expected non-negative integer");
        if (!Float.isFinite(multiplier) || multiplier < 0)
            throw new IllegalArgumentException("price_multiplier: expected finite non-negative number");
    }
}
