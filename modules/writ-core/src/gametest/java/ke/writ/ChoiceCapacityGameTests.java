package ke.writ;

import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.*;
import static ke.writ.ResourceLayerGameTests.trade;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class ChoiceCapacityGameTests {
    private static final ResourceLocation ID = ResourceLocation.parse("probe:sample");
    private static final String SKIP = "'conditions':[{'type':'forge:mod_loaded','modid':'missing_probe'}]";

    private static String choices(int raw, int active) {
        var json = new StringBuilder(trade(8).strip());
        json.setLength(json.length() - 1);
        json.append(",'variants':[");
        for (int i = 0; i < raw; i++) {
            if (i > 0) json.append(',');
            json.append("{'id':'v").append(i).append("'");
            if (i == active) json.append(',').append(SKIP).append(",'trade':{'result':'missing:item'}");
            else if (i > active) json.append(",'enabled':false");
            json.append('}');
        }
        return json.append("]}").toString();
    }

    @GameTest(template = "empty")
    public static void rawChecksPrecedeFiltering(GameTestHelper h) throws IOException {
        try (var f = new LifecycleGameTests.Packs()) {
            String mixed = "{'dynamic_result':{'tag':'minecraft:planks'},'variants':[{'id':'a',"
                    + SKIP + "}]," + trade(8).substring(1);
            h.assertTrue(f.load(mixed).layers().errors().get(0).contains("nonempty variants"), "mixed mode hidden");
            String duplicate = "{'variants':[{'id':'a','conditions':[{}]},{'id':'a','enabled':false}],"
                    + trade(8).substring(1);
            h.assertTrue(f.load(duplicate).layers().errors().get(0).contains("duplicate"), "condition ran before IDs");
            var invalid = f.load(trade(8), choices(65537, 0));
            h.assertTrue(invalid.layers().errors().get(0).contains("65537") && invalid.invalidPresets().contains(ID)
                    && !invalid.selectorBlocked().contains(ID), "raw overflow revived lower definition");
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "isolated_capacity")
    public static void effectiveLimitAndRecovery(GameTestHelper h) throws IOException {
        try (var f = new LifecycleGameTests.Packs()) {
            String data = choices(65536, 16383);
            var runtime = Runtime.getRuntime();
            long used = runtime.totalMemory() - runtime.freeMemory();
            long start = System.nanoTime();
            var s = f.load(data);
            long elapsed = System.nanoTime() - start;
            long delta = runtime.totalMemory() - runtime.freeMemory() - used;
            var p = s.presets().get(ID);
            h.assertTrue(s.canDistribute(ID) && p.variants().size() == 16383 && s.layers().skipped().size() == 1,
                    "default + enabled count wrong");
            var quote = Presets.offerFor(p, p.variants().get(0));
            quote.getResult().getOrCreateTag().putInt("probe", 1);
            quote.getBaseCostA().setCount(1);
            h.assertTrue(!p.result().hasTag() && !p.variants().get(1).result().hasTag()
                    && p.costA().getCount() == 8 && p.variants().get(0).costA().getCount() == 8,
                    "offer mutated shared templates");
            var held = f.presets.contractFor(s, ID.toString());
            h.assertTrue(Presets.selectVariant(s, p, held, "v16382"), "last choice inaccessible");
            var before = held.copy();
            var session = new VariantNet.Session(UUID.randomUUID(), 0, 0, held, before, s, p, h.getLevel(), 0, null);
            var packets = VariantNet.encodeOptions(session);
            var decoded = new ArrayList<VariantNet.Option>();
            int bytes = 0;
            for (var packet : packets) {
                var buf = new FriendlyByteBuf(Unpooled.buffer());
                try {
                    packet.encode(buf);
                    bytes += buf.readableBytes();
                    h.assertTrue(buf.readableBytes() <= 262144, "chunk overflow");
                    var batch = VariantNet.OptionsPayload.decode(buf);
                    h.assertTrue(batch.offset() == decoded.size() && batch.total() == 16384 && batch.selected() == 16383,
                            "wrong offset, total or selection");
                    buf.clear();
                    buf.writeBytes(batch.bytes());
                    for (int i = 0; i < batch.count(); i++) decoded.add(VariantNet.Option.decode(buf));
                    h.assertTrue(!buf.isReadable(), "trailing bytes");
                } finally { buf.release(); }
            }
            start = System.nanoTime();
            var matches = VariantRules.filter(decoded, " V16382 ");
            long search = System.nanoTime() - start;
            h.assertTrue(packets.size() > 1 && decoded.size() == 16384 && matches.size() == 1
                    && matches.get(0) == decoded.get(16383), "missing last search result");
            Writ.LOG.info("Choice probe: load {} ms, heap delta {} bytes, {} batches, {} bytes, search {} ms",
                    elapsed / 1e6, delta, packets.size(), bytes, search / 1e6);
            var villager = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
            s = f.load(choices(16384, 16384));
            h.assertTrue(!s.canDistribute(ID) && s.candidates().isEmpty() && !Presets.hasAnyUsableRandomCandidate(s)
                    && s.presets().get(ID).variants().size() == 16384 && f.presets.offer(held, villager) != null,
                    "overflow truncated choices, blocked signing or leaked acquisition");
            h.assertFalse(Presets.selectVariant(s, s.presets().get(ID), held, ""), "overflow reselected");
            h.assertTrue(ItemStack.matches(held, before), "overflow changed held item");
            held.getTag().putString("selected_variant", "gone");
            before = held.copy();
            h.assertTrue("variant.too_large".equals(f.presets.resolveOffer(held, villager).failure())
                    && ItemStack.matches(held, before), "invalid choice prompted unavailable reselect");
            s = f.load(trade(16));
            h.assertTrue(s.canDistribute(ID) && "variant_invalid".equals(f.presets.resolveOffer(held, villager).failure())
                    && ItemStack.matches(held, before), "automatic fallback on recovery");
            h.assertTrue(Presets.selectVariant(s, s.presets().get(ID), held, "")
                    && f.presets.offer(held, villager).getBaseCostA().getCount() == 16, "default repair failed");
        }
        h.succeed();
    }

    // Construct the post-expansion shape without requiring 16k registered mod items.
    private static Presets.Preset dynamic(int count, int optionBytes) {
        var cost = new ItemStack(Items.EMERALD);
        var result = new ItemStack(Items.APPLE);
        String first = "probe:i10000";
        if (optionBytes > 0) {
            var tag = result.getOrCreateTag();
            tag.putByteArray("padding", new byte[0]);
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                new VariantNet.Option(first, result.getHoverName(), cost, ItemStack.EMPTY, result).encode(buf);
                tag.putByteArray("padding", new byte[optionBytes - buf.readableBytes()]);
            } finally { buf.release(); }
        }
        var list = new ArrayList<Presets.Variant>();
        for (int i = 1; i < count; i++) {
            list.add(new Presets.Variant("probe:i" + (10000 + i), null, null, cost, ItemStack.EMPTY,
                    result, 8, 1, 0.05f, Set.of()));
        }
        return new Presets.Preset(cost, ItemStack.EMPTY, result, 8, 1, 0.05f, Set.of(), "n", 1, Set.of(),
                null, null, list, Set.of(), null, null, false, true, first, Set.of());
    }

    private static void rejects(GameTestHelper h, Presets.Preset preset, String reason) {
        try {
            VariantNet.validateChoiceBudget(preset);
        } catch (IllegalArgumentException expected) {
            h.assertTrue(expected.getMessage().contains(reason), "wrong failure: " + expected.getMessage());
            return;
        }
        h.fail("accepted overflow: " + reason);
    }

    @GameTest(template = "empty", batch = "isolated_capacity")
    public static void dynamicAndEncodedBoundaries(GameTestHelper h) {
        VariantNet.validateChoiceBudget(dynamic(1, 0));
        VariantNet.validateChoiceBudget(dynamic(16384, 0));
        rejects(h, dynamic(16385, 0), "16385");
        VariantNet.validateChoiceBudget(dynamic(1, 262144 - 32));
        rejects(h, dynamic(1, 262144 - 31), "packet byte budget");
        // All IDs have equal encoded length. Add exactly one byte to the last ID.
        var exact = dynamic(128, 65536);
        VariantNet.validateChoiceBudget(exact);
        var list = exact.variants();
        var last = list.get(list.size() - 1);
        list.set(list.size() - 1, new Presets.Variant(last.id() + "x", null, null, last.costA(), last.costB(),
                last.result(), last.maxUses(), last.xp(), last.multiplier(), Set.of()));
        rejects(h, exact, "total byte budget");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void parameterHintRoundTrip(GameTestHelper h) throws IOException {
        try (var packs = new LifecycleGameTests.Packs()) {
            for (boolean different : List.of(false, true)) {
                String variants = different
                        ? "[{'id':'same'},{'id':'one','villager_xp':0},{'id':'all','max_uses':17,'villager_xp':4,'price_multiplier':0.25}]"
                        : "[{'id':'same','max_uses':2,'villager_xp':1,'price_multiplier':0.05}]";
                var snapshot = packs.load(trade(3).replaceFirst("[{]", "{'variants':" + variants + ","));
                var p = snapshot.presets().get(ID);
                var held = packs.presets.contractFor(snapshot, ID.toString());
                var session = new VariantNet.Session(UUID.randomUUID(), 0, 0, held, held.copy(), snapshot, p, h.getLevel(), 0, null);
                var packets = VariantNet.encodeOptions(session);
                h.assertTrue(packets.size() == 1 && packets.get(0).bytes().length == snapshot.layers().bytes().get(ID), "hint budget");
                var input = new FriendlyByteBuf(Unpooled.wrappedBuffer(packets.get(0).bytes()));
                try {
                    for (int i = 0; i <= p.variants().size(); i++) {
                        var v = i == 0 ? null : p.variants().get(i - 1);
                        var option = VariantNet.Option.decode(input);
                        var hint = option.parameterHint();
                        h.assertTrue((hint != null) == different && option.name().getString().equals(Presets.selectionName(p, v).getString()),
                                "wrong hint visibility or changed search text");
                        if (hint == null) continue;
                        var args = ((net.minecraft.network.chat.contents.TranslatableContents) hint.getContents()).getArgs();
                        var offer = Presets.offerFor(p, v);
                        h.assertTrue(args.length == 3 && Integer.parseInt(args[0].toString()) == offer.getMaxUses()
                                && Integer.parseInt(args[1].toString()) == offer.getXp()
                                && Float.parseFloat(args[2].toString()) == offer.getPriceMultiplier(), "hint disagrees with offer");
                    }
                    h.assertFalse(input.isReadable(), "extra protocol fields");
                } finally { input.release(); }
            }
            var dynamic = dynamic(2, 0);
            var dummy = new ItemStack(Items.APPLE);
            dummy.getOrCreateTag();
            var session = new VariantNet.Session(UUID.randomUUID(), 0, 0, dummy, dummy, Presets.INSTANCE.currentSnapshot(),
                    dynamic, h.getLevel(), 0, null);
            var input = new FriendlyByteBuf(Unpooled.wrappedBuffer(VariantNet.encodeOptions(session).get(0).bytes()));
            try {
                h.assertTrue(VariantNet.Option.decode(input).parameterHint() == null
                        && VariantNet.Option.decode(input).parameterHint() == null, "dynamic hint");
            } finally { input.release(); }
        }
        h.succeed();
    }
}
