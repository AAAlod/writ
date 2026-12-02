package ke.writ.crystal.cooldown;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 按服务端玩家 UUID + 动作分别计时的运行态冷却表。
 *
 * <p>计时会话等于一次服务端运行：换维度、重登都继续使用原截止刻；服务器停止时由
 * {@link #clearAll()} 清理，换存档或重启即开始新的计时会话。两个动作互不锁物品、互不阻塞。</p>
 *
 * <p>本类不引用 Minecraft 类型，时间来源由调用方传入（服务端 {@code MinecraftServer#getTickCount()}），
 * 因此可用普通 JUnit 测试覆盖边界。</p>
 */
public final class CooldownTracker {

    public enum Action {
        CONVERSION,
        EXPERIENCE,
        /** 阶段 05 原型的雷击动作（与阶段 04 的村民动作各自结算）。 */
        LIGHTNING
    }

    private static final int PRUNE_INTERVAL_TICKS = 1200;
    private static final Map<UUID, long[]> DEADLINES = new HashMap<>();
    private static long nextPruneTick = Long.MIN_VALUE;

    private CooldownTracker() {
    }

    /**
     * 返回剩余刻数；0 表示未在冷却。
     *
     * @param now 当前服务端游戏刻
     */
    public static long remainingTicks(UUID playerId, Action action, long now) {
        long[] deadlines = DEADLINES.get(playerId);
        if (deadlines == null) {
            return 0L;
        }
        long deadline = deadlines[action.ordinal()];
        return deadline <= now ? 0L : deadline - now;
    }

    public static boolean isCoolingDown(UUID playerId, Action action, long now) {
        return remainingTicks(playerId, action, now) > 0L;
    }

    /**
     * 开始一条动作冷却。{@code durationTicks <= 0} 表示该动作关闭冷却。
     */
    public static void start(UUID playerId, Action action, long now, int durationTicks) {
        if (now >= nextPruneTick) {
            DEADLINES.values().removeIf(deadlines -> allExpired(deadlines, now));
            nextPruneTick = now + PRUNE_INTERVAL_TICKS;
        }
        long[] deadlines = DEADLINES.get(playerId);
        if (durationTicks <= 0) {
            if (deadlines != null) {
                deadlines[action.ordinal()] = 0L;
                if (allExpired(deadlines, now)) {
                    DEADLINES.remove(playerId);
                }
            }
            return;
        }
        if (deadlines == null) {
            deadlines = new long[Action.values().length];
            DEADLINES.put(playerId, deadlines);
        }
        deadlines[action.ordinal()] = now + durationTicks;
    }

    private static boolean allExpired(long[] deadlines, long now) {
        for (long deadline : deadlines) {
            if (deadline > now) {
                return false;
            }
        }
        return true;
    }

    /** 服务器停止时清理运行态。 */
    public static void clearAll() {
        DEADLINES.clear();
        nextPruneTick = Long.MIN_VALUE;
    }
}
