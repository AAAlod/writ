package ke.writ;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

final class DollInput {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Writ.ID, "doll_input"), () -> VERSION, DollInput::compatible, DollInput::compatible);
    private static final Map<ServerPlayer, PendingPress> PRESSES = new WeakHashMap<>();
    static BiFunction<InteractionHand, UUID, InteractionResult> clientUse = (hand, target) -> null;

    private static boolean compatible(String version) {
        return VERSION.equals(version) || NetworkRegistry.ABSENT.version().equals(version);
    }

    static void register() {
        CHANNEL.messageBuilder(Press.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((press, buf) -> {
                    buf.writeEnum(press.hand());
                    buf.writeUUID(press.target());
                })
                .decoder(buf -> new Press(buf.readEnum(InteractionHand.class), buf.readUUID()))
                .consumerMainThread((press, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player == null || !player.isAlive() || player.isSpectator() || player.isShiftKeyDown()) return;
                    var stack = player.getItemInHand(press.hand());
                    if (!stack.is(Writ.STITCHED_DOLL.get()) || player.getCooldowns().isOnCooldown(stack.getItem())
                            || !press.target().equals(StitchedDollItem.target(stack))) return;
                    ServerLevel level = player.serverLevel();
                    PRESSES.put(player, new PendingPress(press, level, level.getGameTime()));
                })
                .add();
    }

    static boolean supported(Connection connection) {
        return connection != null && connection.channel() != null && CHANNEL.isRemotePresent(connection);
    }

    static void send(InteractionHand hand, UUID target) {
        CHANNEL.sendToServer(new Press(hand, target));
    }

    static boolean takePress(ServerPlayer player, InteractionHand hand, UUID target) {
        // The client sends this marker immediately before vanilla sends its use packet.
        // Expire it before vanilla's held-key repeat can pick up a canceled click.
        PendingPress pending = PRESSES.remove(player);
        return pending != null && pending.press().hand() == hand && pending.press().target().equals(target)
                && player.serverLevel() == pending.level() && pending.level().getGameTime() - pending.tick() <= 1;
    }

    static boolean direct(ServerPlayer player, InteractionHand hand) {
        if (Writ.DOLL_FOLLOWING.direct(player, hand, player.getItemInHand(hand))) return true;
        player.displayClientMessage(Component.translatable("writ.message.doll_follow_unavailable"), true);
        return false;
    }

    private record Press(InteractionHand hand, UUID target) {}
    private record PendingPress(Press press, ServerLevel level, long tick) {}
}
