package ke.writ.crystal.lightning;

import ke.writ.crystal.CrystalToolsModule;
import ke.writ.crystal.cooldown.CooldownTracker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.ForgeEventFactory;

/**
 * 阶段 05 雷击原型（服务端核心结算）。
 *
 * <p>两种模式都生成原版闪电实体，但结算路径不同：</p>
 * <ul>
 *   <li><b>真实闪电</b>：正常加入原版 {@link LightningBolt}。原版 tick 会按半径结算伤害/点燃/转化，
 *       并触发 {@code ForgeEventFactory.onEntityStruckByLightning} 与进度触发器。通过 Forge 的
 *       {@link LightningBolt#setDamage(float)} 把伤害降到 {@link #LOW_TARGET_DAMAGE} 以满足「低伤」，
 *       但半径内所有实体都会按该伤害与火焰/波及结算，且会点燃地面——这是「低伤」的实际限制。</li>
 *   <li><b>精准电击</b>：生成 {@code setVisualOnly(true)} 的闪电实体（只做视觉/音效，原版不会结算
 *       伤害与转化），然后仅对指定目标手工走一遍 Forge 兼容入口
 *       {@code onEntityStruckByLightning} + {@link LivingEntity#thunderHit}，复用原版转化逻辑。
 *       限制：visualOnly 仍会触发避雷针充能、铜块除锈与 {@code LIGHTNING_STRIKE} 游戏事件；
 *       手工路径不写原版 {@code hitEntities}、不触发 {@code CHANNELED_LIGHTNING} 等进度触发器。</li>
 * </ul>
 *
 * <p>原型参数均为临时值，已在交接记录中标注。</p>
 */
public final class LightningPrototype {

    private static final String TOOL_LIGHTNING = "writ:crystal_tool_lightning";

    /**
     * 原型临时参数：合法目标距离上限（格）。
     *
     * <p>取 6.0 与 Forge 服务端实体交互入口的距离闸门一致（{@code canReachRaw(entity, 3.0)}
     * = 原版 ENTITY_REACH 3.0 + 3.0 容差）；正常客户端从 3 格左右开始拾取目标，因此 6 格是服务端会
     * 接受、但玩家实际几乎不可达的上限，用于兜底；原型不再放宽到超过服务端闸门的 8 格。</p>
     */
    public static final double MAX_TARGET_DISTANCE = 6.0D;

    /** 原型临时参数：目标所受雷击伤害（真实闪电通过 Forge API 覆写原版 5.0）。 */
    public static final float LOW_TARGET_DAMAGE = 3.0F;

    /** 原型临时参数：晶石直接接触反噬伤害（法杖免除）。 */
    public static final float DIRECT_BACKLASH_DAMAGE = 2.0F;

    /** 原型临时参数：雷击冷却（游戏刻，仅原型用）。 */
    public static final int PROTOTYPE_COOLDOWN_TICKS = 100;

    public enum Validation {
        OK,
        TARGET_UNAVAILABLE,
        SELF_TARGET,
        WRONG_LEVEL,
        TOO_FAR,
        BOLT_SPAWN_FAILED
    }

    public record StrikeResult(Validation validation, LightningMode mode, boolean boltSpawned,
                               boolean appliedToTarget) {
        public boolean succeeded() {
            return this.validation == Validation.OK && this.boltSpawned;
        }

        /** 是否已同步对目标执行精准结算；真实模式由闪电实体后续结算。 */
        public boolean applied() {
            return this.succeeded() && this.appliedToTarget;
        }
    }

    private LightningPrototype() {
    }

    /** 供宿主区别晶石工具生成的雷电与自然雷电等其他来源。 */
    public static boolean isToolLightning(LightningBolt bolt) {
        return bolt.getPersistentData().getBoolean(TOOL_LIGHTNING);
    }

