package ke.writ.crystal.enlightenment;

/** 点化晶石一次结算的结论与冷却剩余刻数。 */
public record EnlightenmentResult(EnlightenmentOutcome outcome, long remainingTicks) {

    static EnlightenmentResult success(EnlightenmentOutcome outcome) {
        return new EnlightenmentResult(outcome, 0L);
    }

    static EnlightenmentResult refused(EnlightenmentOutcome outcome) {
        return new EnlightenmentResult(outcome, 0L);
    }

    static EnlightenmentResult cooldown(EnlightenmentOutcome outcome, long remainingTicks) {
        return new EnlightenmentResult(outcome, Math.max(0L, remainingTicks));
    }
}
