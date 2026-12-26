package ke.writ;

import com.google.gson.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;

/** Resolve only layers needed for the current reload. Never retain resources in the snapshot. */
final class WritLayers {
    record Flags(boolean enabled, boolean random, boolean hardDisabled) {
        static final Flags DEFAULT = new Flags(true, true, false);
        boolean distributes() { return enabled && !hardDisabled; }
    }

    record State(Map<ResourceLocation, Flags> flags, Set<ResourceLocation> unmet,
                 Map<ResourceLocation, WritResources.Origin> definitions, List<String> skipped, List<String> errors, Map<ResourceLocation, Map<String, WritResources.Origin>> decisions,
                 Map<ResourceLocation, Integer> rawCounts, Map<ResourceLocation, Integer> bytes, List<String> warnings) {
        static final State EMPTY = new State(Map.of(), Set.of(), Map.of(), List.of(), List.of(), Map.of(), Map.of(), Map.of(), List.of());
        Flags flagsFor(ResourceLocation id) { return flags.getOrDefault(id, Flags.DEFAULT); }
    }

    private final ICondition.IContext context;
    final Map<ResourceLocation, JsonElement> objects = new TreeMap<>();
    final Set<ResourceLocation> invalid = new HashSet<>();
    final Map<ResourceLocation, String> giftErrors = new TreeMap<>();
    final Set<ResourceLocation> skippedGifts = new HashSet<>();
    final Set<String> skippedPools = new HashSet<>();
    final List<String> errors = new ArrayList<>();
    final List<String> warnings = new ArrayList<>();
    final Map<ResourceLocation, Integer> bytes = new HashMap<>();
    private final Map<ResourceLocation, Integer> rawCounts = new HashMap<>();
    private final Map<ResourceLocation, Map<String, WritResources.Origin>> decisions = new HashMap<>();
    private final List<String> skipped = new ArrayList<>();
    private final Map<ResourceLocation, Flags> flags = new HashMap<>();
    private final Set<ResourceLocation> unmet = new HashSet<>();
    private final Map<ResourceLocation, WritResources.Origin> definitions = new HashMap<>();

    WritLayers(WritResources.Prepared resources, ICondition.IContext context) {
        this.context = context;
        resources.stacks().forEach((resource, stack) -> {
            String path = resource.getPath();
            if (path.startsWith("presets/")) {
                preset(resource, resource.withPath(path.substring("presets/".length())), stack);
            } else if (path.startsWith("loot/pools/") || path.startsWith("loot/sources/") || path.startsWith("loot/bosses/")
                    || path.startsWith(GiftData.PREFIX)) {
                firstMatching(resource, stack);
            } else {
                var top = stack.get(stack.size() - 1);
                if (top.read() != null) objects.put(resource, top.read());
                else errors.add(top.origin().toString());
            }
        });
    }

    WritResources.Origin definitionFor(ResourceLocation resource) { return definitions.get(resource); }

    State state() {
        return new State(Map.copyOf(flags), Set.copyOf(unmet), Map.copyOf(definitions), List.copyOf(skipped), List.copyOf(errors),
                Map.copyOf(decisions), Map.copyOf(rawCounts), Map.copyOf(bytes), List.copyOf(warnings));
    }

    private static JsonObject read(WritResources.Layer layer) {
        JsonElement value = layer.read();
        if (value == null) throw new IllegalArgumentException(layer.origin().error());
        return GsonHelper.convertToJsonObject(value, "definition");
    }

    private boolean matches(JsonObject json, String location) {
        if (json.has("condition")) throw new IllegalArgumentException("condition -> conditions");
        if (!json.has("conditions")) return true;
        String failed = null;
        // Parse every entry even if an earlier condition was false. Unknown types are errors.
        for (var entry : GsonHelper.getAsJsonArray(json, "conditions")) {
            var condition = CraftingHelper.getCondition(GsonHelper.convertToJsonObject(entry, "condition"));
            if (!condition.test(context) && failed == null) failed = condition.getID().toString();
        }
        if (failed != null) skipped.add(location + " conditions=false " + failed);
        return failed == null;
    }