    /** 服务端侧目标校验：存活、不是自己、同维度、距离合法。 */
    public static Validation validate(ServerPlayer caster, LivingEntity target) {
        if (!target.isAlive() || target.isRemoved()) {
            return Validation.TARGET_UNAVAILABLE;
        }
        if (target == caster) {
            return Validation.SELF_TARGET;
        }
        if (target.level() != caster.level()) {
            return Validation.WRONG_LEVEL;
        }
        if (caster.distanceToSqr(target) > MAX_TARGET_DISTANCE * MAX_TARGET_DISTANCE) {
            return Validation.TOO_FAR;
        }
        return Validation.OK;
    }

    /**
     * 对单个存活的合法目标触发一次原型雷击。调用方负责冷却与交互结算（见 LightningToolEvents）。
     */
    public static StrikeResult strike(ServerPlayer caster, LivingEntity target, LightningMode mode) {
        Validation validation = validate(caster, target);
        if (validation != Validation.OK) {
            return new StrikeResult(validation, mode, false, false);
        }
        ServerLevel level = caster.serverLevel();
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) {
            return new StrikeResult(Validation.BOLT_SPAWN_FAILED, mode, false, false);
        }
        // 闪电实体放在目标脚部 + 0.5 格（目标所在方块中部）：原版用 y-1e-6 取落点方块，
        // 这样落点方块就是目标所在方块而不是脚下地面，真实模式的点燃与落点语义才正确。
        bolt.moveTo(target.getX(), target.getY() + 0.5D, target.getZ());
        bolt.setCause(caster);
        bolt.setDamage(LOW_TARGET_DAMAGE);
        bolt.getPersistentData().putBoolean(TOOL_LIGHTNING, true);
        boolean precise = mode == LightningMode.PRECISE;
        bolt.setVisualOnly(precise);
        if (!level.addFreshEntity(bolt)) {
            return new StrikeResult(Validation.BOLT_SPAWN_FAILED, mode, false, false);
        }

        if (precise) {
            if (ForgeEventFactory.onEntityStruckByLightning(target, bolt)) {
                // 其他模组取消了对该目标的雷击结算：只保留视觉实体，不伤害、不转化。
                return new StrikeResult(Validation.OK, mode, true, false);
            }
            target.thunderHit(level, bolt);
            return new StrikeResult(Validation.OK, mode, true, true);
        }
        // 真实模式的逐实体结算由原版 bolt tick 延迟执行（含 Forge EntityStruckByLightningEvent 的取消语义）。
        return new StrikeResult(Validation.OK, mode, true, false);
    }

    /** 晶石直接接触反噬；法杖不调用。 */
    public static boolean applyDirectBacklash(ServerPlayer caster) {
        return caster.hurt(LightningDamageTypes.backlash(caster.serverLevel(), caster), DIRECT_BACKLASH_DAMAGE);
    }

    public static long startPrototypeCooldown(ServerPlayer caster, long now) {
        CooldownTracker.start(caster.getUUID(), CooldownTracker.Action.LIGHTNING, now, PROTOTYPE_COOLDOWN_TICKS);
        showCooldownOverlay(caster, PROTOTYPE_COOLDOWN_TICKS);
        return PROTOTYPE_COOLDOWN_TICKS;
    }

    /** Restores both overlays when the client receives a new player state. */
    public static void restoreCooldownOverlay(Player entity) {
        if (entity instanceof ServerPlayer player) {
            long now = player.serverLevel().getServer().getTickCount();
            int remaining = (int) CooldownTracker.remainingTicks(player.getUUID(), CooldownTracker.Action.LIGHTNING, now);
            if (remaining > 0) {
                showCooldownOverlay(player, remaining);
            }
        }
    }

    private static void showCooldownOverlay(ServerPlayer player, int remainingTicks) {
        var itemCooldowns = player.getCooldowns();
        itemCooldowns.addCooldown(CrystalToolsModule.LIGHTNING_CRYSTAL.get(), remainingTicks);
        itemCooldowns.addCooldown(CrystalToolsModule.LIGHTNING_STAFF.get(), remainingTicks);
    }
}
