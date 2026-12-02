package ke.writ.crystal.event;

import ke.writ.crystal.cooldown.CooldownTracker;
import ke.writ.crystal.interaction.InteractionGate;
import ke.writ.crystal.item.LightningToolItem;
import ke.writ.crystal.lightning.LightningFeedback;
import ke.writ.crystal.lightning.LightningMode;
import ke.writ.crystal.lightning.LightningModeSelector;
import ke.writ.crystal.lightning.LightningPrototype;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * 阶段 05 雷击工具的实体交互入口，效果由服务端结算。
 *
 * <ul>
 *   <li>沿用普通实体交互事件，在 LOWEST 优先级最后处理并尊重取消结果——这是宿主对「契约豁免」等策略
 *       进行窄服务端否决的入口（宿主取消事件即可阻止雷击），模块不感知宿主的 NBT/交易/权限。</li>
 *   <li>只处理存活的生物目标；非生物目标不拦截，保留原有交互；空中使用不会触发（不会产生实体交互）。</li>
 *   <li>目标必须是同维度、存活、非使用者本人且距离在原型上限内；同一交互只结算一次。</li>
 *   <li>原型冷却只用于雷击动作，与阶段 04 的村民冷却各自结算。</li>
 *   <li>晶石在成功触发后对使用者造成直接接触反噬；法杖不产生该反噬（真实模式的闪电波及/火焰
 *       仍可能伤害使用者，按伤害来源区分）。</li>
 * </ul>
 */
public final class LightningToolEvents {

    private LightningToolEvents() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new LightningToolEvents());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof LightningToolItem tool)) {
            return;
        }
        Entity entity = event.getTarget();
        if (!(entity instanceof LivingEntity target) || target instanceof ArmorStand) {
            // 非生物：雷击不处理，原有实体交互继续。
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
        if (!InteractionGate.tryBegin(player.getUUID(), target.getId(), now)) {
            consumeInteraction(event);
            return;
        }

        LightningPrototype.Validation validation = LightningPrototype.validate(player, target);
        if (validation != LightningPrototype.Validation.OK) {
            LightningFeedback.send(player, LightningFeedback.invalidTarget(validation));
            consumeInteraction(event);
            return;
        }

        if (CooldownTracker.isCoolingDown(player.getUUID(), CooldownTracker.Action.LIGHTNING, now)) {
            consumeInteraction(event);
            return;
        }

        LightningMode mode = LightningModeSelector.modeFor(player);
        LightningPrototype.StrikeResult result = LightningPrototype.strike(player, target, mode);
        if (result.applied() || (mode == LightningMode.REAL && result.succeeded())) {
            if (tool.causesDirectBacklash()) {
                LightningPrototype.applyDirectBacklash(player);
            }
            LightningPrototype.startPrototypeCooldown(player, now);
        } else if (result.succeeded()) {
            // 精准模式下其他模组通过 EntityStruckByLightningEvent 取消了对该目标的结算：
            // 只保留视觉雷击，不造成伤害/转化，也不触发反噬或冷却。
            LightningFeedback.send(player, LightningFeedback.invalidTarget(LightningPrototype.Validation.TARGET_UNAVAILABLE));
        } else {
            LightningFeedback.send(player, LightningFeedback.invalidTarget(result.validation()));
        }
        consumeInteraction(event);
    }

    private static void consumeInteraction(PlayerInteractEvent.EntityInteract event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        LightningPrototype.restoreCooldownOverlay(event.getEntity());
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        LightningPrototype.restoreCooldownOverlay(event.getEntity());
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        LightningPrototype.restoreCooldownOverlay(event.getEntity());
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        LightningModeSelector.clearAll();
    }
}
