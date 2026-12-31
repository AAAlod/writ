package ke.writ;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class SigningGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    static final class Recorder extends ServerPlayer {
        final List<TranslatableContents> chat = new ArrayList<>();
        final List<String> messages = new ArrayList<>();
        final List<UUID> closes = new ArrayList<>();
        int opens;

        Recorder(GameTestHelper h, boolean local) {
            super(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "writ_test"));
            connection = new ServerGamePacketListenerImpl(getServer(), new Connection(PacketFlow.SERVERBOUND) {
                @Override public boolean isMemoryConnection() { return local; }
                @Override public void send(Packet<?> packet) { recordPacket(packet); }
            }, this) {
                @Override public void send(Packet<?> packet, PacketSendListener listener) { recordPacket(packet); }
            };
        }

        private void recordPacket(Packet<?> packet) {
            if (!(packet instanceof ClientboundCustomPayloadPacket payload)) return;
            if (payload.getIdentifier().equals(ResourceLocation.parse("writ:variants"))) opens++;
            if (payload.getIdentifier().equals(ResourceLocation.parse("writ:variant_close"))) {
                var data = payload.getData();
                try {
                    if (data.readVarInt() == 0) closes.add(data.readUUID());
                } finally {
                    data.release();
                }
            }
        }

        @Override public void displayClientMessage(Component message, boolean overlay) {
            if (message.getContents() instanceof TranslatableContents text) {
                if (overlay) messages.add(text.getKey());
                else chat.add(text);
            }
        }

        VariantNet.Session select(UUID target) {
            var stack = GiveCommand.create(Presets.INSTANCE.currentSnapshot(), ResourceLocation.parse("writ:terracotta"), "default");
            setItemInHand(HAND, stack);
            return VariantNet.prepare(this, getInventory().selected, stack, target);
        }
    }

    @GameTest(template = "empty", batch = "writ_dying")
    public static void deathAnimationCannotConsumeOrSign(GameTestHelper h) {
        var v = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
        v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.FARMER));
        v.setVillagerXp(1);
        int before = v.getOffers().size();
        var player = new Recorder(h, true);
        var chooser = new Recorder(h, true);
        var session = chooser.select(v.getUUID());
        v.hurt(v.damageSources().genericKill(), 1000);
        h.assertTrue(!v.isAlive() && !v.isRemoved() && v.isPickable(), "missing death window");
        for (var item : List.of(Writ.NORMAL.get(), Writ.RANDOM.get(), Writ.CHAOS.get())) {
            var stack = new ItemStack(item);
            if (item == Writ.NORMAL.get()) stack.getOrCreateTag().putString("preset_id", "writ:example");
            player.setItemInHand(HAND, stack);
            player.messages.clear();
            MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, HAND, v));
            h.assertTrue(stack.getCount() == 1 && player.getMainHandItem() == stack
                    && player.messages.equals(List.of("writ.message.villager.dead")), "missing death feedback or item consumed");
        }
        h.assertTrue(VariantNet.apply(chooser, session, "white") && chooser.getMainHandItem().getCount() == 1
                && "white".equals(VariantRules.selected(chooser.getMainHandItem().getTag()))
                && chooser.messages.contains("writ.message.variant.sign_later"), "draw lost when villager died");
        h.assertTrue(v.getOffers().size() == before && !v.getPersistentData().contains(Writ.ID), "dying villager signed");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "writ_dying")
    public static void deadPlayerCannotSignWithLivingVillager(GameTestHelper h) {
        var v = h.spawn(EntityType.VILLAGER, new BlockPos(1, 1, 1));
        v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.FARMER));
        v.setVillagerXp(1);
        int before = v.getOffers().size();
        var player = new Recorder(h, true);
        player.setHealth(0);
        for (var item : List.of(Writ.NORMAL.get(), Writ.RANDOM.get(), Writ.CHAOS.get())) {
            var stack = new ItemStack(item);
            if (item == Writ.NORMAL.get()) stack.getOrCreateTag().putString("preset_id", "writ:example");
            player.setItemInHand(HAND, stack);
            player.messages.clear();
            var event = new PlayerInteractEvent.EntityInteract(player, HAND, v);
            MinecraftForge.EVENT_BUS.post(event);
            h.assertTrue(event.isCanceled() && player.messages.equals(List.of("writ.message.player_dead")),
                    "missing dead-player rejection");
            h.assertTrue(player.getMainHandItem() == stack && stack.getCount() == 1 && player.opens == 0
                    && v.getOffers().size() == before && !v.getPersistentData().contains(Writ.ID), "dead player signed");
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "isolated_writ_sessions", timeoutTicks = 600)
    public static void reloadClosesOnlyOutstandingSelections(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var player = new Recorder(h, true);
        var cancelled = new Recorder(h, true);
        var legacy = new Recorder(h, false);
        var session = player.select(UUID.randomUUID());
        var old = cancelled.select(null);
        var other = legacy.select(null);
        h.assertTrue(VariantNet.open(player, session) && VariantNet.open(cancelled, old) && VariantNet.open(legacy, other)
                && player.opens > 0, "options not sent");
        VariantNet.finish(cancelled, new VariantNet.Choice(old.token(), "", true));
        MinecraftForge.EVENT_BUS.post(new OnDatapackSyncEvent(server.getPlayerList(), player));
        VariantNet.closeStaleSessions(session.snapshot());
        h.assertTrue(player.closes.isEmpty() && legacy.messages.isEmpty(), "login or unchanged snapshot closed selector");
        server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((unused, failure) -> server.execute(() -> {
            try {
                if (failure != null) throw new IllegalStateException(failure);
                h.assertTrue(session.snapshot() != Presets.INSTANCE.currentSnapshot(), "reload did not publish");
                h.assertTrue(player.closes.equals(List.of(session.token())) && player.messages.isEmpty(), "missing or wrong close token");
                h.assertTrue(legacy.messages.equals(List.of("writ.message.variant.stale")), "old client missed fallback");
                h.assertTrue(cancelled.closes.isEmpty() && cancelled.messages.isEmpty(), "cancelled session notified");
                VariantNet.finish(player, new VariantNet.Choice(session.token(), "white", false));
                h.assertTrue(ItemStack.matches(session.original(), player.getMainHandItem()) && player.messages.isEmpty(), "late reply applied");
                var next = player.select(null);
                h.assertTrue(VariantNet.open(player, next), "could not reopen");
                VariantNet.closeStaleSessions(Presets.INSTANCE.currentSnapshot());
                VariantNet.finish(player, new VariantNet.Choice(session.token(), "white", false));
                VariantNet.finish(player, new VariantNet.Choice(next.token(), "white", false));
                h.assertTrue(player.closes.size() == 1 && "white".equals(VariantRules.selected(player.getMainHandItem().getTag())),
                        "late packet invalidated the new session");
                h.succeed();
            } catch (Throwable t) {
                h.fail("selection reload: " + t);
            } finally {
                VariantNet.logout(player);
                VariantNet.logout(cancelled);
                VariantNet.logout(legacy);
            }
        }));
    }
}
