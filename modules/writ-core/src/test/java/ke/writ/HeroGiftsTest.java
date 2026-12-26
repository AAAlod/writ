package ke.writ;

import org.junit.jupiter.api.Test;
import java.util.List;
import com.google.gson.JsonParser;

import static ke.writ.HeroGifts.GiftAction.*;
import static org.junit.jupiter.api.Assertions.*;

class HeroGiftsTest {
    @Test void defaultDistribution() {
        for (int roll = 0; roll < 100; roll++)
            assertEquals(roll < 2 ? CHAOS : roll < 10 ? RANDOM : ORIGINAL,
                    HeroGifts.decide(roll, 8, 2, true, true), "roll " + roll);
    }

    @Test void percentageBoundaries() {
        for (int roll = 0; roll < 100; roll++) {
            assertEquals(RANDOM, HeroGifts.decide(roll, 100, 0, true, true));
            assertEquals(CHAOS, HeroGifts.decide(roll, 0, 100, true, true));
            assertEquals(roll < 50 ? CHAOS : RANDOM, HeroGifts.decide(roll, 50, 50, true, true));
            assertEquals(ORIGINAL, HeroGifts.decide(roll, 0, 0, true, true));
        }
    }

    @Test void unavailableBranchesKeepOriginal() {
        for (int roll = 0; roll < 100; roll++) {
            assertEquals(roll >= 2 && roll < 10 ? RANDOM : ORIGINAL,
                    HeroGifts.decide(roll, 8, 2, false, true));
            assertEquals(roll < 2 ? CHAOS : ORIGINAL,
                    HeroGifts.decide(roll, 8, 2, true, false));
            assertEquals(ORIGINAL, HeroGifts.decide(roll, 8, 2, false, false));
        }
    }

    @Test void invalidArgumentsKeepOriginal() {
        assertEquals(ORIGINAL, HeroGifts.decide(0, 3, 98, true, true));
        assertEquals(ORIGINAL, HeroGifts.decide(0, -1, 2, true, true));
        assertEquals(ORIGINAL, HeroGifts.decide(0, 8, -1, true, true));
        assertEquals(ORIGINAL, HeroGifts.decide(-1, 8, 2, true, true));
        assertEquals(ORIGINAL, HeroGifts.decide(100, 8, 2, true, true));
        assertEquals(ORIGINAL, HeroGifts.decide(0, Integer.MAX_VALUE, Integer.MAX_VALUE, true, true));
    }

    private static GiftData.Mapping parse(String json) {
        return GiftData.parse(JsonParser.parseString(json).getAsJsonObject(), id -> id.getNamespace().equals("minecraft"));
    }

    @Test void mappingsAreCompleteAndStrict() {
        assertFalse(parse("{'enabled':false}").enabled());
        assertEquals(List.of("minecraft:a", "minecraft:b"), parse("{'loot_tables':['a','b']}").tables());
        for (String bad : List.of("{}", "{'enabled':true}", "{'random_percent':25}", "{'enabled':'false'}",
                "{'loot_table':'a','profession':'farmer'}", "{'loot_table':'a','loot_tables':['b']}",
                "{'loot_tables':[]}", "{'loot_tables':['a','minecraft:a']}", "{'loot_tables':['a',false]}",
                "{'loot_table':'absent:table'}", "{'loot_table':null}", "{'loot_table':'a','enabld':true}"))
            assertThrows(RuntimeException.class, () -> parse(bad), bad);
        for (String bad : List.of("-1", "100.01", "null", "'2'", "true", "1e400", "'NaN'", "'Infinity'"))
            assertThrows(IllegalArgumentException.class, () -> parse("{'loot_table':'a','chaos_percent':" + bad + "}"), bad);
    }

    @Test void decimalIntervalsAreExclusiveAndUnavailablePrizesKeepTheGift() {
        var global = new Writ.HeroGiftParams(true, 8, 2, true);
        var rates = parse("{'loot_table':'a','random_percent':7.5,'chaos_percent':0.5}").resolve(global);
        assertFalse(rates.integral());
        assertEquals(CHAOS, HeroGifts.decide(0.499, rates, true, true));
        assertEquals(RANDOM, HeroGifts.decide(0.5, rates, true, true));
        assertEquals(RANDOM, HeroGifts.decide(7.999, rates, true, true));
        assertEquals(ORIGINAL, HeroGifts.decide(8.0, rates, true, true));
        assertEquals(ORIGINAL, HeroGifts.decide(0.3, rates, false, true));
        assertEquals(ORIGINAL, HeroGifts.decide(0.5, rates, true, false));
        assertEquals(ORIGINAL, HeroGifts.decide(Double.NaN, rates, true, true));
        var full = parse("{'loot_table':'a','random_percent':99.9,'chaos_percent':0.1}").resolve(global);
        assertTrue(full.valid());
        assertEquals(RANDOM, HeroGifts.decide(Math.nextDown(100.0), full, true, true));
        assertFalse(parse("{'loot_table':'a','random_percent':99.90000000000000001,'chaos_percent':0.1}").resolve(global).valid());
    }

    @Test void individualOverridesReportBothSourcesWithoutClamping() {
        var global = new Writ.HeroGiftParams(true, 8, 2, true);
        var one = parse("{'loot_table':'a','random_percent':95}");
        var two = parse("{'loot_table':'a','chaos_percent':92.0}");
        assertTrue(one.resolve(global).integral());
        assertEquals(97, one.resolve(global).total().intValueExact());
        assertEquals(100, two.resolve(global).total().intValueExact());
        String error = one.rateError(new Writ.HeroGiftParams(true, 8, 10, true));
        assertTrue(error.contains("95 (mapping)") && error.contains("10 (global)") && error.contains("105"));
        assertFalse(one.resolve(new Writ.HeroGiftParams(true, 8, 10, true)).valid());
    }
}
