package ke.writ.crystal.enlightenment;

import ke.writ.crystal.CrystalToolsIds;
import ke.writ.crystal.cooldown.CooldownTracker;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.UUID;
import java.util.function.BiConsumer;

/** Server-to-client projection of the two authoritative cooldowns. */
public final class EnlightenmentCooldownSync {

    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CrystalToolsIds.NAMESPACE, "enlightenment_cooldowns"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static BiConsumer<Connection, Snapshot> receive = (connection, snapshot) -> {};

    private EnlightenmentCooldownSync() {
    }

    public static void register() {
        CHANNEL.messageBuilder(Snapshot.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Snapshot::encode)
                .decoder(Snapshot::decode)
                .consumerMainThread((snapshot, context) -> receive.accept(context.get().getNetworkManager(), snapshot))
                .add();
    }

    public static void installClientReceiver(BiConsumer<Connection, Snapshot> receiver) {
        receive = receiver;
    }

    public static void sync(ServerPlayer player) {
        if (player.connection != null && player.connection.connection.isConnected()) {
            Snapshot snapshot = Snapshot.capture(player.getUUID(), player.serverLevel().getServer().getTickCount(),
                    player.serverLevel().getGameTime());
            CHANNEL.sendTo(snapshot, player.connection.connection, NetworkDirection.PLAY_TO_CLIENT);
        }
    }

    public record Snapshot(long conversionEnd, int conversionDuration, long experienceEnd) {
        public static final Snapshot EMPTY = new Snapshot(0, 0, 0);

        static Snapshot capture(UUID player, long serverTick, long gameTime) {
            long conversion = CooldownTracker.remainingTicks(player, CooldownTracker.Action.CONVERSION, serverTick);
            long experience = CooldownTracker.remainingTicks(player, CooldownTracker.Action.EXPERIENCE, serverTick);
            // Vanilla shares game time with the client. Translate the server's session-relative deadlines once.
            return new Snapshot(conversion > 0 ? gameTime + conversion : 0,
                    conversion > 0 ? CooldownTracker.durationTicks(player, CooldownTracker.Action.CONVERSION) : 0,
                    experience > 0 ? gameTime + experience : 0);
        }

        public float conversionRemainingFraction(long gameTime, float partialTick) {
            if (conversionDuration <= 0 || gameTime >= conversionEnd) {
                return 0.0F;
            }
            double remaining = conversionEnd - gameTime - (double) partialTick;
            return (float) Math.max(0.0, Math.min(1.0, remaining / conversionDuration));
        }

        public boolean experienceActive(long gameTime) {
            return experienceEnd > gameTime;
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeVarLong(conversionEnd);
            buf.writeVarInt(conversionDuration);
            buf.writeVarLong(experienceEnd);
        }

        static Snapshot decode(FriendlyByteBuf buf) {
            return new Snapshot(buf.readVarLong(), buf.readVarInt(), buf.readVarLong());
        }
    }
}
