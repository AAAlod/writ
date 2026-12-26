package ke.writ;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.resources.*;
import net.minecraftforge.gametest.*;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class ResourceLayerGameTests {
    private static final ResourceLocation FILE = ResourceLocation.parse("probe:writs/presets/sample.json");
    private static final String ENTRY = "data/probe/" + FILE.getPath();
    private static final String META = "{\"pack\":{\"pack_format\":15,\"description\":\"probe\"}}";

    record Fixture(Path root) {
        void folder(String name, String content) throws IOException {
            Path pack = root.resolve(name);
            Files.createDirectories(pack.resolve(ENTRY).getParent());
            Files.writeString(pack.resolve("pack.mcmeta"), META);
            Files.writeString(pack.resolve(ENTRY), content);
        }

        void middle(String content) throws IOException {
            try (var zip = new ZipOutputStream(Files.newOutputStream(root.resolve("middle.zip")))) {
                for (var e : Map.of("pack.mcmeta", META, ENTRY, content, ENTRY.replace("probe/", "other/"), trade(4)).entrySet()) {
                    zip.putNextEntry(new ZipEntry(e.getKey()));
                    zip.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
            }
        }

        MultiPackResourceManager open(String... names) {
            var packs = new ArrayList<PackResources>();
            for (String name : names) {
                if (name.equals("middle")) packs.add(new FilePackResources(name, root.resolve("middle.zip").toFile(), false));
                else packs.add(new PathPackResources(name, root.resolve(name), false));
            }
            return new MultiPackResourceManager(PackType.SERVER_DATA, packs);
        }
    }

    private static final ResourceLocation ID = ResourceLocation.parse("probe:presets/sample");
    private static final ResourceLocation PRESET = ResourceLocation.parse("probe:sample");

    static String trade(int price) {
        return """
                {"pool":"n","weight":1,"trade":{"cost_a":{"item":"minecraft:emerald","count":%d},
                "result":{"item":"minecraft:apple","count":1},"max_uses":2,"villager_xp":1,"price_multiplier":0.05}}
                """.formatted(price);
    }

    private static void verifyReload(GameTestHelper h, Fixture f) throws IOException {
        var presets = new Presets();
        f.folder("low", trade(1));
        f.folder("high", trade(3).replaceFirst("[{]", "{\"hard_disabled\":false,"));
        var pool = f.root.resolve("low/data/writ/writs/loot/pools/n.json");
        Files.createDirectories(pool.getParent());
        Files.writeString(pool, "{\"weight\":1,\"kind\":\"rarity\",\"label\":\"N\"}");
        try (var manager = f.open("low", "middle", "high")) {
            ReloadBaselineGameTests.load(presets, manager);
            var s = presets.currentSnapshot();
            h.assertTrue(s.presets().get(PRESET).costA().getCount() == 3, "shadowed error changed winner");
            h.assertTrue(s.presets().get(ResourceLocation.parse("other:sample")).costA().getCount() == 4,
                    "second namespace lost");
            var layers = s.origins().get(ID);
            h.assertTrue(layers.size() == 3 && layers.get(1).pack().equals("middle")
                    && layers.get(1).file().equals(FILE) && layers.get(1).layer() == 2
                    && layers.get(1).error() == null, "hidden layer was opened or lost");
            var probe = WritResources.prepare(manager);
            var middle = probe.stacks().get(ID).get(1);
            h.assertTrue(middle.read() == null && middle.origin().error().contains("line")
                    && middle.origin().pack().equals("middle"), "cannot diagnose a required lower layer");
        }
        try (var manager = f.open("low", "middle")) {
            var before = presets.currentSnapshot();
            var aborted = ReloadBaselineGameTests.reload(presets, manager, true);
            h.assertTrue(aborted.isCompletedExceptionally() && presets.currentSnapshot() == before,
                    "interrupted reload published changes");
            ReloadBaselineGameTests.load(presets, manager);
            h.assertFalse(presets.currentSnapshot().presets().containsKey(PRESET), "fell back or retained stale value");
            var active = presets.currentSnapshot().origins().get(ID);
            h.assertTrue(active.size() == 2 && active.get(1).error() != null, "stale layer metadata");
        }
        f.middle(trade(2));
        try (var manager = f.open("low", "middle")) {
            ReloadBaselineGameTests.load(presets, manager);
            h.assertTrue(presets.currentSnapshot().presets().get(PRESET).costA().getCount() == 2, "repair ignored");
        }
        try (var manager = f.open("high", "middle", "low")) {
            ReloadBaselineGameTests.load(presets, manager);
            h.assertTrue(presets.currentSnapshot().presets().get(PRESET).costA().getCount() == 1, "reorder ignored");
        }
    }

    private static void verifyShorthand(GameTestHelper h, Fixture f) throws IOException {
        var presets = new Presets();
        String definition = """
                {"trade":{"cost_a":"minecraft:emerald","result":"minecraft:apple"},
                 "variants":[{"id":"training","villager_xp":30,"price_multiplier":0,"max_uses":3}]}
                """;
        f.folder("high", definition);
        try (var manager = f.open("low", "high")) {
            ReloadBaselineGameTests.load(presets, manager);
            var snapshot = presets.currentSnapshot();
            var p = snapshot.presets().get(PRESET);
            h.assertTrue(p.weight() == 0 && p.rarity().equals("writ:n") && snapshot.candidates().isEmpty(),
                    "default trade entered weighted selection");
            var contract = presets.contractFor(snapshot, PRESET.toString());
            var villager = h.spawn(net.minecraft.world.entity.EntityType.VILLAGER, new net.minecraft.core.BlockPos(1, 1, 1));
            var base = presets.offer(contract, villager);
            h.assertTrue(base.getMaxUses() == 8 && base.getXp() == 1 && base.getPriceMultiplier() == 0.05f, "bad defaults");
            h.assertTrue(Presets.selectVariant(snapshot, p, contract, "training"), "selection failed");
            var offer = presets.offer(contract, villager);
            h.assertTrue(offer.getMaxUses() == 3 && offer.getXp() == 30 && offer.getPriceMultiplier() == 0,
                    "selected parameters lost");
            var saved = contract.copy();
            f.folder("high", definition.replace("villager_xp", "villager_exp"));
            ReloadBaselineGameTests.load(presets, manager);
            h.assertTrue(presets.currentSnapshot().invalidPresets().contains(PRESET) && presets.offer(contract, villager) == null,
                    "invalid field silently ignored or lower layer used");
            f.folder("high", definition);
            ReloadBaselineGameTests.load(presets, manager);
            h.assertTrue(presets.offer(contract, villager).getXp() == 30 && saved.getTag().equals(contract.getTag())
                    && offer.getXp() == 30, "repair lost selection or changed held item");
        }
    }

    @GameTest(template = "empty")
    public static void packPriority(GameTestHelper h) throws IOException {
        var f = new Fixture(Files.createTempDirectory(Path.of("."), "writ-layer-"));
        try {
            f.folder("low", "{}");
            f.middle("{");
            f.folder("high", "{\"weight\":2}");
            try (var manager = f.open("low", "middle", "high")) {
                var stacks = manager.listResourceStacks("writs", id -> id.getPath().endsWith(".json"));
                h.assertTrue(stacks.size() == 2 && stacks.get(ResourceLocation.fromNamespaceAndPath("other", FILE.getPath())).size() == 1,
                        "namespaces merged");
                h.assertTrue(stacks.get(FILE).stream().map(Resource::sourcePackId).toList().equals(List.of("low", "middle", "high")),
                        "unexpected list order");
                h.assertTrue(manager.getResource(FILE).orElseThrow().sourcePackId().equals("high"), "wrong winner");
                try (var reader = stacks.get(FILE).get(1).openAsReader()) {
                    JsonParser.parseReader(reader);
                    h.fail("middle JSON should fail");
                } catch (JsonParseException expected) {
                    h.assertTrue(expected.getMessage().contains("line"), "missing error location");
                }
            }
            try (var manager = f.open("low", "middle")) {
                h.assertTrue(manager.getResource(FILE).orElseThrow().sourcePackId().equals("middle"), "stale high layer");
            }
            try (var manager = f.open("high", "middle", "low")) {
                h.assertTrue(manager.getResource(FILE).orElseThrow().sourcePackId().equals("low"), "reorder ignored");
            }
            verifyReload(h, f);
            verifyShorthand(h, f);
            for (String path : List.of("loot/pools", "loot/bosses", "loot/sources", "hero_gifts", "chaos")) {
                for (String pack : List.of("high", "low")) {
                    Path file = f.root.resolve(pack + "/data/probe/writs/" + path + "/sample.json");
                    Files.createDirectories(file.getParent());
                    Files.writeString(file, "{}");
                }
            }
            var meta = JsonParser.parseString(META).getAsJsonObject();
            meta.add("filter", JsonParser.parseString("""
                    {"block":[{"namespace":"probe","path":"writs/presets/.*"}]}
                    """));
            Files.writeString(f.root.resolve("high/pack.mcmeta"), meta.toString());
            try (var manager = f.open("low", "middle", "high")) {
                var prepared = WritResources.prepare(manager);
                for (String path : List.of("loot/pools", "loot/bosses", "loot/sources", "hero_gifts", "chaos", "presets")) {
                    var layers = prepared.stacks().get(ResourceLocation.parse("probe:" + path + "/sample"));
                    int count = path.equals("chaos") || path.equals("presets") ? 1 : 2;
                    h.assertTrue(layers.size() == count && layers.get(count - 1).origin().pack().equals("high"),
                            "wrong stack for " + path);
                }
                var stack = manager.listResourceStacks("writs", id -> true).get(FILE);
                h.assertTrue(stack.size() == 1 && stack.get(0).sourcePackId().equals("high"), "blocked packs visible");
            }
        } finally {
            try (var files = Files.walk(f.root)) {
                for (var file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
        h.succeed();
    }
}
