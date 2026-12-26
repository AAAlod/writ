package ke.writ;

import com.google.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SourceDataTest {
    private com.google.gson.JsonObject json(String value) { return JsonParser.parseString(value).getAsJsonObject(); }
    @Test void validatesSingleAndMultipleTableFields() {
        assertEquals(List.of("minecraft:chests/a"), SourceData.tables(json("{\"loot_table\":\"minecraft:chests/a\"}")));
        assertEquals(List.of("minecraft:chests/a", "minecraft:chests/b"), SourceData.tables(json("{\"loot_tables\":[\"minecraft:chests/a\",\"minecraft:chests/b\"]}")));
        for (String bad : List.of("{}", "{\"loot_table\":\"a\",\"loot_tables\":[\"b\"]}", "{\"loot_tables\":[]}", "{\"loot_tables\":[3]}", "{\"loot_tables\":[\"minecraft:a\",\"minecraft:a\"]}"))
            assertThrows(IllegalArgumentException.class, () -> SourceData.tables(json(bad)), bad);
        assertThrows(IllegalArgumentException.class, () -> SourceData.validateBossFields(json("{\"entities\":[\"minecraft:wither\"]}")));
    }
    @Test void rejectsInvalidInheritanceAndRetainsLegacyDefault() {
        assertTrue(PoolData.inheritGlobalWeights(json("{}")));
        assertFalse(PoolData.inheritGlobalWeights(json("{\"inherit_global_weights\":false}")));
        assertThrows(IllegalArgumentException.class, () -> PoolData.inheritGlobalWeights(json("{\"inherit_global_weights\":\"false\"}")));
        assertThrows(IllegalArgumentException.class, () -> PoolData.inheritGlobalWeights(json("{\"inherit_global_weights\":null}")));
    }
    @Test void sourceModesAreStrictAndAppendNeverRolls() {
        var base = json("{'contract_drop_chance':0.5}");
        assertTrue(SourceData.parse("x:b", "t", base, java.util.Set.of()).inheritGlobalWeights());
        base.addProperty("mode", "independent");
        assertFalse(SourceData.parse("x:i", "t", base, java.util.Set.of()).inheritGlobalWeights());
        base.addProperty("inherit_global_weights", true);
        assertTrue(SourceData.parse("x:i", "t", base, java.util.Set.of()).inheritGlobalWeights());
        for (String bad : List.of("{'mode':'append','contract_drop_chance':0}", "{'mode':'append','inherit_global_weights':true}",
                "{'mode':'append','pool_weights':{'n':-1}}", "{'mode':'independent'}", "{'mode':'Base','contract_drop_chance':1}",
                "{'mode':null,'contract_drop_chance':1}", "{'mode':'append','pool_weights':{'r':2147483648}}"))
            assertThrows(RuntimeException.class, () -> SourceData.parse("x:a", "t", json(bad), java.util.Set.of()), bad);
    }
}
