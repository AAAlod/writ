package ke.writ.crystal.enlightenment;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * 点化晶石的可翻译文字反馈（原版 action bar / 聊天组件，客户端可直接呈现）。
 */
public final class EnlightenmentFeedback {

    private EnlightenmentFeedback() {
    }

    public static void send(ServerPlayer player, EnlightenmentOutcome outcome) {
        String key = outcome.translationKey();
        if (key != null) {
            player.displayClientMessage(Component.translatable(key), true);
        }
    }
}