    private void firstMatching(ResourceLocation resource, List<WritResources.Layer> stack) {
        boolean gift = resource.getPath().startsWith(GiftData.PREFIX);
        boolean pool = resource.getPath().startsWith("loot/pools/");
        for (int i = stack.size() - 1; i >= 0; i--) {
            var layer = stack.get(i);
            try {
                var json = read(layer);
                if (!matches(json, layer.origin().toString())) continue;
                definitions.put(resource, layer.origin());
                objects.put(resource, json);
                return;
            } catch (RuntimeException e) {
                errors.add(layer.origin() + ": " + e.getMessage());
                if (gift) giftErrors.put(GiftData.profession(resource), layer.origin() + ": " + e.getMessage());
                // Keep an invalid standalone pool from reviving a legacy global entry.
                if (pool) objects.put(resource, JsonNull.INSTANCE);
                return;
            }
        }
        if (gift) skippedGifts.add(GiftData.profession(resource));
        if (pool) skippedPools.add(resource.withPath(resource.getPath().substring("loot/pools/".length())).toString());
    }

    private static Boolean flag(JsonObject json, String name) {
        if (!json.has(name)) return null;
        var value = json.get(name);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())
            throw new IllegalArgumentException(name + ": expected boolean");
        return value.getAsBoolean();
    }

    private static void validateDeclaration(JsonObject json) {
        PresetChecks.validateFields(json);
        if ((!json.has("enabled") && !json.has("random_writ") && !json.has("hard_disabled"))
                || !Set.of("conditions", "enabled", "random_writ", "hard_disabled").containsAll(json.keySet()))
            throw new IllegalArgumentException("expected complete trade or strict state declaration: " + json.keySet());
    }

    private void preset(ResourceLocation resource, ResourceLocation id, List<WritResources.Layer> stack) {
        var provenance = new HashMap<String, WritResources.Origin>();
        Boolean enabled = null, random = null, hard = null;
        JsonObject definition = null;
        boolean skippedDefinition = false;
        for (int i = stack.size() - 1; i >= 0 && (definition == null || hard == null); i--) {
            var layer = stack.get(i);
            try {
                var json = read(layer);
                // A shadowed definition matters solely for its independent hard disable.
                if (definition != null && !json.has("hard_disabled")) continue;
                // A malformed condition already rejects this layer. Collect spelling hints only, never resolve items.
                if (definition == null && json.has("condition")) PresetChecks.validateFields(json);
                if (!matches(json, layer.origin().toString())) {
                    skippedDefinition |= json.has("trade");
                    continue;
                }
                Boolean h = flag(json, "hard_disabled");
                if (hard == null && h != null) {
                    hard = h;
                    provenance.put("hard_disabled", layer.origin());
                }
                if (definition != null) {
                    if (!json.has("trade")) {
                        validateDeclaration(json);
                        flag(json, "enabled");
                        flag(json, "random_writ");
                    }
                    continue;
                }
                Boolean e = flag(json, "enabled"), r = flag(json, "random_writ");
                if (enabled == null && e != null) { enabled = e; provenance.put("enabled", layer.origin()); }
                if (random == null && r != null) { random = r; provenance.put("random_writ", layer.origin()); }
                if (!json.has("trade")) {
                    validateDeclaration(json);
                    continue;
                }
                definitions.put(resource, layer.origin());
                definition = filterVariants(json, layer.origin());
                if (json.has("variants")) rawCounts.put(id, json.getAsJsonArray("variants").size());
            } catch (RuntimeException e) {
                invalid.add(id);
                errors.add(id + " " + layer.origin() + (definition == null ? ": " : " checking hard_disabled: ") + e.getMessage());
                return;
            }
        }
        if (definition == null) {
            if (skippedDefinition) unmet.add(id);
            else errors.add(id + ": missing base definition " + stack.get(stack.size() - 1).origin());
            return;
        }
        decisions.put(id, Map.copyOf(provenance));
        objects.put(resource, definition);
        flags.put(id, new Flags(!Boolean.FALSE.equals(enabled), !Boolean.FALSE.equals(random), Boolean.TRUE.equals(hard)));
    }

    private JsonObject filterVariants(JsonObject json, WritResources.Origin origin) {
        if (!json.has("variants")) return json;
        JsonArray variants = GsonHelper.getAsJsonArray(json, "variants");
        VariantRules.validateRaw(json);
        JsonObject result = new JsonObject();
        json.entrySet().forEach(entry -> result.add(entry.getKey(), entry.getValue()));
        JsonArray filtered = new JsonArray();
        for (int i = 0; i < variants.size(); i++) {
            String path = "variants[" + i + "]";
            try {
                var variant = GsonHelper.convertToJsonObject(variants.get(i), path);
                // Raw nulls were rejected above. Keep indices without parsing skipped trade data.
                if ((!variant.has("conditions") && !variant.has("condition"))
                        || matches(variant, origin + " " + path)) filtered.add(variant);
                else filtered.add(JsonNull.INSTANCE);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(path + ".conditions: " + e.getMessage(), e);
            }
        }
        result.add("variants", filtered);
        return result;
    }
}
