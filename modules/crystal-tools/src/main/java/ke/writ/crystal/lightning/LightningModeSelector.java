package ke.writ.crystal.lightning;

import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 阶段 05 原型的开发入口：按玩家切换雷击模式，便于对照演示。
 *
 * <p>正式切换方式（附魔）归阶段 06；这里只是原型夹具。未设置时使用 {@link #DEFAULT_MODE}。
 * 运行态只在一次服务端运行内有效，服务器停止时清理。</p>
 */
public final class LightningModeSelector {

    /** 原型默认模式：精准电击（首发建议，见 docs/handoff-05.zh-CN.md）。 */
    public static final LightningMode DEFAULT_MODE = LightningMode.PRECISE;

    private static final Map<UUID, LightningMode> PLAYER_MODES = new HashMap<>();

    private LightningModeSelector() {
    }

    public static LightningMode modeFor(Player player) {
        return PLAYER_MODES.getOrDefault(player.getUUID(), DEFAULT_MODE);
    }

    public static void setMode(UUID playerId, LightningMode mode) {
        PLAYER_MODES.put(playerId, mode);
    }

    public static void clear(UUID playerId) {
        PLAYER_MODES.remove(playerId);
    }

    public static void clearAll() {
        PLAYER_MODES.clear();
    }
}
