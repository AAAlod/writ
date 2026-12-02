package ke.writ.crystal.lightning;

import ke.writ.crystal.CrystalToolsIds;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

/**
 * 阶段 05 原型专用伤害类型 {@code writ:lightning_backlash}（数据包注册）。
 *
 * <p>用于区分「晶石直接接触反噬」与「真实闪电/火焰波及的环境伤害」：真实闪电用原版
 * {@code minecraft:lightning_bolt}，反噬用本类型。</p>
 */
public final class LightningDamageTypes {

    public static final ResourceKey<DamageType> LIGHTNING_BACKLASH = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            new ResourceLocation(CrystalToolsIds.LIGHTNING_BACKLASH_DAMAGE_ID));

    private LightningDamageTypes() {
    }

    /** 构造一次反噬伤害（直接实体是施法者本身，但不把施法者记为攻击来源）。 */
    public static DamageSource backlash(ServerLevel level, ServerPlayer caster) {
        Holder<DamageType> holder = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(LIGHTNING_BACKLASH);
        // causingEntity 留空：否则 ServerPlayer#hurt 的 PvP 检查会把「玩家对玩家」的自伤挡掉。
        return new DamageSource(holder, caster, null);
    }
}
