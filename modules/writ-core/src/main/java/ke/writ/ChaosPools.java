package ke.writ;

import java.util.*;
import java.util.function.Function;

/** Pure pool construction; resolver returns null for an unknown item or tag. */
final class ChaosPools {
    record Pools(List<String> payment, List<String> result, List<String> warnings, Map<String, Set<String>> exclusions) { }
    static Pools build(Collection<String> all, List<String> exclude, List<String> paymentAllow,
                       List<String> resultAllow, Function<String, Collection<String>> resolver) {
        var warnings = new TreeSet<String>();
        var excluded = resolve(exclude, resolver, warnings);
        var both = resolve(List.of("#writ:chaos_exclusions"), resolver, warnings);
        var paymentExcluded = resolve(List.of("#writ:chaos_payment_exclusions"), resolver, warnings);
        var resultExcluded = resolve(List.of("#writ:chaos_result_exclusions"), resolver, warnings);
        var payment = paymentAllow == null ? new HashSet<>(all) : resolve(paymentAllow, resolver, warnings);
        var result = resultAllow == null ? new HashSet<>(all) : resolve(resultAllow, resolver, warnings);
        if (paymentAllow != null || resultAllow != null) {
            var registered = new HashSet<>(all);
            if (paymentAllow != null) payment.retainAll(registered);
            if (resultAllow != null) result.retainAll(registered);
        }
        var policy = new LinkedHashMap<String, Set<String>>();
        policy.put("hard", ChaosSampler.HARD_DENY);
        policy.put("exclude", Set.copyOf(excluded));
        policy.put("#writ:chaos_exclusions", Set.copyOf(both));
        policy.put("#writ:chaos_payment_exclusions", Set.copyOf(paymentExcluded));
        policy.put("#writ:chaos_result_exclusions", Set.copyOf(resultExcluded));
        if (paymentAllow != null) policy.put("!payment_allow", missing(all, payment));
        if (resultAllow != null) policy.put("!result_allow", missing(all, result));
        excluded.addAll(both);
        payment.removeAll(ChaosSampler.HARD_DENY); result.removeAll(ChaosSampler.HARD_DENY);
        payment.removeAll(excluded); result.removeAll(excluded);
        payment.removeAll(paymentExcluded); result.removeAll(resultExcluded);
        return new Pools(payment.stream().sorted().toList(), result.stream().sorted().toList(), List.copyOf(warnings), Map.copyOf(policy));
    }
    private static Set<String> missing(Collection<String> all, Set<String> allowed) {
        var denied = new HashSet<>(all);
        denied.removeAll(allowed);
        return Set.copyOf(denied);
    }
    private static Set<String> resolve(List<String> entries, Function<String, Collection<String>> resolver, Set<String> warnings) {
        var values = new HashSet<String>();
        for (String entry : entries) {
            Collection<String> found = resolver.apply(entry);
            if (found == null) warnings.add("unknown item or tag: " + entry); else values.addAll(found);
        }
        return values;
    }
}
