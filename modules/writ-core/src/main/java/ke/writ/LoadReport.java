package ke.writ;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;

/** Read-only projections of the published reload. No random sampling, world reads or pack access. */
final class LoadReport {
    private static final Pattern REF = Pattern.compile("[a-z0-9_.-]+:(?:writs/)?(?:loot/(?:pools|sources|bosses)/|presets/|hero_gifts/|chaos/)[a-z0-9_./-]+");
    private final Presets.Snapshot s;
    final Set<String> natural = new HashSet<>(), random = new HashSet<>(), general = new HashSet<>();
    final List<String> errors, warnings, skipped;

    LoadReport(Presets.Snapshot s) {
        this.s = s;
        for (var c : s.candidates()) {
            natural.add(c.id());
            var p = s.presets().get(ResourceLocation.parse(c.id()));
            var pool = s.pools().get(c.rarity());
            if (p.generalLoot() && pool.weight() > 0 && pool.kind().equals("rarity") && Writ.generalLootChance() > 0)
                general.add(c.id());
        }
        Presets.randomCandidates(s, Presets.validProfessions()).forEach(c -> random.add(c.id()));
        errors = Stream.of(s.layers().errors(), s.chests().errors(), s.entities().errors(), s.gifts().errors().values())
                .flatMap(Collection::stream).distinct().sorted().toList();
        skipped = s.layers().skipped();

        var issues = new TreeSet<>(s.layers().warnings());
        var sources = new ArrayList<>(s.rolls().draws().keySet());
        var keys = new HashSet<>(Set.of("writ:general"));
        var reachable = new HashSet<>(general);
        s.rolls().draws().forEach((source, draw) -> {
            source.declarations().forEach(d -> keys.add(d.key()));
            if (draw.tiers().isEmpty()) issues.add(source.resourceId() + ": no candidates for " + source.lootTable());
            if (source.chance() > 0) for (var tier : draw.tiers()) for (var c : tier.entries()) reachable.add(c.id());
        });
        s.presets().forEach((id, p) -> {
            var resource = CommandReport.file("preset", id);
            for (var key : p.sources()) if (!keys.contains(key)) issues.add(resource + ": unknown source " + key);
            if (natural.contains(id.toString()) && !reachable.contains(id.toString())) issues.add(resource + ": unreachable");
            if (Presets.INSTANCE.activeMode() == ObtainMode.CRAFT_9 && p.modes().contains("CRAFT_9")
                    && p.weight() > 0 && Presets.hasChaosResult(p)) issues.add(resource + ": CRAFT_9");
        });
        var unlocks = Presets.unlockCandidates(s.presets(), s.candidates());
        issues.addAll(ObtainMode.diagnostics(Presets.INSTANCE.activeMode(), unlocks, s.rarities(), sources,
                Presets.generalUnlockReachable(s.presets(), s.pools(), unlocks, Writ.generalLootChance())));
        warnings = List.copyOf(issues);
    }

    static List<ResourceLocation> references(String issue) {
        // Legacy loader messages carry either a file ID or a logical resource ID.
        var files = new ArrayList<ResourceLocation>();
        var matcher = REF.matcher(issue);
        while (matcher.find()) {
            String token = matcher.group();
            if (token.contains(":writs/")) token = token.replace(":writs/", ":").replaceFirst("\\.json$", "");
            var file = ResourceLocation.tryParse(token);
            if (file != null) files.add(file);
        }
        if (issue.startsWith("legacy global") || issue.startsWith("writ:loot/global"))
            files.add(ResourceLocation.parse("writ:loot/global"));
        if (issue.startsWith("per-pool")) {
            var pool = ResourceLocation.tryParse(issue.substring(issue.lastIndexOf(' ') + 1));
            if (pool != null) files.add(CommandReport.file("pool", pool));
        }
        return files;
    }

    List<String> category(String category) {
        return switch (category) {
            case "errors" -> errors;
            case "warnings" -> warnings;
            case "skipped" -> skipped;
            default -> throw new IllegalArgumentException(category);
        };
    }
}
