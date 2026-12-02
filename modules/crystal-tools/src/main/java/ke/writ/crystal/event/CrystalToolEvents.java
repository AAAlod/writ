package ke.writ.crystal.event;

import ke.writ.crystal.cooldown.CooldownTracker;
import ke.writ.crystal.enlightenment.EnlightenmentCooldownSync;
import ke.writ.crystal.enlightenment.EnlightenmentFeedback;
import ke.writ.crystal.enlightenment.EnlightenmentLogic;
import ke.writ.crystal.enlightenment.EnlightenmentOutcome;
import ke.writ.crystal.interaction.InteractionGate;
import ke.writ.crystal.item.EnlightenmentCrystalItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * 点化晶石的实体交互入口，效果由服务端结算。
 *
 * <p>使用 Forge 普通实体交互事件（{@link PlayerInteractEvent.EntityInteract}），在 LOWEST 优先级
 * 最后处理并检查取消状态：其他监听器在更早位置取消/拦截时不抢先写入状态。非村民目标不拦截，
 * 原有交互继续。冷却运行态在服务器停止时清理。</p>
 */
public final class CrystalToolEvents {

    private CrystalToolEvents() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new CrystalToolEvents());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled()) {
            // 遵守其他监听器取消普通实体交互的结果。
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof EnlightenmentCrystalItem)) {
            return;
        }
        Entity target = event.getTarget();
        if (!(target instanceof Villager villager) || !villager.isAlive() || villager.level() != event.getLevel()) {
            // 非村民（或不可用目标）：点化不处理，保留原有实体交互。
            return;
        }
        if (event.getLevel().isClientSide()) {
            // Forge 已发送本次实体交互，客户端消费结果可阻止同次点击回退到副手。
            consumeInteraction(event);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        long now = player.getServer().getTickCount();
        if (!InteractionGate.tryBegin(player.getUUID(), villager.getId(), now)) {
            // 同一次交互已经结算过，只消费掉重复结算。
            consumeInteraction(event);
            return;
        }

        EnlightenmentOutcome outcome = EnlightenmentLogic.tryUse(player, villager);
        if (outcome.updatesCooldownDisplay()) {
            EnlightenmentCooldownSync.sync(player);
        }
        EnlightenmentFeedback.send(player, outcome);
        consumeInteraction(event);
    }

    private static void consumeInteraction(PlayerInteractEvent.EntityInteract event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        EnlightenmentCooldownSync.sync((ServerPlayer) event.getEntity());
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        EnlightenmentCooldownSync.sync((ServerPlayer) event.getEntity());
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        EnlightenmentCooldownSync.sync((ServerPlayer) event.getEntity());
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        CooldownTracker.clearAll();
        InteractionGate.clearAll();
    }
}
