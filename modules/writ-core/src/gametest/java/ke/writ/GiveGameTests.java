package ke.writ;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.*;
import net.minecraftforge.gametest.*;
import static ke.writ.AdminGameTests.*;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class GiveGameTests {
    @GameTest(template = "empty")
    public static void giveSingle(GameTestHelper h) {
        var p = player(h, "give-one");
        var src = p.getServer().createCommandSourceStack().withPermission(2).withEntity(p);
        var out = new Output();
        String command = "give @s wool_supply";
        h.assertTrue(out.run(src.withPermission(1), command) == 0, "unprivileged give");
        for (String bad : List.of("count 0", "count 65", "count -1", "count 1.5", "gone", "5", "count", "variant"))
            h.assertTrue(out.run(src, command + " " + bad) == 0, "invalid input " + bad);
        h.assertTrue(out.run(src, "give @s log_supply oak_log") == 0 && p.getInventory().isEmpty(), "auto qualified dynamic ID");
        h.assertTrue(suggestions(src, command + " variant or").contains("orange"), "explicit variant suggestions");
        h.assertTrue(out.run(src, command + " orange count 64") == 1, "give 64 " + out.json());
        var writ = p.getInventory().getItem(0);
        var view = SnapshotView.parse(writ.getTag());
        h.assertTrue(writ.getCount() == 64 && view.result().id().equals("minecraft:orange_wool")
                && view.variantId().equals("orange") && out.json().contains("orange"), "wrong choice or count");
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.SHEPHERD));
        villager.setVillagerXp(1);
        var offers = villager.getOffers();
        int before = offers.size();
        Writ.sign(h.makeMockSurvivalPlayer(), villager, writ, null);
        h.assertTrue(writ.getCount() == 63 && offers.size() == before + 1 && offers.get(before).getResult().is(Items.ORANGE_WOOL)
                && offers.get(before).getMaxUses() == 6, "issued writ did not sign at correct price");
        h.assertTrue(out.run(src, command) == 1 && out.run(src, command + " default count 1") == 1
                && p.getInventory().getItem(1).getCount() == 2, "default or explicit one");
        h.assertTrue(out.run(src, "give @s log_supply minecraft:oak_log") == 1
                && VariantRules.selected(p.getInventory().getItem(2).getTag()).equals("minecraft:oak_log"), "dynamic ID");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void giveEligibility(GameTestHelper h) throws Exception {
        try (var packs = new LifecycleGameTests.Packs()) {
            var id = ResourceLocation.parse("probe:sample");
            var base = "{'trade':{'cost_a':'emerald','result':'apple'},'random_writ':false}";
            var zero = packs.load(base);
            h.assertTrue(zero.candidates().isEmpty() && !GiveCommand.create(zero, id, "default").isEmpty(), "zero-weight");
            for (var layer : List.of("{'enabled':false}", "{'hard_disabled':true}", "{"))
                h.assertTrue(GiveCommand.create(packs.load(base, layer), id, "default").isEmpty(), "gave disabled " + layer);
            var huge = new StringBuilder(base.substring(0, base.length() - 1)).append(",'variants':[");
            for (int i = 0; i < VariantRules.MAX_OPTIONS; i++) {
                if (i > 0) huge.append(',');
                huge.append("{'id':'v").append(i).append("'}");
            }
            var blocked = packs.load(huge.append("]}").toString());
            h.assertTrue(blocked.selectorBlocked().contains(id) && GiveCommand.create(blocked, id, "default").isEmpty(),
                    "selector limit bypass");
        }
        h.succeed();
    }

    @SuppressWarnings("unchecked")
    @GameTest(template = "empty", batch = "isolated_give")
    public static void giveMultiple(GameTestHelper h) throws Exception {
        var server = h.getLevel().getServer();
        var src = server.createCommandSourceStack().withPermission(2);
        var out = new Output();
        var a = player(h, "writA");
        var b = player(h, "writB");
        var c = player(h, "writC");
        var players = List.of(a, b, c);
        var field = PlayerList.class.getDeclaredField("players");
        field.setAccessible(true);
        var online = (List<ServerPlayer>) field.get(server.getPlayerList());
        h.assertTrue(online.isEmpty(), "mock server only");
        online.addAll(players);
        try {
            for (var player : List.of(b, c)) {
                player.getAbilities().instabuild = true;
                for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
            }
            var stack = Presets.INSTANCE.contractFor(Presets.INSTANCE.currentSnapshot(), "writ:wool_supply");
            b.getInventory().setItem(0, stack.copyWithCount(62));
            h.assertTrue(out.run(src, "give @a wool_supply count 65") == 0 && a.getInventory().isEmpty()
                    && b.getInventory().getItem(0).getCount() == 62, "invalid batch partially issued");
            h.assertTrue(out.run(src, "give @a wool_supply count 5") == 3, "multi " + out.json());
            var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, a.getBoundingBox().inflate(2),
                    d -> d.getItem().is(Writ.NORMAL.get()));
            h.assertTrue(a.getInventory().getItem(0).getCount() == 5 && b.getInventory().getItem(0).getCount() == 64
                    && drops.stream().map(d -> d.getItem().getCount()).sorted().toList().equals(List.of(3, 5))
                    && drops.stream().allMatch(d -> d.hasGlowingTag() && ItemStack.isSameItemSameTags(d.getItem(), stack)),
                    "inventory + glowing overflow did not conserve writs");
            drops.forEach(d -> d.discard());
            c.discard();
            h.assertTrue(out.run(src, "give @a wool_supply") == 2 && a.getInventory().getItem(0).getCount() == 6
                    && out.json().contains("writ.command.partial"), "partial failure " + out.json());
        } finally {
            online.removeAll(players);
        }
        h.succeed();
    }
}
