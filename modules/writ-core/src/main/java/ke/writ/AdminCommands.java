package ke.writ;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import static net.minecraft.commands.Commands.*;

final class AdminCommands {
    static final Map<String, String> PREFIX = Map.of("preset", "presets/", "pool", "loot/pools/",
            "source", "loot/sources/", "boss", "loot/bosses/", "gift", GiftData.PREFIX);
    private static final List<String> CATEGORIES = List.of("presets", "variants", "pools", "sources", "gifts",
            "chaos", "errors", "warnings", "skipped");

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var stats = literal("stats").requires(src -> src.hasPermission(2))
                .executes(c -> new Inspection(c).stats("", 1));
        for (String category : CATEGORIES)
            stats.then(pages(literal(category), (q, c, n) -> q.stats(category, n)));

        var inspect = literal("inspect").requires(src -> src.hasPermission(2));
        for (String kind : List.of("chaos", "pool", "source", "boss", "gift", "table", "entity"))
            inspect.then(literal(kind).then(pages(idArgument(kind), (q, c, n) -> q.inspect(kind, id(c, kind), n))));
        inspect.then(hand(literal("hand"), false)
                .then(literal("player").then(hand(argument("player", EntityArgument.player()), true))));
        var preset = pages(idArgument("preset"), (q, c, n) -> q.preset(id(c, "preset"), "default", n));
        preset.then(pages(idArgument("variant"), (q, c, n) -> q.preset(id(c, "preset"), raw(c, "variant_id"), n)));
        // The literal wins over a resource argument. Preserve a variant actually named "page".
        preset.then(literal("page").executes(c -> new Inspection(c).preset(id(c, "preset"), "page", 1))
                .then(literal("page").then(argument("number", IntegerArgumentType.integer(1))
                        .executes(c -> new Inspection(c).preset(id(c, "preset"), "page", IntegerArgumentType.getInteger(c, "number"))))));
        inspect.then(preset);
        dispatcher.register(literal(Writ.ID).then(stats).then(inspect).then(GiveCommand.tree()));
    }

    private static int held(Inspection q, CommandContext<CommandSourceStack> c, boolean named, boolean off, int page) throws CommandSyntaxException {
        var player = named ? EntityArgument.getPlayer(c, "player") : c.getSource().getPlayerOrException();
        return q.hand(off ? player.getOffhandItem() : player.getMainHandItem(), page);
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T hand(T node, boolean named) {
        return pages(node, (q, c, n) -> held(q, c, named, false, n))
                .then(pages(literal("offhand"), (q, c, n) -> held(q, c, named, true, n)));
    }

    private interface Query {
        int run(Inspection q, CommandContext<CommandSourceStack> c, int n) throws CommandSyntaxException;
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T pages(T node, Query query) {
        return node.executes(c -> query.run(new Inspection(c), c, 1))
                .then(literal("page").then(argument("number", IntegerArgumentType.integer(1))
                        .executes(c -> query.run(new Inspection(c), c, IntegerArgumentType.getInteger(c, "number")))));
    }

    // Let vanilla validate the token, but preserve whether the namespace was written.
    static String raw(CommandContext<CommandSourceStack> c, String key) {
        return c.getNodes().stream().filter(n -> n.getNode().getName().equals(key) && n.getNode() instanceof
                com.mojang.brigadier.tree.ArgumentCommandNode).findFirst().orElseThrow().getRange().get(c.getInput());
    }

    static ResourceLocation id(CommandContext<CommandSourceStack> c, String key) {
        String input = raw(c, key);
        return ResourceLocation.parse(PREFIX.containsKey(key) && !key.equals("gift") && !input.contains(":") ? "writ:" + input : input);
    }

    static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> idArgument(String key) {
        // Brigadier merges sibling nodes by name, including literals such as "variant".
        return argument(key.equals("variant") ? "variant_id" : key, ResourceLocationArgument.id()).suggests((c, b) -> {
            var s = Presets.INSTANCE.currentSnapshot();
            var values = key.equals("variant") ? variants(s.presets().get(id(c, "preset"))) : ids(s, key);
            String input = b.getRemaining();
            values.filter(v -> v.startsWith(input) || (!input.contains(":") && v.substring(v.indexOf(':') + 1).startsWith(input)))
                    .distinct().sorted().limit(64).forEach(b::suggest);
            return b.buildFuture();
        });
    }

    static Stream<String> variants(Presets.Preset p) {
        if (p == null || (p.dynamic() && p.defaultId() == null)) return Stream.empty();
        return Stream.concat(p.dynamic() ? Stream.of("default", p.defaultId()) : Stream.of("default"),
                p.variants().stream().map(Presets.Variant::id));
    }

    static Stream<String> ids(Presets.Snapshot s, String kind) {
        if (kind.equals("chaos")) return ForgeRegistries.ITEMS.getKeys().stream().map(Object::toString);
        if (kind.equals("table") || kind.equals("entity"))
            return (kind.equals("table") ? s.chests() : s.entities()).declared().stream().map(LootRules.Source::lootTable);
        String prefix = PREFIX.get(kind);
        var files = s.origins().keySet().stream().filter(id -> id.getPath().startsWith(prefix))
                .map(id -> id.withPath(id.getPath().substring(prefix.length())).toString());
        return kind.equals("pool") ? Stream.concat(files, s.pools().keySet().stream()) : files;
    }
}
