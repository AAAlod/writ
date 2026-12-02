package ke.writ.crystal.enlightenment;

/**
 * 点化晶石对目标村民的处理结论。每次操作最多令一个动作生效。
 */
public enum EnlightenmentOutcome {

    SUCCESS_CONVERSION("writ.crystal.enlightenment.success.conversion", false),
    SUCCESS_EXPERIENCE("writ.crystal.enlightenment.success.experience", false),
    REFUSED_BABY("writ.crystal.enlightenment.refused.baby", false),
    REFUSED_UNEMPLOYED("writ.crystal.enlightenment.refused.unemployed", false),
    REFUSED_MASTER("writ.crystal.enlightenment.refused.master", false),
    COOLDOWN_CONVERSION("writ.crystal.enlightenment.cooldown.conversion", true),
    COOLDOWN_EXPERIENCE("writ.crystal.enlightenment.cooldown.experience", true);

    private final String translationKey;
    private final boolean cooldown;

    EnlightenmentOutcome(String translationKey, boolean cooldown) {
        this.translationKey = translationKey;
        this.cooldown = cooldown;
    }

    public String translationKey() {
        return this.translationKey;
    }

    /** 该结论是否需要带剩余时间参数。 */
    public boolean isCooldown() {
        return this.cooldown;
    }
}
