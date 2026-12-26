package ke.writ;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

final class VariantRules {
    static final int MAX_RAW_VARIANTS = 65_536;
    static final int MAX_OPTIONS = 16_384;
    private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,128}");

    // Validate the original array before conditions can hide a duplicate or a mixed definition.
    static void validateRaw(JsonObject json) {
        if (!json.has("variants")) return;
        var entries = GsonHelper.getAsJsonArray(json, "variants");
        if (entries.size() > MAX_RAW_VARIANTS)
            throw new IllegalArgumentException("variants: raw count " + entries.size() + " exceeds " + MAX_RAW_VARIANTS);
        if (entries.size() > 0 && json.has("dynamic_result"))
            throw new IllegalArgumentException("dynamic_result cannot be combined with nonempty variants");
        var ids = new HashSet<String>();
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            if (!entry.isJsonObject()) throw new IllegalArgumentException("variants[" + i + "]: expected object");
            var value = entry.getAsJsonObject().get("id");
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
                throw new IllegalArgumentException("variants[" + i + "].id: expected string");
            String id = value.getAsString();
            if (!ID.matcher(id).matches() || id.equals("default") || !ids.add(id))
                throw new IllegalArgumentException("variants[" + i + "].id: invalid or duplicate " + id);
        }
    }

    static List<VariantNet.Option> filter(List<VariantNet.Option> choices, String text) {
        String query = text.strip().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return choices;
        List<VariantNet.Option> results = new ArrayList<>();
        for (var option : choices) {
            if (contains(option.name().getString(), query) || contains(option.id(), query)
                    || matchesItem(option.result(), query)
                    || matchesItem(option.costA(), query) || matchesItem(option.costB(), query)) {
                results.add(option);
            }
        }
        return results;
    }

    private static boolean matchesItem(ItemStack stack, String query) {
        if (stack.isEmpty()) return false;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return contains(stack.getHoverName().getString(), query) || (id != null && contains(id.toString(), query));
    }

    private static boolean contains(String value, String query) {
        return value.toLowerCase(Locale.ROOT).contains(query);
    }

    static boolean canConfirm(int matches, boolean keyboard, boolean searchFocused) {
        return matches > 0 && (!keyboard || !searchFocused);
    }

    static int filteredScroll(int selectedIndex, int matches, int rows) {
        return Math.max(0, Math.min(selectedIndex, matches - rows));
    }

    static boolean canRequest(boolean normal, CompoundTag tag, int count) {
        return normal && count > 0 && tag != null && tag.contains("preset_id", Tag.TAG_STRING)
                && !tag.getString("preset_id").isBlank() && tag.getString("preset_id").length() <= 256
                && (!tag.contains("contract_version") || (tag.contains("contract_version", Tag.TAG_INT) && tag.getInt("contract_version") == PresetChecks.CONTRACT_VERSION))
                && (!tag.contains("selected_variant", Tag.TAG_STRING) || tag.getString("selected_variant").length() <= 32767);
    }
    static String selected(CompoundTag tag) { return tag.contains("selected_variant", Tag.TAG_STRING) ? tag.getString("selected_variant") : ""; }
}
