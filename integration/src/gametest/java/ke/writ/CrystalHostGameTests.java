package ke.writ;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import ke.writ.crystal.CrystalToolsModule;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class CrystalHostGameTests {
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void queuedTradingLevelUpIsCoalescedByIntegratedCrystal(GameTestHelper helper) {
        BlockPos position = new BlockPos(2, 1, 2);
        helper.setBlock(position.below(), Blocks.STONE);
        var villager = helper.spawn(EntityType.VILLAGER, position);
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
        var offer = villager.getOffers().get(0);
        int threshold = VillagerData.getMaxXpPerLevel(1);
        villager.setVillagerXp(threshold - offer.getXp());
        var buyer = testPlayer(helper);
        villager.setTradingPlayer(buyer);
        villager.notifyTrade(offer);
        villager.setTradingPlayer(null);
        helper.assertTrue(villager.getVillagerXp() == threshold && villager.getVillagerData().getLevel() == 1,
                "vanilla trade should queue the upgrade");

        var caster = testPlayer(helper);
        caster.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CrystalToolsModule.ENLIGHTENMENT_CRYSTAL.get()));
        helper.assertTrue(caster.interactOn(villager, InteractionHand.MAIN_HAND).consumesAction(),
                "the integrated crystal should handle the interaction");
        helper.runAfterDelay(65, () -> {
            helper.assertTrue(villager.getVillagerXp() == threshold + 1 && villager.getVillagerData().getLevel() == 2,
                    "the trade and crystal should settle a single level upgrade");
            helper.assertTrue(villager.getOffers().get(0) == offer, "the original offer should be preserved");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void integratedEndCityLootLoadsTheCrystalModifier(GameTestHelper helper) {
        var level = helper.getLevel();
        var table = level.getServer().getLootData().getLootTable(new ResourceLocation("minecraft", "chests/end_city_treasure"));
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .create(LootContextParamSets.CHEST);
        var crystal = CrystalToolsModule.ENLIGHTENMENT_CRYSTAL.get();
        int hits = 0;
        for (long seed = 1000; seed < 1064; seed++) {
            var loot = table.getRandomItems(params, seed);
            int crystals = loot.stream().filter(stack -> stack.is(crystal)).mapToInt(ItemStack::getCount).sum();
            helper.assertTrue(crystals <= 1, "the integrated loot list must add at most one crystal");
            if (crystals == 1) {
                helper.assertTrue(loot.stream().anyMatch(stack -> !stack.is(crystal)), "vanilla loot must remain");
                hits++;
            }
        }
        helper.assertTrue(hits > 0 && hits < 64, "the integrated loot list must load the probabilistic modifier");
        helper.succeed();
    }

    private static ServerPlayer testPlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "crystal-host"));
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player) {
            @Override public void send(Packet<?> packet, PacketSendListener listener) { }
        };
        return player;
    }
}
