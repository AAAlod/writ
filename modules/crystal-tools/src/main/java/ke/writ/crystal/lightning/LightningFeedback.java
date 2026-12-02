package ke.writ.crystal.lightning;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** 阶段 05 原型的可翻译反馈（原版 action bar 组件）。 */
public final class LightningFeedback {

    public static final String SUCCESS_REAL = "writ.crystal.lightning.feedback.real";
    public static final String SUCCESS_PRECISE = "writ.crystal.lightning.feedback.precise";
    public static final String COOLDOWN = "writ.crystal.lightning.feedback.cooldown";
    public static final String TOO_FAR = "writ.crystal.lightning.feedback.too_far";
    public static final String BOLT_SPAWN_FAILED = "writ.crystal.lightning.feedback.spawn_failed";
    public static final String INVALID_TARGET = "writ.crystal.lightning.feedback.invalid_target";

    private LightningFeedback() {
    }

    public static Component success(LightningMode mode) {
        return Component.translatable(mode == LightningMode.REAL ? SUCCESS_REAL : SUCCESS_PRECISE);
    }

    public static Component cooldown(long remainingTicks) {
        return Component.translatable(COOLDOWN, remainingSeconds(remainingTicks));
    }

    public static Component invalidTarget(LightningPrototype.Validation validation) {
        if (validation == LightningPrototype.Validation.TOO_FAR) {
            return Component.translatable(TOO_FAR, String.valueOf((int) LightningPrototype.MAX_TARGET_DISTANCE));
        }
        return Component.translatable(validation == LightningPrototype.Validation.BOLT_SPAWN_FAILED
                ? BOLT_SPAWN_FAILED : INVALID_TARGET);
    }

    public static void send(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }

    public static int remainingSeconds(long remainingTicks) {
        return (int) ((remainingTicks + 19L) / 20L);
    }
}
