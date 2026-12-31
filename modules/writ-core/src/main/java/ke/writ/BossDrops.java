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
        var rewards = new Rewards(entity);
        if (shared) Presets.INSTANCE.samplePreset(snapshot, base, random)
                .ifPresent(key -> rewards.deliver(player, Presets.INSTANCE.contractFor(snapshot, key)));
        for (var source : independent) rewards.deliver(player, Presets.INSTANCE.generate(snapshot, source, random));
        if (player.connection != null) rewards.notifyPlayer(player);
    }

    static final class Rewards {
        private final LivingEntity boss;
        private int received, dropped, unconfirmed;
        private Component name;

        Rewards(LivingEntity boss) {
            this.boss = boss;
        }

        void deliver(ServerPlayer player, ItemStack stack) {
            if (stack.isEmpty()) return;
            var label = stack.getHoverName();
            // ServerPlayer.restoreFrom(old, false) only carries these inventories across death.
            if (player.isAlive() || player.isSpectator() || player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY))
                WritInventory.insert(player.getInventory(), stack);
            if (stack.isEmpty()) {
                received++;
            } else {
                String preset = stack.hasTag() ? stack.getTag().getString("preset_id") : "";
                ItemStack expected = stack.copy();
                ItemEntity drop = player.drop(stack, false);
                // Forge may return an ItemEntity even when its join was cancelled or its contents changed.
                if (drop == null || !drop.isAddedToWorld() || drop.isRemoved() || !ItemStack.matches(expected, drop.getItem())
                        || player.serverLevel().getEntity(drop.getUUID()) != drop) {
                    unconfirmed++;
                    Writ.LOG.warn("Unconfirmed Writ reward {} for player {} from {} ({}); no automatic retry",
                            preset, player.getUUID(), ForgeRegistries.ENTITY_TYPES.getKey(boss.getType()), boss.getUUID());
                    return;
                }
                glow(drop);
                dropped++;
            }
            name = label;
        }

        void notifyPlayer(ServerPlayer player) {
            if (received + dropped + unconfirmed == 0) return;
            boolean dead = !player.isAlive();
            player.displayClientMessage(message(dead), !dead);
            if (received > 0) player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.35F, 1.5F);
        }

        private Component message(boolean dead) {
            if (unconfirmed > 0)
                return Component.translatable(dead ? "writ.message.boss_death_unconfirmed" : "writ.message.boss_unconfirmed",
                        received, dropped, unconfirmed);
            if (received + dropped > 1)
                return Component.translatable(dead ? "writ.message.boss_death_rewards" : "writ.message.boss_rewards",
                        received, dropped);
            if (received > 0) return Component.translatable("writ.message.boss_reward", name);
            return Component.translatable(dead ? "writ.message.boss_death_dropped" : "writ.message.boss_dropped", name);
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
