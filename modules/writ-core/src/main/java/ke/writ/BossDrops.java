package ke.writ;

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
        var snapshot = Presets.INSTANCE.currentSnapshot();
        var id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        var boss = id == null ? null : snapshot.bosses().get(id.toString());
        if (boss == null || entity.getPersistentData().getBoolean(SETTLED)) return;
        entity.getPersistentData().putBoolean(SETTLED, true);
        var random = entity.getRandom();
        if (random.nextDouble() >= boss.chance()) return;
        var credit = entity.getKillCredit();
        if (!(credit instanceof ServerPlayer player) || player instanceof FakePlayer || player.getServer() == null
                || player.getServer().getPlayerList().getPlayer(player.getUUID()) != player) return;
        ItemStack stack = Presets.INSTANCE.samplePreset(snapshot, boss, random)
                .map(preset -> Presets.INSTANCE.contractFor(snapshot, preset)).orElse(ItemStack.EMPTY);
        if (stack.isEmpty()) return;
        Component name = stack.getHoverName();
        if (player.getInventory().add(stack)) {
            if (player.connection != null) {
                player.displayClientMessage(Component.translatable("writ.message.boss_reward", name), true);
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.35F, 1.5F);
            }
        } else if (!stack.isEmpty()) {
            ItemEntity drop = player.drop(stack, false);
            if (drop == null) return;
            drop.getPersistentData().putLong(GLOW_UNTIL, drop.level().getGameTime() + 200);
            drop.setGlowingTag(true);
            if (player.connection != null) player.displayClientMessage(Component.translatable("writ.message.boss_dropped", name), true);
        }
    }

    private static final String GLOW_UNTIL = "writ:boss_reward_glow_until";

    static void expireGlow(ItemEntity drop, long now) {
        if (!drop.hasGlowingTag()) return;
        var data = drop.getPersistentData();
        if (data.contains(GLOW_UNTIL) && now >= data.getLong(GLOW_UNTIL)) {
            data.remove(GLOW_UNTIL);
            drop.setGlowingTag(false);
        }
    }
}
