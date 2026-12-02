package ke.writ;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

final class DollInput {
    private static final String VERSION = "2";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Writ.ID, "doll_input"), () -> VERSION, DollInput::compatible, DollInput::compatible);
    private static final Map<ServerPlayer, PendingPress> PRESSES = new WeakHashMap<>();
    private static final Field ACK_SEQUENCE = ObfuscationReflectionHelper.findField(
            ServerGamePacketListenerImpl.class, "f_215200_");
    static BiFunction<InteractionHand, UUID, InteractionResult> clientUse = (hand, target) -> InteractionResult.PASS;

    private static boolean compatible(String version) {
        return VERSION.equals(version) || NetworkRegistry.ABSENT.version().equals(version);
    }

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(DollInput::logout);
        MinecraftForge.EVENT_BUS.addListener(DollInput::changeDimension);
        MinecraftForge.EVENT_BUS.addListener(DollInput::clonePlayer);
        MinecraftForge.EVENT_BUS.addListener(DollInput::stopServer);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, true,
                PlayerInteractEvent.RightClickItem.class, DollInput::cancelPress);
        CHANNEL.messageBuilder(Press.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((press, buf) -> {
                    buf.writeEnum(press.hand());
                    buf.writeUUID(press.target());
                    buf.writeVarInt(press.sequence());
                })
                .decoder(buf -> new Press(buf.readEnum(InteractionHand.class), buf.readUUID(), buf.readVarInt()))
                .consumerMainThread((press, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player != null) markPress(player, press.hand(), press.target(), press.sequence());
                })
                .add();
    }

    static boolean supported(Connection connection) {
        return connection != null && connection.channel() != null && CHANNEL.isRemotePresent(connection);
    }

    static void send(InteractionHand hand, UUID target, int sequence) {
        CHANNEL.sendToServer(new Press(hand, target, sequence));
    }

    static void markPress(ServerPlayer player, InteractionHand hand, UUID target, int sequence) {
        PRESSES.remove(player);
        if (sequence <= 0 || !player.isAlive() || player.isSpectator() || player.isShiftKeyDown()) return;
        var stack = player.getItemInHand(hand);
        if (!stack.is(Writ.STITCHED_DOLL.get()) || player.getCooldowns().isOnCooldown(stack.getItem())
                || !target.equals(StitchedDollItem.target(stack))) return;
        PRESSES.put(player, new PendingPress(new Press(hand, target, sequence), player.serverLevel().dimension()));
    }

    static boolean takePress(ServerPlayer player, InteractionHand hand, UUID target) {
        PendingPress pending = PRESSES.remove(player);
        return pending != null && pending.press().hand() == hand && pending.press().target().equals(target)
                && player.serverLevel().dimension().equals(pending.dimension())
                && player.connection != null && acknowledgedSequence(player.connection) == pending.press().sequence();
    }

    private static void cancelPress(PlayerInteractEvent.RightClickItem event) {
        if (event.isCanceled() && event.getEntity() instanceof ServerPlayer player) PRESSES.remove(player);
    }

    private static int acknowledgedSequence(ServerGamePacketListenerImpl connection) {
        // Vanilla acknowledges the use packet before posting Forge's RightClickItem event.
        // Held-key repeats carry newer prediction numbers, even when processed in the same tick.
        try {
            return ACK_SEQUENCE.getInt(connection);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot read the item-use prediction sequence", exception);
        }
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        PRESSES.remove(event.getEntity());
    }

    private static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        PRESSES.remove(event.getEntity());
    }

    private static void clonePlayer(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer player) PRESSES.remove(player);
    }

    private static void stopServer(ServerStoppedEvent event) {
        PRESSES.clear();
    }

    static boolean direct(ServerPlayer player, InteractionHand hand) {
        if (Writ.DOLL_FOLLOWING.direct(player, hand, player.getItemInHand(hand))) return true;
        player.displayClientMessage(Component.translatable("writ.message.doll_follow_unavailable"), true);
        return false;
    }

    private record Press(InteractionHand hand, UUID target, int sequence) {}
    private record PendingPress(Press press, ResourceKey<Level> dimension) {}
}
