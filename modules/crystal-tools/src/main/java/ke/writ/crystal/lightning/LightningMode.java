package ke.writ.crystal.lightning;

/**
 * 阶段 05 原型的两种雷击模式。
 *
 * <ul>
 *   <li>{@link #REAL}：生成原版 {@code LightningBolt}，完全走原版结算（伤害/火焰/波及/转化）。</li>
 *   <li>{@link #PRECISE}：生成只视觉不结算的原版闪电，然后手工只对指定目标复用
 *       {@code Entity#thunderHit}（含原版转化）。</li>
 * </ul>
 */
public enum LightningMode {

    REAL("writ.crystal.lightning.mode.real"),
    PRECISE("writ.crystal.lightning.mode.precise");

    private final String translationKey;

    LightningMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return this.translationKey;
    }
}
