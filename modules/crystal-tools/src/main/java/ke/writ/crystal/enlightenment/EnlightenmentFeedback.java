package ke.writ.crystal.enlightenment;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * 点化晶石的可翻译文字反馈（原版 action bar / 聊天组件，客户端可直接呈现）。
 */
public final class EnlightenmentFeedback {

    private EnlightenmentFeedback() {
    }

    /** 构造反馈组件；冷却结论带剩余秒数参数，其余结论无参数。 */
    public static Component format(EnlightenmentResult result) {
        EnlightenmentOutcome outcome = result.outcome();
        if (outcome.isCooldown()) {
            return Component.translatable(outcome.translationKey(), remainingSeconds(result.remainingTicks()));
        }
        return Component.translatable(outcome.translationKey());
    }

    /** 以 opus 方式发给玩家（action bar，原版客户端可直接显示，不刷聊天栏）。 */
    public static void send(ServerPlayer player, EnlightenmentResult result) {
        player.displayClientMessage(format(result), true);
    }

    /** 剩余刻数向上取整到秒。 */
    public static int remainingSeconds(long remainingTicks) {
        return (int) ((remainingTicks + 19L) / 20L);
    }
}
