package ke.writ;

import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PresetFieldDiagnosticsTest {
    @Test void reportsIgnoredFieldsWithLocationWithoutRemovingThem() {
        var json = JsonParser.parseString("""
                {"pool":"n", "allowed_profession":["minecraft:farmer"], "loot_mode":["TRADE"],
                 "trade":{"cost_a":{}, "max_use":4},
                 "dynamic_result":{"tag":"minecraft:logs", "exclude_tags":"writ:blocked"},
                 "extension_metadata": {"purpose":"example"}}
                """).getAsJsonObject();
        assertEquals(List.of("allowed_profession", "extension_metadata", "loot_mode", "trade.max_use", "dynamic_result.exclude_tags"), PresetChecks.unknownFields(json));
        assertEquals("example", json.getAsJsonObject("extension_metadata").get("purpose").getAsString());
    }

    @Test void normalizeNegativeZero() {
        var json = JsonParser.parseString("{\"price_multiplier\":-0.0}").getAsJsonObject();
        assertEquals("0.0", Float.toString(PresetChecks.multiplier(json, 1)));
    }

    @Test void exactPathsAndCorrections() {
        var json = JsonParser.parseString("""
                {"condition":[],"weight":1,"weigth":1,"pools":"n","disabled":false,"random_disabled":true,"villager_xp":2,
                 "trade":{"sources":[],"price_multiplayer":0,"cost_a":{"amount":3,"count":1}},
                 "dynamic_result":{"excluded_tag":"demo:x"},
                 "variants":[{"id":"v","enabled":false,"trade":{"costA":{},"costB":{},"results":{},"villager_xp":1,"cost_b":{"cout":1}}}]}
                """).getAsJsonObject();
        String message = assertThrows(IllegalArgumentException.class,
                () -> PresetChecks.validateFields(json)).getMessage();
        for (String expected : List.of("weigth -> weight", "pools -> pool", "disabled -> enabled (invert boolean)",
                "random_disabled -> random_writ (invert boolean)", "villager_xp -> trade.villager_xp",
                "trade.sources -> sources", "trade.price_multiplayer -> trade.price_multiplier",
                "trade.cost_a.amount -> trade.cost_a.count", "dynamic_result.excluded_tag -> dynamic_result.exclude_tag",
                "condition -> conditions", "variants[0].trade.costA -> variants[0].trade.cost_a",
                "variants[0].trade.costB -> variants[0].trade.cost_b", "variants[0].trade.results -> variants[0].trade.result",
                "variants[0].trade.villager_xp -> variants[0].villager_xp",
                "variants[0].trade.cost_b.cout -> variants[0].trade.cost_b.count"))
            assertTrue(message.contains(expected), expected);
    }

    @Test void extensionsAreOpaqueAndUnknownNamesOnlyWarn() {
        var json = JsonParser.parseString("""
                {"metadata":{"weights":2},"trade":{"result":{"item":"demo:x","nbt":{"counts":1},"hint":1}},
                 "dynamic_result":{"extra":true}}
                """).getAsJsonObject();
        PresetChecks.validateFields(json);
        assertEquals(List.of("metadata", "dynamic_result.extra", "trade.result.hint"), PresetChecks.unknownFields(json));
    }

    @Test void numbersMustBeExactAndInRange() {
        var json = new com.google.gson.JsonObject();
        assertEquals(8, PresetChecks.integer(json, "max_uses", 8));
        for (String value : List.of("null", "-1", "2147483648", "1.5", "true", "'1'", "1e99")) {
            json.add("max_uses", JsonParser.parseString(value));
            assertThrows(IllegalArgumentException.class,
                    () -> PresetChecks.integer(json, "max_uses", 8), value);
        }
        for (String value : List.of("null", "-1e-90", "'0'", "1e99", "false")) {
            json.add("price_multiplier", JsonParser.parseString(value));
            assertThrows(IllegalArgumentException.class,
                    () -> PresetChecks.multiplier(json, 0.05f), value);
        }
    }
}
