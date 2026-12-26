package ke.writ;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class TooltipGameTests {
    private static List<String> tooltip(ItemStack stack, Player player, boolean shift) {
        BooleanSupplier oldDetails = Texts.detailsHeld;
        Supplier<Player> oldViewer = Texts.viewer;
        try {
            Texts.detailsHeld = () -> shift;
            Texts.viewer = () -> player;
            return stack.getTooltipLines(player, TooltipFlag.NORMAL).stream().map(c -> c.getString()).toList();
        } finally {
            Texts.detailsHeld = oldDetails;
            Texts.viewer = oldViewer;
        }
    }

    private static void has(GameTestHelper h, List<String> lines, String key, long count) {
        String translated = Language.getInstance().getOrDefault(key).split("%", 2)[0];
        h.assertTrue(lines.stream().filter(s -> s.contains(translated)).count() == count, key + " in " + lines);
    }

    private static void pair(GameTestHelper h, Player player, String label, ItemStack stack,
                             String summary, String use, String notice) {
        List<String> normal = tooltip(stack, player, false), shifted = tooltip(stack, player, true);
        has(h, normal, summary, 1); has(h, shifted, summary, 1);
        has(h, normal, use, 0); has(h, normal, notice, 0);
        has(h, shifted, use, 1); has(h, shifted, notice, 1);
        has(h, normal, "writ.tooltip.expand_hint", 1); has(h, shifted, "writ.tooltip.expand_hint", 0);
        has(h, shifted, "writ.tooltip.details_hint", 0);
        System.out.println("Tooltip lines " + label + ": default=" + normal.size() + ", shift=" + shifted.size());
    }

    @GameTest(template = "empty")
    public static void tooltipLayers(GameTestHelper h) {
        Player player = h.makeMockSurvivalPlayer();
        var snapshot = Presets.INSTANCE.currentSnapshot();
        ItemStack normal = Presets.INSTANCE.contractFor(snapshot, "writ:example");
        List<String> base = tooltip(normal, player, false), shifted = tooltip(normal, player, true);
        has(h, base, "writ.tooltip.use", 0); has(h, base, "writ.tooltip.notice", 0);
        has(h, base, "writ.tooltip.choice_hint", 0); has(h, base, "writ.tooltip.expand_hint", 1);
        has(h, shifted, "writ.tooltip.use", 1); has(h, shifted, "writ.tooltip.notice", 1);
        has(h, shifted, "writ.tooltip.expand_hint", 0); has(h, shifted, "writ.tooltip.details_hint", 0);
        System.out.println("Tooltip lines normal: default=" + base.size() + ", shift=" + shifted.size());

        has(h, base, "writ.tooltip.choice_short", 0);
        has(h, base, "writ.tooltip.elytra_warning", 0);
        ItemStack upgrade = Presets.INSTANCE.contractFor(snapshot, "writ:elytra_upgrade_service");
        for (boolean shift : List.of(false, true)) has(h, tooltip(upgrade, player, shift), "writ.tooltip.elytra_warning", 1);

        ItemStack variant = Presets.INSTANCE.contractFor(snapshot, "writ:terracotta");
        base = tooltip(variant, player, false); shifted = tooltip(variant, player, true);
        has(h, base, "writ.tooltip.choice_short", 1); has(h, shifted, "writ.tooltip.choice_short", 0);
        has(h, base, "writ.tooltip.choice", 1); has(h, base, "writ.tooltip.choice_hint", 0);
        has(h, base, "writ.tooltip.expand_hint", 1); has(h, shifted, "writ.tooltip.choice_hint", 1);
        has(h, shifted, "writ.tooltip.expand_hint", 0);
        System.out.println("Tooltip lines terracotta: default=" + base.size() + ", shift=" + shifted.size());

        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        EnchantedBookItem.addEnchantment(book, new EnchantmentInstance(Enchantments.SHARPNESS, 3));
        ItemStack detailed = new ItemStack(Writ.NORMAL.get());
        CompoundTag display = new CompoundTag(); display.putInt("format", 3); display.putString("rarity", "n");
        display.put("professions", new ListTag());
        display.put("cost_a", new ItemStack(Items.EMERALD).save(new CompoundTag()));
        display.put("result", book.save(new CompoundTag()));
        detailed.getOrCreateTag().put("display_snapshot", display);
        base = tooltip(detailed, player, false); shifted = tooltip(detailed, player, true);
        has(h, base, "writ.tooltip.details_hint", 1); has(h, base, "writ.tooltip.expand_hint", 0);
        has(h, shifted, "writ.tooltip.details_hint", 0); has(h, shifted, "writ.tooltip.expand_hint", 0);
        h.assertTrue(shifted.stream().anyMatch(s -> s.contains(Language.getInstance().getOrDefault("enchantment.minecraft.sharpness"))), "missing enchantment detail: " + shifted);
        System.out.println("Tooltip lines NBT: default=" + base.size() + ", shift=" + shifted.size());

        base = tooltip(new ItemStack(Writ.NORMAL.get()), player, false);
        has(h, base, "writ.tooltip.blank", 1);
        System.out.println("Tooltip lines blank: default=" + base.size() + ", shift=" + tooltip(new ItemStack(Writ.NORMAL.get()), player, true).size());
        pair(h, player, "random", new ItemStack(Writ.RANDOM.get()), "writ.tooltip.random.summary", "writ.tooltip.random.use", "writ.tooltip.random.notice");
        pair(h, player, "chaos", new ItemStack(Writ.CHAOS.get()), "writ.tooltip.chaos.summary", "writ.tooltip.chaos.use", "writ.tooltip.chaos.notice");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void poolColorFollowsSavedSnapshot(GameTestHelper h) throws java.io.IOException {
        try (var f = new LifecycleGameTests.Packs()) {
            String path = "writ/writs/loot/pools/n";
            String base = "{'kind':'rarity','weight':1,'label':'N'";
            String trade = "{'variants':[{'id':'one'}]," + ResourceLayerGameTests.trade(8).substring(1);
            var id = net.minecraft.resources.ResourceLocation.parse("probe:sample");
            var original = f.load(trade);
            var old = f.presets.contractFor(original, id.toString());
            h.assertTrue(!old.getTag().getCompound("display_snapshot").contains("pool_color")
                    && old.getHoverName().getStyle().getColor().getValue() == 0xFFFFFF, "legacy white changed");
            f.file(0, path, base + ",'color':'#123456'}");
            var current = f.load(trade);
            var fresh = f.presets.contractFor(current, id.toString());
            var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
            fresh.getItem().appendHoverText(fresh, h.getLevel(), lines, TooltipFlag.NORMAL);
            h.assertTrue(fresh.getHoverName().getStyle().getColor().getValue() == 0x123456
                    && lines.get(0).getStyle().getColor().getValue() == 0x123456
                    && original.candidates().equals(current.candidates()), "color lost or changed eligibility");
            var villager = h.spawn(net.minecraft.world.entity.EntityType.VILLAGER, new net.minecraft.core.BlockPos(1, 1, 1));
            h.assertTrue(!ItemStack.isSameItemSameTags(old, fresh)
                    && f.presets.offer(old, villager).createTag().equals(f.presets.offer(fresh, villager).createTag()),
                    "snapshot stack identity or offer mismatch");
            h.assertTrue(!Presets.selectVariant(current, current.presets().get(id), old, "missing")
                    && old.getHoverName().getStyle().getColor().getValue() == 0xFFFFFF, "failed choice recolored old writ");
            h.assertTrue(Presets.selectVariant(current, current.presets().get(id), old, "")
                    && ItemStack.isSameItemSameTags(old, fresh), "successful save did not refresh color");
            f.file(0, path, base.replace("rarity", "purpose") + ",'color':'RED'}");
            var purpose = f.presets.contractFor(f.load(trade), id.toString());
            lines.clear();
            purpose.getItem().appendHoverText(purpose, h.getLevel(), lines, TooltipFlag.NORMAL);
            var line = lines.get(0);
            var arg = ((net.minecraft.network.chat.contents.TranslatableContents) line.getContents()).getArgs()[0];
            h.assertTrue(line.getStyle().getColor().getValue() == 0xAAAAAA
                    && ((net.minecraft.network.chat.Component) arg).getStyle().getColor().getValue() == 0xFF5555,
                    "purpose prefix or label tint wrong");
            f.file(0, path, base + "}");
            h.assertTrue(SnapshotView.parse(f.presets.contractFor(f.load(trade), id.toString()).getTag()).poolColor() == null,
                    "removed override retained");
            java.nio.file.Files.delete(f.fixture.root().resolve("p0/data/" + path + ".json"));
            h.assertTrue(f.load(trade).pools().isEmpty() && fresh.getHoverName().getStyle().getColor().getValue() == 0x123456,
                    "deleting pool changed saved color");
        }
        h.succeed();
    }
}
