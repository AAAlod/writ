package ke.writ;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class ChaosTagGameTests {
    private static void put(Path root, String path, String json) {
        try {
            Path file = root.resolve(path);
            Files.createDirectories(file.getParent());
            Files.writeString(file, json.replace((char) 39, '"'));
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static void tag(Path root, String name, boolean replace, String values) {
        put(root, "data/writ/tags/items/" + name + ".json", "{'replace':" + replace + ",'values':[" + values + "]}");
    }

    private static void check(GameTestHelper h, List<String> payment, List<String> result) {
        var chaos = Presets.INSTANCE.currentSnapshot().chaos();
        h.assertTrue(chaos.size() == payment.size() && chaos.resultSize() == result.size(),
                "unexpected chaos sizes " + chaos.size() + "/" + chaos.resultSize() + " expected " + payment + "/" + result);
        if (payment.isEmpty() || result.isEmpty()) {
            h.assertTrue(chaos.sample(bound -> 0).isEmpty(), "empty side produced a trade");
            return;
        }
        for (int i = 0; i < Math.max(payment.size(), result.size()); i++) {
            int index = i;
            var pair = chaos.sample(bound -> index % bound).orElseThrow();
            h.assertTrue(pair.payment().equals("minecraft:" + payment.get(i % payment.size()))
                    && pair.result().equals("minecraft:" + result.get(i % result.size())), "unexpected pair " + pair);
        }
    }

    @GameTest(template = "empty")
    public static void brokenConfigDoesNotOpenPools(GameTestHelper h) throws IOException {
        try (var f = new LifecycleGameTests.Packs()) {
            String path = "writ/writs/chaos/config";
            String trade = ResourceLayerGameTests.trade(8);
            f.file(0, path, "{'payment_allow':['minecraft:apple'],'result_allow':['minecraft:apple']}");
            f.file(1, path, "{");
            var broken = f.load(trade, trade).chaos();
            h.assertTrue(broken.size() == 0 && broken.resultSize() == 0, "broken override reopened chaos");
            var restored = f.load(trade).chaos();
            h.assertTrue(restored.size() == 1 && restored.resultSize() == 1
                    && restored.sample(n -> 0).orElseThrow().equals(new ChaosSampler.Pair("minecraft:apple", "minecraft:apple")),
                    "lower config not restored after removal");
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 900, batch = "isolated_chaosTags")
    public static void twoPacksAndHeldWrit(GameTestHelper h) throws IOException {
        var server = h.getLevel().getServer();
        var repo = server.getPackRepository();
        var original = List.copyOf(repo.getSelectedIds());
        var packs = new ArrayList<>(original);
        var root = server.getWorldPath(LevelResource.ROOT).resolve("datapacks");
        var low = Files.createTempDirectory(root, "writ-low-");
        var high = Files.createTempDirectory(root, "writ-high-");
        var before = Presets.INSTANCE.currentSnapshot().chaos();
        var player = h.makeMockSurvivalPlayer();
        var held = new ItemStack(Writ.CHAOS.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FARMER));
        villager.setVillagerXp(1);
        var offers = villager.getOffers();
        int count = offers.size();
        TestRestore.Action restore = () -> {
            repo.setSelected(original);
            for (var pack : List.of(low, high)) {
                try (var files = Files.walk(pack)) {
                    for (var file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
                }
            }
            repo.reload();
        };
        TestRestore.Action verify = () -> {
            var after = Presets.INSTANCE.currentSnapshot().chaos();
            h.assertTrue(after.size() == before.size() && after.resultSize() == before.resultSize()
                    && after.sample(n -> 0).equals(before.sample(n -> 0)), "tag removal did not restore pools");
            h.assertTrue(offers.size() == count + 1 && offers.get(count).getBaseCostA().is(Items.APPLE)
                    && offers.get(count).getResult().is(Items.BREAD), "reload rewrote signed offer");
        };
        try {
            for (var pack : List.of(low, high)) {
                put(pack, "pack.mcmeta", "{'pack':{'description':'test','pack_format':15}}");
                packs.add("file/" + pack.getFileName());
            }
            String allow = "['minecraft:apple','minecraft:bread','minecraft:stone','minecraft:coal','minecraft:gold_ingot','minecraft:jigsaw']";
            String config = "data/writ/writs/chaos/config.json";
            put(low, config, "{'payment_allow':[],'result_allow':[]}");
            put(high, config, "{'exclude':['minecraft:gold_ingot'],'payment_allow':" + allow + ",'result_allow':" + allow + "}");
            tag(low, "chaos_exclusions", false, "'#minecraft:coals',{'id':'absent:optional','required':false}");
            tag(high, "chaos_exclusions", false, "'minecraft:stone','minecraft:stone'");
            tag(low, "chaos_payment_exclusions", false, "'minecraft:bread'");
            tag(low, "chaos_result_exclusions", false, "'minecraft:apple'");
            tag(high, "chaos_payment_exclusions", false, "'minecraft:apple'");
            repo.reload();
            server.reloadResources(packs).thenComposeAsync(unused -> {
                check(h, List.of(), List.of("bread"));
                Writ.sign(player, villager, held, InteractionHand.MAIN_HAND);
                h.assertTrue(held.getCount() == 2 && offers.size() == count, "empty payment consumed writ");
                tag(high, "chaos_payment_exclusions", true, "'minecraft:bread'");
                tag(high, "chaos_result_exclusions", false, "'minecraft:bread'");
                return server.reloadResources(packs);
            }, server).thenComposeAsync(unused -> {
                check(h, List.of("apple"), List.of());
                Writ.sign(player, villager, held, InteractionHand.MAIN_HAND);
                h.assertTrue(held.getCount() == 2 && offers.size() == count, "empty result consumed writ");
                tag(high, "chaos_result_exclusions", false, "");
                return server.reloadResources(packs);
            }, server).thenComposeAsync(unused -> {
                check(h, List.of("apple"), List.of("bread"));
                Writ.sign(player, villager, held, InteractionHand.MAIN_HAND);
                h.assertTrue(held.getCount() == 1 && offers.size() == count + 1, "held writ did not use recovered pools");
                tag(high, "chaos_exclusions", true, "");
                return server.reloadResources(packs);
            }, server).thenComposeAsync(unused -> {
                check(h, List.of("apple", "coal", "stone"), List.of("bread", "coal", "stone"));
                // A missing required entry invalidates this tag through the vanilla tag loader.
                // Other tags, legacy exclusions and hard denies still apply.
                tag(high, "chaos_exclusions", true, "'absent:required_probe'");
                return server.reloadResources(packs);
            }, server).thenComposeAsync(unused -> {
                check(h, List.of("apple", "coal", "stone"), List.of("bread", "coal", "stone"));
                tag(high, "chaos_exclusions", true, "{'id':'writ:resonance_device','required':false}");
                boolean integrated = net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(
                        net.minecraft.resources.ResourceLocation.parse("writ:resonance_device"));
                String allowed = integrated ? "['minecraft:stone','writ:resonance_device']" : "['minecraft:stone']";
                put(high, config, "{'exclude':[],'payment_allow':" + allowed + ",'result_allow':" + allowed + "}");
                return server.reloadResources(packs);
            }, server).thenComposeAsync(unused -> {
                check(h, List.of("stone"), List.of("stone"));
                put(high, config, "{'exclude':false}");
                return server.reloadResources(packs);
            }, server).thenAcceptAsync(unused -> check(h, List.of(), List.of()), server)
                    .whenCompleteAsync((unused, failure) -> TestRestore.finish(h, restore, verify, failure), server);
        } catch (Throwable e) { TestRestore.finish(h, restore, verify, e); }
    }
}
