package ke.writ.crystal.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 服务端存档级配置（{@code world/serverconfig/writ-crystal-tools-server.toml}）。
 *
 * <p>单位为游戏刻，非负整数，0 表示关闭对应动作的冷却。客户端使用服务器同步后的值。</p>
 */
public final class CrystalToolsConfig {

    public static final int DEFAULT_EXPERIENCE_COOLDOWN_TICKS = 100;
    public static final int DEFAULT_CONVERSION_COOLDOWN_TICKS = 1200;

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue EXPERIENCE_COOLDOWN_TICKS;
    public static final ForgeConfigSpec.IntValue CONVERSION_COOLDOWN_TICKS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment(
                        "Enlightenment Crystal cooldowns for this world. Restart the world or server after editing.",
                        "All values are server ticks (20 ticks = 1 second).",
                        "0 disables the cooldown of that action.")
                .push("enlightenment_crystal");
        EXPERIENCE_COOLDOWN_TICKS = builder
                .comment("Cooldown after granting a villager 1 point of trading XP, in ticks.")
                .defineInRange("experience_cooldown_ticks", DEFAULT_EXPERIENCE_COOLDOWN_TICKS, 0, Integer.MAX_VALUE);
        CONVERSION_COOLDOWN_TICKS = builder
                .comment("Cooldown for converting a nitwit into an unemployed villager, in ticks.")
                .defineInRange("conversion_cooldown_ticks", DEFAULT_CONVERSION_COOLDOWN_TICKS, 0, Integer.MAX_VALUE);
        builder.pop();
        SPEC = builder.build();
    }

    private CrystalToolsConfig() {
    }

    /** 服务器或客户端（同步后）可用的经验冷却；配置未加载时回退到默认值。 */
    public static int experienceCooldownTicks() {
        return SPEC.isLoaded() ? EXPERIENCE_COOLDOWN_TICKS.get() : DEFAULT_EXPERIENCE_COOLDOWN_TICKS;
    }

    /** 服务器或客户端（同步后）可用的转化冷却；配置未加载时回退到默认值。 */
    public static int conversionCooldownTicks() {
        return SPEC.isLoaded() ? CONVERSION_COOLDOWN_TICKS.get() : DEFAULT_CONVERSION_COOLDOWN_TICKS;
    }
}
