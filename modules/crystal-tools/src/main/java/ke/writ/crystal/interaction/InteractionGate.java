package ke.writ.crystal.interaction;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 同一次实体交互只结算一次的闸门。
 *
 * <p>服务端正常只收到每个交互动作一个实体交互包；本闸门额外挡住同一玩家、同一目标在同一游戏刻内的
 * 重复结算（例如异常客户端在同一刻连发主/副手交互包），保证「单次交互最多结算一次」。不同目标或
 * 不同游戏刻不受影响。</p>
 */
public final class InteractionGate {

    private static final Map<UUID, Set<Integer>> TARGETS_BY_PLAYER = new HashMap<>();
    private static long currentTick = Long.MIN_VALUE;

    private InteractionGate() {
    }

    /**
     * 尝试开启一次交互结算。
     *
     * @return true 表示本次交互可以结算；false 表示该玩家本刻已尝试对这个目标结算，应跳过
     */
    public static boolean tryBegin(UUID playerId, int targetEntityId, long nowTick) {
        if (currentTick != nowTick) {
            TARGETS_BY_PLAYER.clear();
            currentTick = nowTick;
        }
        return TARGETS_BY_PLAYER.computeIfAbsent(playerId, ignored -> new HashSet<>()).add(targetEntityId);
    }

    /** 服务器停止时清理运行态。 */
    public static void clearAll() {
        TARGETS_BY_PLAYER.clear();
        currentTick = Long.MIN_VALUE;
    }
}
