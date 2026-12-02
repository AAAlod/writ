package ke.writ;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class StitchedDollLootTest {
    @Test void builtInSourcesUseTheirDocumentedOdds() throws IOException {
        assertChance("witch", 0.01);
        assertChance("mansion", 0.50);
    }

    private static void assertChance(String source, double expected) throws IOException {
        var path = TestSourcePaths.projectFile("src/main/resources/data/writ/loot_modifiers/stitched_doll_" + source + ".json");
        try (var reader = Files.newBufferedReader(path)) {
            var conditions = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("conditions");
            var randomChance = conditions.asList().stream().map(element -> element.getAsJsonObject())
                    .filter(condition -> "minecraft:random_chance".equals(condition.get("condition").getAsString()))
                    .toList();
            assertEquals(1, randomChance.size(), source);
            assertEquals(expected, randomChance.get(0).get("chance").getAsDouble(), source);
        }
    }
}
