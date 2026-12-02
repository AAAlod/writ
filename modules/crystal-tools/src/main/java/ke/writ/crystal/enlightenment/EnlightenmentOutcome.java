package ke.writ.crystal.enlightenment;

import org.jetbrains.annotations.Nullable;

/**
 * 点化晶石对目标村民的处理结论。每次操作最多令一个动作生效。
 */
public enum EnlightenmentOutcome {

    SUCCESS_CONVERSION("writ.crystal.enlightenment.success.conversion"),
    SUCCESS_EXPERIENCE("writ.crystal.enlightenment.success.experience"),
    REFUSED_BABY("writ.crystal.enlightenment.refused.baby"),
    REFUSED_UNEMPLOYED("writ.crystal.enlightenment.refused.unemployed"),
    REFUSED_MASTER("writ.crystal.enlightenment.refused.master"),
    COOLDOWN_CONVERSION(null),
    COOLDOWN_EXPERIENCE(null);

    private final String translationKey;

    EnlightenmentOutcome(@Nullable String translationKey) {
        this.translationKey = translationKey;
    }

    @Nullable
    public String translationKey() {
        return this.translationKey;
    }

    public boolean updatesCooldownDisplay() {
        return switch (this) {
            case SUCCESS_CONVERSION, SUCCESS_EXPERIENCE, COOLDOWN_CONVERSION, COOLDOWN_EXPERIENCE -> true;
            case REFUSED_BABY, REFUSED_UNEMPLOYED, REFUSED_MASTER -> false;
        };
    }
}
