package ke.writ.crystal.interaction;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 同一次实体交互只结算一次的闸门。
 *
 * <p>服务端正常只收到每个交互动作一个实体交互包；本闸门额外挡住同一玩家、同一目标在同一游戏刻内的
 * 重复结算（例如异常客户端在同一刻连发主/副手交互包），保证「单次交互最多结算一次」。不同目标或
 * 不同游戏刻不受影响。</p>
 */
public final class InteractionGate {

    private record Attempt(int targetEntityId, long tick) {
    }

    private static final Map<UUID, Attempt> LAST_ATTEMPTS = new HashMap<>();

    private InteractionGate() {
    }

    /**
     * 尝试开启一次交互结算。
     *
     * @return true 表示本次交互可以结算；false 表示与上一次结算相同（同目标同刻），应跳过
     */
    public static boolean tryBegin(UUID playerId, int targetEntityId, long nowTick) {
        Attempt previous = LAST_ATTEMPTS.get(playerId);
        if (previous != null && previous.tick() == nowTick && previous.targetEntityId() == targetEntityId) {
            return false;
        }
        LAST_ATTEMPTS.put(playerId, new Attempt(targetEntityId, nowTick));
        return true;
    }

    /** 服务器停止时清理运行态。 */
    public static void clearAll() {
        LAST_ATTEMPTS.clear();
    }
}
