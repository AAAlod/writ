package ke.writ;

import com.mojang.authlib.GameProfile;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.gametest.*;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class AdminGameTests {
    static final class Output implements CommandSource {
        final List<Component> messages = new ArrayList<>();
        public boolean acceptsSuccess() { return true; }
        public boolean acceptsFailure() { return true; }
        public boolean shouldInformAdmins() { return false; }
        public void sendSystemMessage(Component c) { messages.add(c); }
        String json() { return messages.stream().map(Component.Serializer::toJson).toList().toString(); }
        int run(CommandSourceStack source, String command) {
            messages.clear();
            return source.getServer().getCommands().performPrefixedCommand(source.withSource(this), "writ " + command);
        }
    }

    static List<String> suggestions(CommandSourceStack src, String command) {
        var d = src.getServer().getCommands().getDispatcher();
        return d.getCompletionSuggestions(d.parse("writ " + command, src)).join().getList().stream().map(s -> s.getText()).toList();
    }

    static ServerPlayer player(GameTestHelper h, String name) {
        var player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        var pos = h.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(pos.getX(), pos.getY(), pos.getZ());
        return player;
    }

    @GameTest(template = "empty")
    public static void inspectCommands(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var console = server.createCommandSourceStack().withPermission(2);
        var p = player(h, "admin");
        var src = console.withEntity(p);
        var out = new Output();
        var s = Presets.INSTANCE.currentSnapshot();
        var writ = Presets.INSTANCE.contractFor(s, "writ:wool_supply");
        p.setItemInHand(InteractionHand.MAIN_HAND, writ);
        var broken = writ.copy();
        broken.getTag().putInt("display_snapshot", 0);
        broken.getTag().putString("selected_variant", "removed");
        p.setItemInHand(InteractionHand.OFF_HAND, broken);
        var before = p.getInventory().save(new net.minecraft.nbt.ListTag()).copy();
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
        var offers = villager.getOffers().createTag().copy();
        p.getRandom().setSeed(1213);
        var expected = p.getRandom().nextLong();
        p.getRandom().setSeed(1213);
        for (var command : List.of("inspect wool_supply orange", "stats", "inspect chaos stone"))
            h.assertTrue(out.run(src.withPermission(1), command) == 0, "permission leak " + command);
        for (var command : List.of("stats", "stats presets", "stats variants", "stats sources", "stats gifts", "stats pools",
                "stats chaos", "stats errors", "stats warnings", "stats skipped", "inspect gift farmer", "inspect pool r",
                "inspect source simple_dungeon", "inspect boss wither", "inspect table chests/simple_dungeon",
                "inspect entity wither", "inspect log_supply minecraft:oak_log", "inspect wool_supply page 2")) {
            h.assertTrue(out.run(console, command) == 1 && !out.messages.isEmpty() && out.messages.size() <= 11,
                    "console " + command + " " + out.json());
        }
        h.assertTrue(out.run(src, "inspect wool_supply orange") == 1, "explicit variant");
        String json = out.json();
        for (String text : List.of("minecraft:orange_wool", "inherited", "max_uses", "copy_to_clipboard", "run_command",
                "show_text", "suggest_command", "/writ give @s writ:wool_supply variant orange", "/writ inspect wool_supply orange page 2", "data/writ/writs/presets/wool_supply.json"))
            h.assertTrue(json.contains(text), "missing " + text + " " + json);
        h.assertFalse(json.contains("run_command\",\"value\":\"/writ give"), "click performed write");
        h.assertTrue(out.run(src, "inspect chaos command_block") == 1 && out.json().contains("hard"), "hard deny");
        h.assertTrue(out.run(src, "inspect hand") == 1 && out.json().contains("snapshot_v2"), "main");
        h.assertTrue(out.run(src, "inspect hand player @s offhand") == 1 && out.json().contains("invalid_choice")
                && out.json().contains("snapshot_invalid"), "offhand " + out.json());
        h.assertTrue(out.run(console, "inspect hand") == 0 && out.run(src, "inspect wool_supply removed") == 0
                && out.run(src, "stats presets page 999") == 0, "invalid command accepted");
        h.assertTrue(suggestions(src, "inspect wool_supply or").contains("orange")
                && suggestions(src, "inspect chaos ").size() <= 64, "suggestions");
        h.assertTrue(before.equals(p.getInventory().save(new net.minecraft.nbt.ListTag())) && p.getRandom().nextLong() == expected
                && villager.getOffers().createTag().equals(offers) && Presets.INSTANCE.currentSnapshot() == s, "read mutated state");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void commandSourcesAndOldItems(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var out = new Output();
        var pos = new BlockPos(1, 2, 1);
        h.setBlock(pos, net.minecraft.world.level.block.Blocks.COMMAND_BLOCK);
        var block = (net.minecraft.world.level.block.entity.CommandBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(pos));
        var src = block.getCommandBlock().createCommandSourceStack();
        h.assertTrue(out.run(src, "stats") == 1 && out.run(src.withPermission(1), "stats") == 0, "command block permissions");
        var functions = server.getFunctions();
        var caller = functions.getGameLoopSender();
        var body = List.of("writ stats", "writ inspect gift farmer");
        var id = net.minecraft.resources.ResourceLocation.parse("probe:admin");
        var function = CommandFunction.fromLines(id, functions.getDispatcher(), caller, body);
        h.assertTrue(functions.execute(function, caller) == 2, "function source");
        try {
            CommandFunction.fromLines(id, functions.getDispatcher(), caller.withPermission(1), body);
            h.fail("level 1 function parsed privileged commands");
        } catch (IllegalArgumentException expected) {
            h.assertTrue(expected.getMessage().contains("1"), "unexpected parse error");
        }
        var player = player(h, "legacy");
        var sender = src.withEntity(player);
        var held = new ItemStack(Writ.NORMAL.get());
        var tag = held.getOrCreateTag();
        tag.putString("preset_id", "writ:wool_supply");
        var display = new net.minecraft.nbt.CompoundTag();
        display.putString("summary", "historic Iron / Gold");
        tag.put("display_snapshot", display);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        h.assertTrue(out.run(sender, "inspect hand") == 1 && out.json().contains("snapshot_legacy")
                && out.json().contains("historic Iron / Gold") && !tag.contains("contract_version"), "legacy inspection");
        tag.putInt("contract_version", 999);
        display.putInt("format", 999);
        h.assertTrue(out.run(sender, "inspect hand") == 1 && out.json().contains("version_unsupported")
                && out.json().contains("snapshot_unsupported"), "unknown versions");
        tag.remove("display_snapshot");
        h.assertTrue(out.run(sender, "inspect hand") == 1 && out.json().contains("snapshot_missing"), "missing snapshot");
        for (var item : List.of(Writ.RANDOM.get(), Writ.CHAOS.get())) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            h.assertTrue(out.run(sender, "inspect hand") == 1 && !player.getMainHandItem().hasTag(), "special hand");
        }
        h.assertTrue(CommandReport.safe("C:\\private\\data").equals("[…]") && CommandReport.safe("/home/private/data").equals("[…]"),
                "absolute path leaked");
        h.assertTrue(CommandReport.safe("Iron / Gold").equals("Iron / Gold"), "separator hidden");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "isolated_admin", timeoutTicks = 600)
    public static void commandReload(GameTestHelper h) throws Exception {
        var server = h.getLevel().getServer();
        var info = GameTestHelper.class.getDeclaredField("testInfo");
        info.setAccessible(true);
        var reporting = new GameTestHelper((GameTestInfo) info.get(h)) {
            @Override public void fail(String reason) {
                h.runAfterDelay(1, () -> h.fail(reason));
            }
        };
        var src = server.createCommandSourceStack().withPermission(2);
        var out = new Output();
        var dir = server.getWorldPath(LevelResource.ROOT).resolve("datapacks/baseline-tests/data/writ/writs/presets");
        Files.createDirectories(dir);
        var files = Map.of("hand", "{'trade':{'cost_a':'emerald','result':'apple'},'variants':[{'id':'page','villager_xp':7},{'id':'count'},{'id':'variant'},{'id':'5'}]}",
                "adminbroken", "{'enabled':false}", "adminskip", "{'trade':{},'conditions':[{'type':'forge:mod_loaded','modid':'absent_test'}]}");
        var extra = Map.of(
                "loot/pools/adminvip", "{'weight':5,'kind':'rarity','label':'VIP','color':'badcolor'}",
                "loot/sources/badadd", "{'mode':'append','loot_table':'example:onlybad','contract_drop_chance':0.5,'pool_weights':{'n':2}}",
                "loot/sources/badbase", "{'loot_table':'example:badbase','pool_weights':{'n':7}}",
                "loot/bosses/badind", "{'mode':'independent','entity':'minecraft:pig','pool_weights':{'n':3}}",
                "presets/typos", "{'condition':[],'weigth':1,'trade':{},'variants':[{'id':'a','trade':{'costA':{}}}]}");
        for (var e : extra.entrySet()) {
            var file = dir.getParent().resolve(e.getKey() + ".json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, e.getValue().replace('\'', '"'), StandardOpenOption.CREATE_NEW);
        }
        TestRestore.Action restore = () -> {
            for (var key : files.keySet()) Files.deleteIfExists(dir.resolve(key + ".json"));
            for (var key : extra.keySet()) Files.deleteIfExists(dir.getParent().resolve(key + ".json"));
        };
        TestRestore.Action verify = () -> h.assertTrue(suggestions(src, "inspect writ:admin").isEmpty()
                && out.run(src, "stats errors") == 1 && !out.json().contains("adminbroken"), "stale diagnostics");
        for (var e : files.entrySet()) Files.writeString(dir.resolve(e.getKey() + ".json"), e.getValue().replace('\'', '"'), StandardOpenOption.CREATE_NEW);
        server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((ignored, error) -> server.execute(() -> {
            try {
                if (error != null) throw new IllegalStateException(error);
                h.assertTrue(suggestions(src, "inspect writ:adm").contains("writ:adminbroken"), "missing updated ID");
                h.assertTrue(out.run(src, "inspect writ:hand page") == 1 && out.json().contains("villager_xp"), "keyword " + out.json());
                h.assertTrue(out.run(src, "stats errors") == 1 && out.json().contains("missing base definition")
                        && out.json().contains("/writ inspect writ:adminbroken"), "error " + out.json());
                h.assertTrue(out.run(src, "stats skipped") == 1 && out.json().contains("adminskip"), "skipped");
                h.assertTrue(out.run(src, "inspect pool writ:adminvip") == 1 && out.json().contains("invalid color")
                        && out.json().contains("/writ inspect pool writ:adminvip"), "pool warning " + out.json());
                for (var row : Map.of("table example:onlybad", "writ:n=2", "table example:badbase", "writ:n=7",
                        "entity minecraft:pig", "writ:n=3").entrySet()) {
                    h.assertTrue(out.run(src, "inspect " + row.getKey()) == 1 && out.json().contains(row.getValue())
                            && out.json().contains("contract_drop_chance"), "missing invalid source " + out.json());
                }
                var snapshot = Presets.INSTANCE.currentSnapshot();
                h.assertFalse(java.util.stream.Stream.concat(snapshot.chests().rolls().stream(), snapshot.entities().rolls().stream())
                        .anyMatch(r -> r.key().startsWith("writ:bad")), "invalid source entered rolls");
                h.assertTrue(out.run(src, "inspect writ:typos") == 1 && out.json().contains("condition -> conditions")
                        && out.json().contains("weigth -> weight") && out.json().contains("variants[0].trade.cost_a"), out.json());
                var player = player(h, "give-keywords");
                for (String key : List.of("count", "variant", "5")) {
                    String arg = key.equals("5") ? key : "variant " + key;
                    h.assertTrue(out.run(src.withEntity(player), "give @s hand " + arg + " count 2") == 1
                            && player.getInventory().items.stream().anyMatch(stack -> stack.getCount() == 2
                            && VariantRules.selected(stack.getTag()).equals(key)), "ambiguous " + key + " " + out.json());
                }
                TestRestore.finish(reporting, restore, verify, null);
            } catch (Throwable t) {
                Writ.LOG.error("command reload", t);
                TestRestore.finish(reporting, restore, verify, t);
            }
        }));
    }
}
