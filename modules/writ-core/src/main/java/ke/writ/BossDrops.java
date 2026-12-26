package ke.writ;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

/** Server-side single settlement; no boss loot-table modifier or drops event. */
final class BossDrops {
    private static final String SETTLED = "writ:boss_drop_settled";

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void death(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || event.isCanceled() || !entity.level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) return;
        settle(entity, Presets.INSTANCE.currentSnapshot());
    }

    private static void settle(LivingEntity entity, Presets.Snapshot snapshot) {
        var id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (id == null || entity.getPersistentData().getBoolean(SETTLED)) return;
        var base = snapshot.bosses().get(id.toString());
        var independent = snapshot.entities().independent().getOrDefault(id.toString(), List.of());
        if (base == null && independent.isEmpty()) return;
        entity.getPersistentData().putBoolean(SETTLED, true);
        var random = entity.getRandom();
        // Preserve the original chance draw even when the player credit subsequently fails.
        boolean shared = base != null && random.nextDouble() < base.chance();
        var credit = entity.getKillCredit();
        if (!(credit instanceof ServerPlayer player) || player instanceof FakePlayer || player.getServer() == null
                || player.getServer().getPlayerList().getPlayer(player.getUUID()) != player) return;
        var rewards = new Rewards();
        if (shared) Presets.INSTANCE.samplePreset(snapshot, base, random)
                .ifPresent(key -> rewards.deliver(player, Presets.INSTANCE.contractFor(snapshot, key)));
        for (var source : independent) rewards.deliver(player, Presets.INSTANCE.generate(snapshot, source, random));
        if (player.connection != null) rewards.notifyPlayer(player);
    }

    static final class Rewards {
        private int received, dropped;
        private Component name;

        void deliver(ServerPlayer player, ItemStack stack) {
            if (stack.isEmpty()) return;
            var label = stack.getHoverName();
            WritInventory.insert(player.getInventory(), stack);
            if (stack.isEmpty()) {
                received++;
            } else {
                ItemEntity drop = player.drop(stack, false);
                if (drop == null) return;
                glow(drop);
                dropped++;
            }
            name = label;
        }

        void notifyPlayer(ServerPlayer player) {
            if (received + dropped == 0) return;
            player.displayClientMessage(message(), true);
            if (received > 0) player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.35F, 1.5F);
        }

        private Component message() {
            if (received + dropped > 1) return Component.translatable("writ.message.boss_rewards", received, dropped);
            return Component.translatable(received > 0 ? "writ.message.boss_reward" : "writ.message.boss_dropped", name);
        }
    }

    private static final String GLOW_UNTIL = "writ:boss_reward_glow_until";

    static void glow(ItemEntity drop) {
        drop.getPersistentData().putLong(GLOW_UNTIL, drop.level().getGameTime() + 200);
        drop.setGlowingTag(true);
    }

    static void expireGlow(ItemEntity drop, long now) {
        if (!drop.hasGlowingTag()) return;
        var data = drop.getPersistentData();
        if (data.contains(GLOW_UNTIL) && now >= data.getLong(GLOW_UNTIL)) {
            data.remove(GLOW_UNTIL);
            drop.setGlowingTag(false);
        }
    }
}
