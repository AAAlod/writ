package ke.writ.crystal.enlightenment;

import ke.writ.crystal.cooldown.CooldownTracker;
import ke.writ.crystal.config.CrystalToolsConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;

/**
 * 点化晶石的服务端结算逻辑（每次交互最多一个动作）。
 *
 * <p>顺序：幼年 → 拒绝；傻子 → 转化（受转化冷却限制）；无职业 → 拒绝；满级 → 拒绝；其余在职村民 →
 * 加 1 点交易经验（受经验冷却限制）。失败/拒绝不会启动冷却，也不会修改实体状态。</p>
 */
public final class EnlightenmentLogic {

    private EnlightenmentLogic() {
    }

    /**
     * 对一个成年村民执行点化。调用方必须已确认服务端权威、目标存活、同维度。
     *
     * @return 结论与（冷却时的）剩余刻数
     */
    public static EnlightenmentResult tryUse(ServerPlayer player, Villager villager) {
        long now = player.getServer().getTickCount();

        if (villager.isBaby()) {
            return EnlightenmentResult.refused(EnlightenmentOutcome.REFUSED_BABY);
        }

        VillagerData data = villager.getVillagerData();
        VillagerProfession profession = data.getProfession();

        if (profession == VillagerProfession.NITWIT) {
            long remaining = CooldownTracker.remainingTicks(player.getUUID(), CooldownTracker.Action.CONVERSION, now);
            if (remaining > 0L) {
                return EnlightenmentResult.cooldown(EnlightenmentOutcome.COOLDOWN_CONVERSION, remaining);
            }
            convertNitwit(villager);
            CooldownTracker.start(player.getUUID(), CooldownTracker.Action.CONVERSION, now,
                    CrystalToolsConfig.conversionCooldownTicks());
            return EnlightenmentResult.success(EnlightenmentOutcome.SUCCESS_CONVERSION);
        }

        if (profession == VillagerProfession.NONE) {
            return EnlightenmentResult.refused(EnlightenmentOutcome.REFUSED_UNEMPLOYED);
        }

        if (data.getLevel() >= VillagerData.MAX_VILLAGER_LEVEL) {
            return EnlightenmentResult.refused(EnlightenmentOutcome.REFUSED_MASTER);
        }

        long remaining = CooldownTracker.remainingTicks(player.getUUID(), CooldownTracker.Action.EXPERIENCE, now);
        if (remaining > 0L) {
            return EnlightenmentResult.cooldown(EnlightenmentOutcome.COOLDOWN_EXPERIENCE, remaining);
        }
        addTradeExperience(villager);
        CooldownTracker.start(player.getUUID(), CooldownTracker.Action.EXPERIENCE, now,
                CrystalToolsConfig.experienceCooldownTicks());
        return EnlightenmentResult.success(EnlightenmentOutcome.SUCCESS_EXPERIENCE);
    }

    /**
     * 傻子村民 → 一级、零交易 XP 的无职业村民。保留同一实体、UUID、年龄与村民外观；
     * 旧职业与旧交易不恢复（原版 setVillagerData 在职业变化时清空报价缓存）。
     */
    static void convertNitwit(Villager villager) {
        VillagerData converted = villager.getVillagerData()
                .setProfession(VillagerProfession.NONE)
                .setLevel(VillagerData.MIN_VILLAGER_LEVEL);
        villager.setVillagerData(converted);
        villager.setVillagerXp(0);
        if (villager.level() instanceof ServerLevel serverLevel) {
            // 职业变了，原版需要在核心活动里重新取得可就业的 POI 行为；与 AssignProfessionFromJobSite 的做法一致。
            villager.refreshBrain(serverLevel);
        }
    }

    /**
     * 恰好加 1 点村民交易经验；到达原版阈值时执行原版职业成长路径（升级并追加当级交易），
     * 保留已有报价、使用次数与其他交易状态。
     *
     * <p>原版交易路径（{@code Villager#rewardTradeXp}）在跨过阈值时只把升级排进
     * {@code updateMerchantTimer}（40 tick 后由 {@code customServerAiStep} 执行），不会立即升级。
     * 点化改成立即升级（原有验收要求），因此必须先吸收这条已排队的原版升级：清掉
     * {@code increaseProfessionLevelOnUpdate}，让随后的立即升级复用同一阈值，避免同一阈值升两级。
     * 计时字段与待升级标记都不写入 NBT，所以立即升级同时保证保存/重载不会丢失这次升级。</p>
     */
    static void addTradeExperience(Villager villager) {
        villager.setVillagerXp(villager.getVillagerXp() + 1);

        VillagerData data = villager.getVillagerData();
        boolean crossedThreshold = VillagerData.canLevelUp(data.getLevel())
                && villager.getVillagerXp() >= VillagerData.getMaxXpPerLevel(data.getLevel());
        if (crossedThreshold) {
            // 吸收原版 rewardTradeXp 排队的延迟升级（字段由 accesstransformer.cfg 打开为 public）。
            villager.increaseProfessionLevelOnUpdate = false;
        }

        // 先让原版懒加载补齐当前等级报价，再走原版成长，避免只生成新等级的部分报价。
        villager.getOffers();
        while (VillagerData.canLevelUp(villager.getVillagerData().getLevel())
                && villager.getVillagerXp() >= VillagerData.getMaxXpPerLevel(villager.getVillagerData().getLevel())) {
            villager.increaseMerchantCareer();
        }
    }
}
