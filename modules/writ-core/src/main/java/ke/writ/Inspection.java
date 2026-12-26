package ke.writ;

import com.mojang.brigadier.context.CommandContext;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import static net.minecraft.ChatFormatting.*;

final class Inspection extends CommandReport {
    private final LoadReport report;
    Inspection(CommandContext<CommandSourceStack> context) {
        super(context);
        report = new LoadReport(s);
    }

    int stats(String category, int page) {
        if (category.isEmpty()) {
            add(tr("summary"), Presets.INSTANCE.activeMode());
            for (String key : List.of("presets", "variants", "pools", "sources", "gifts", "chaos", "errors", "warnings", "skipped")) {
                long count = switch (key) {
                    case "presets" -> s.presets().size();
                    case "variants" -> s.presets().values().stream().mapToLong(ReloadStats::options).sum();
                    case "pools" -> s.pools().size();
                    case "sources" -> AdminCommands.ids(s, "source").count() + AdminCommands.ids(s, "boss").count();
                    case "gifts" -> AdminCommands.ids(s, "gift").count();
                    case "chaos" -> s.chaos().size() + s.chaos().resultSize();
                    default -> report.category(key).size();
                };
                add(action("/writ stats " + key, ClickEvent.Action.RUN_COMMAND, "/writ stats " + key)
                        .withStyle(count > 0 && key.equals("errors") ? RED : count > 0 && key.equals("warnings") ? GOLD : AQUA), count);
            }
        } else switch (category) {
            case "presets" -> {
                var flags = s.layers().flags().values();
                add(tr("presets", s.presets().size(), report.natural.size(), report.random.size(),
                        flags.stream().filter(f -> !f.enabled()).count(), flags.stream().filter(WritLayers.Flags::hardDisabled).count()));
                add(tr("invalid", s.invalidPresets().size(), s.layers().unmet().size(), s.selectorBlocked().size()));
                add(tr("fields", s.invalidPresets().stream()
                        .filter(id -> s.layers().definitions().containsKey(file("preset", id))).count()));
                s.origins().keySet().stream().filter(f -> f.getPath().startsWith("presets/")).sorted().forEach(f -> {
                    var id = f.withPath(f.getPath().substring(8));
                    lazy(() -> line(link("preset", id), state(id), tr("natural"), flag(report.natural.contains(id.toString()))));
                });
            }
            case "variants" -> {
                var all = s.presets().values();
                add(tr("variants", all.stream().filter(p -> !p.dynamic()).mapToLong(p -> p.variants().size()).sum(),
                        all.stream().filter(Presets.Preset::dynamic).mapToLong(ReloadStats::options).sum(), s.selectorBlocked().size()));
                new TreeMap<>(s.presets()).forEach((id, p) -> lazy(() -> line(link("preset", id), capacity(id, p))));
            }
            case "pools" -> {
                long disabled = s.pools().values().stream().filter(PoolData.Pool::disabled).count();
                add(tr("pools", s.pools().size() - disabled, disabled,
                        s.pools().keySet().stream().filter(k -> s.candidates().stream().noneMatch(c -> c.rarity().equals(k))).count()));
                new TreeMap<>(s.pools()).forEach((key, p) -> pool(p));
            }
            case "sources" -> {
                for (var group : List.of(s.chests(), s.entities())) {
                    String kind = group == s.chests() ? "source" : "boss";
                    var rolls = group.rolls();
                    long conflicts = group.errors().stream().filter(e -> e.contains("conflicting sources") || e.contains("ambiguous source key")).count();
                    add(kind, tr("conflicts", conflicts));
                    add(kind, tr("sources", ReloadStats.files(rolls, LootRules.Mode.BASE), ReloadStats.files(rolls, LootRules.Mode.APPEND),
                            ReloadStats.files(rolls, LootRules.Mode.INDEPENDENT), group.errors().size()));
                }
                for (String kind : List.of("source", "boss"))
                    AdminCommands.ids(s, kind).sorted().forEach(id -> add(kind, link(kind, id)));
            }
            case "gifts" -> {
                var g = s.gifts();
                long off = g.mappings().values().stream().filter(m -> !m.enabled()).count();
                add(tr("gifts", g.mappings().keySet().stream().filter(id -> !g.errors().containsKey(id)).count() - off,
                        off, g.skipped().size(), g.errors().size()), "global", flag(globalGifts()));
                AdminCommands.ids(s, "gift").sorted().forEach(id -> add(link("gift", id)));
            }
            case "chaos" -> {
                chaosSummary();
                new TreeMap<>(s.chaos().exclusions()).forEach((key, set) -> add(key, set.size()));
            }
            default -> issues(null, category);
        }
        return show(page);
    }

    private void issues(ResourceLocation only, String... categories) {
        for (String category : categories) for (String message : report.category(category)) {
            var refs = LoadReport.references(message);
            if (only != null && !refs.contains(only)) continue;
            var row = line(category, safe(message)).withStyle(category.equals("errors") ? RED : GOLD);
            for (var ref : refs) {
                var def = s.layers().definitions().get(ref);
                var stack = s.origins().getOrDefault(ref, List.of());
                if (def == null && !stack.isEmpty()) def = stack.get(stack.size() - 1);
                if (message.contains("Origin[")) {
                    for (var candidate : stack) if (message.contains(candidate.toString())) def = candidate;
                }
                if (def != null) row.append(" " + location(def));
                for (var entry : AdminCommands.PREFIX.entrySet()) if (ref.getPath().startsWith(entry.getValue()))
                    row.append(" ").append(link(entry.getKey(), ref.withPath(ref.getPath().substring(entry.getValue().length()))));
            }
            add(row);
        }
    }

    private Component state(ResourceLocation id) {
        String reason = s.selectionFailure(id);
        if (reason != null) return Component.translatable("writ.message." + reason).withStyle(RED);
        return tr(s.canDistribute(id) ? "active" : "soft").withStyle(s.canDistribute(id) ? GREEN : GOLD);
    }

    private Component capacity(ResourceLocation id, Presets.Preset p) {
        return line(p.dynamic() ? "dynamic_result" : "variants", s.layers().rawCounts().getOrDefault(id, 0) + "/" + VariantRules.MAX_RAW_VARIANTS,
                "→", ReloadStats.options(p) + "/" + VariantRules.MAX_OPTIONS,
                s.layers().bytes().getOrDefault(id, -1) < 0 ? "?" : s.layers().bytes().get(id), "/" + VariantNet.MAX_BYTES + " B",
                flag(!s.selectorBlocked().contains(id) && ReloadStats.options(p) > 0));
    }

    private static int rgb(String key, Integer custom) {
        return custom == null ? PoolData.defaultColor(key).getColor() : custom;
    }

    private static Component color(String key, Integer custom) {
        int rgb = rgb(key, custom);
        return line(Component.literal(String.format("#%06X", rgb)).withStyle(st -> st.withColor(rgb)),
                custom == null ? tr("fallback") : tr("explicit"));
    }

    private void pool(PoolData.Pool p) {
        var name = p.translationKey() == null ? Component.literal(p.label()) : Component.translatableWithFallback(p.translationKey(), p.label());
        add(link("pool", p.id()), name.withStyle(st -> st.withColor(rgb(p.id(), p.color()))), p.kind(), color(p.id(), p.color()),
                "weight", p.weight(), "disabled", p.disabled(), tr("counts",
                s.presets().values().stream().filter(v -> v.rarity().equals(p.id())).count(),
                s.candidates().stream().filter(c -> c.rarity().equals(p.id())).count(),
                s.candidates().stream().filter(c -> c.rarity().equals(p.id()) && report.random.contains(c.id())).count()));
    }

    private void chaosSummary() {
        add(tr("chaos", s.chaos().size(), s.chaos().resultSize()), flag(s.chaos().size() > 0 && s.chaos().resultSize() > 0));
    }

    private static boolean globalGifts() {
        return Writ.heroGiftParameters().enabled() && Writ.heroGiftParameters().valid();
    }

    private void gift(ResourceLocation id) {
        var global = Writ.heroGiftParameters();
        add("global enabled", flag(global.enabled()), "valid", flag(global.valid()));
        var m = s.gifts().mappings().get(id);
        if (m == null) return;
        var rates = m.resolve(global);
        add("enabled", flag(m.enabled()), tr("active"), flag(globalGifts() && m.enabled() && rates.valid()));
        add("random_percent", rates.random(), tr(m.random() == null ? "inherited" : "explicit"),
                "chaos_percent", rates.chaos(), tr(m.chaos() == null ? "inherited" : "explicit"));
        add(tr("random"), flag(!report.random.isEmpty()));
        chaosSummary();
        for (String table : m.tables()) add("loot_table", copy(table));
    }

    int inspect(String kind, ResourceLocation id, int page) {
        String key = id.toString();
        if (kind.equals("chaos")) {
            if (!ForgeRegistries.ITEMS.containsKey(id)) return unknown(id, AdminCommands.ids(s, kind));
            add(copy(id), tr("payment"), flag(s.chaos().pays(key)), tr("result"), flag(s.chaos().produces(key)));
            new TreeMap<>(s.chaos().exclusions()).forEach((rule, items) -> {
                if (items.contains(key)) add(Component.literal(rule).withStyle(GOLD));
            });
            var config = ResourceLocation.parse("writ:chaos/config");
            origin(config);
            issues(config, "errors", "warnings");
        } else if (kind.equals("table") || kind.equals("entity")) {
            if (AdminCommands.ids(s, kind).noneMatch(key::equals)) return unknown(id, AdminCommands.ids(s, kind));
            sources(key, kind.equals("entity"), true);
        } else {
            var f = file(kind, id);
            if (!s.origins().containsKey(f) && !(kind.equals("pool") && s.pools().containsKey(key)))
                return unknown(id, AdminCommands.ids(s, kind));
            add(kind, copy(id));
            origin(f);
            switch (kind) {
                case "gift" -> gift(id);
                case "pool" -> {
                    var p = s.pools().get(key);
                    if (p != null) {
                        if (!s.layers().definitions().containsKey(f)) origin(ResourceLocation.parse("writ:loot/global"));
                        pool(p);
                    }
                }
                default -> sources(key, kind.equals("boss"), false);
            }
            issues(f, "errors", "warnings", "skipped");
        }
        return show(page);
    }

    private void sources(String key, boolean boss, boolean reverse) {
        String kind = boss ? "boss" : "source";
        String target = boss ? "entity" : "table";
        var group = boss ? s.entities() : s.chests();
        if (boss) add(tr("settlement"));
        else add(tr("general", Writ.generalLootChance(), ChestLoot.ATTEMPTS, report.general.size()));
        var active = new HashSet<String>();
        for (var roll : group.rolls().stream().sorted(Comparator.comparing(LootRules.Source::lootTable)
                .thenComparing(LootRules.Source::mode).thenComparing(LootRules.Source::key)).toList()) {
            if (reverse ? !roll.lootTable().equals(key) : roll.declarations().noneMatch(d -> d.key().equals(key))) continue;
            add(link(target, roll.lootTable()), roll.mode(), roll.chance(), "×",
                    boss || roll.mode() == LootRules.Mode.INDEPENDENT ? 1 : ChestLoot.ATTEMPTS);
            for (var d : roll.declarations().toList()) {
                active.add(d.resourceId() + " " + d.lootTable());
                add(d.mode(), link(kind, d.key()), "inherit_global_weights", d.inheritGlobalWeights(), "pool_weights", new TreeMap<>(d.raw()));
            }
            var draw = s.rolls().draws().get(roll);
            var weights = s.rarities();
            var merged = new TreeMap<String, Long>();
            weights.forEach((pool, weight) -> {
                long combined = roll.weight(pool, weights);
                if (combined > 0) merged.put(pool, combined);
            });
            add(tr("merged"), merged, tr("effective"), draw.total());
            for (var tier : draw.tiers()) {
                add(link("pool", tier.pool()), "weight", tier.weight(), tr("entries", tier.entries().size(), tier.total()));
                for (var c : tier.entries()) lazy(() -> line(link("preset", c.id()), "weight", c.weight()));
            }
        }
        for (var d : group.declared()) {
            if (!(reverse ? d.lootTable() : d.key()).equals(key) || active.contains(d.resourceId() + " " + d.lootTable())) continue;
            error(d.mode(), link(kind, d.key()), link(target, d.lootTable()), new TreeMap<>(d.raw()));
            if (reverse) issues(ResourceLocation.parse(d.resourceId()), "errors", "warnings");
        }
    }

    private static Component field(Presets.Preset p, Presets.Variant v, String key) {
        if (v != null && v.explicitFields().contains(key)) return tr("explicit");
        String path = key.startsWith("trade.") ? key : "trade." + key;
        var base = tr(p.explicitFields().contains(path) ? "explicit" : "default");
        if (v == null) return base;
        if (key.endsWith(".count") && v.explicitFields().contains(key.substring(0, key.length() - 6))) return tr("default");
        return line(tr("inherited"), base);
    }

    private static Component item(ItemStack stack) {
        return stack.isEmpty() ? Component.literal("—") :
                line(stack.getCount() + "×", copy(ForgeRegistries.ITEMS.getKey(stack.getItem())), stack.hasTag() ? "+NBT" : "");
    }

    private static Component slot(Presets.Preset p, Presets.Variant v, String name, ItemStack stack) {
        String key = "trade." + name;
        return line(name, item(stack), p.dynamic() && name.equals("result") ? "dynamic_result" : field(p, v, key),
                stack.isEmpty() ? "" : line("count", field(p, v, key + ".count")));
    }

    private static Component params(Presets.Preset p, Presets.Variant v) {
        return line("max_uses", v == null ? p.maxUses() : v.maxUses(), field(p, v, "max_uses"),
                "villager_xp", v == null ? p.xp() : v.xp(), field(p, v, "villager_xp"),
                "price_multiplier", v == null ? p.multiplier() : v.multiplier(), field(p, v, "price_multiplier"));
    }

    private void flags(ResourceLocation id) {
        var f = s.layers().flagsFor(id);
        var from = s.layers().decisions().getOrDefault(id, Map.of());
        for (String key : List.of("enabled", "hard_disabled", "random_writ")) {
            boolean value = key.equals("enabled") ? f.enabled() : key.equals("random_writ") ? f.random() : f.hardDisabled();
            add(key, value, from.containsKey(key) ? location(from.get(key)) : tr("default"));
        }
    }

    int preset(ResourceLocation id, String choice, int page) {
        var resource = file("preset", id);
        var p = s.presets().get(id);
        if (p == null) {
            if (!s.origins().containsKey(resource)) return unknown(id, AdminCommands.ids(s, "preset"));
            add(copy(id), state(id));
            origin(resource);
            issues(resource, "errors", "warnings", "skipped");
            return show(page);
        }
        boolean base = choice.equals("default") || choice.equals(p.defaultId());
        var v = base ? null : p.variants().stream().filter(it -> it.id().equals(choice)).findFirst().orElse(null);
        if (!base && v == null) return unknown(choice, AdminCommands.variants(p));
        var pool = s.pools().get(p.rarity());
        String name = p.displayName() == null ? id.toString() : p.displayName();
        var title = p.displayTranslationKey() != null ? Component.translatableWithFallback(p.displayTranslationKey(), name)
                : p.displayName() != null ? Component.literal(name)
                : Component.translatableWithFallback(id.getNamespace() + ".preset." + id.getPath(), name);
        String key = id.toString();
        add(title.withStyle(st -> st.withColor(rgb(p.rarity(), pool == null ? null : pool.color()))), copy(id), state(id));
        origin(resource);
        if (ReloadStats.options(p) > 0) {
            // A data pack may put arbitrary chat actions in a product's custom name.
            var product = v == null ? p.result() : v.result();
            boolean named = v == null ? p.defaultVariantLabel() != null || p.defaultVariantTranslationKey() != null
                    : v.label() != null || v.translationKey() != null;
            var label = product.hasTag() && !named ? Component.literal(CommandReport.display(product.copy().getHoverName().getString())) : Presets.selectionName(p, v);
            add("variant", copy(base && p.dynamic() ? p.defaultId() : choice), label);
            add(slot(p, v, "cost_a", v == null ? p.costA() : v.costA()), slot(p, v, "cost_b", v == null ? p.costB() : v.costB()),
                    slot(p, v, "result", v == null ? p.result() : v.result()));
            add(params(p, v));
        }
        add("allowed_professions", p.professions().isEmpty() ? Component.translatable("writ.profession.any") : new TreeSet<>(p.professions()));
        if (pool != null) pool(pool);
        else error("pool", link("pool", p.rarity()), tr("empty"));
        add("weight", p.weight(), "loot_modes", new TreeSet<>(p.modes()), "→", Presets.INSTANCE.activeMode(), capacity(id, p));
        add(tr("natural"), flag(report.natural.contains(key)), "general_loot", flag(report.general.contains(key)),
                "source", flag(s.rolls().reachableFromChests().contains(key)), "boss", flag(s.entities().rolls().stream()
                        .anyMatch(r -> r.chance() > 0 && includes(r, key))), tr("random"), flag(report.random.contains(key)));
        var flags = s.layers().flagsFor(id);
        String give = "/writ give @s " + id + " variant " + choice;
        add(action("give", ClickEvent.Action.SUGGEST_COMMAND, give), flag(s.canDistribute(id)), tr("sign"), flag(s.failure(id) == null && Presets.canIssueResult(s, v == null ? p.result() : v.result())),
                tr("select"), flag(s.selectionFailure(id) == null));
        flags(id);
        add("conditions", p.explicitFields().contains("conditions") ? flag(true) : tr("default"));
        add("general_loot", p.generalLoot(), Writ.generalLootChance(), "sources", p.sources().isEmpty() ? tr("any") : new TreeSet<>(p.sources()));
        for (String k : List.of("weight", "pool", "loot_modes", "sources", "general_loot", "allowed_professions"))
            add(k, tr(p.explicitFields().contains(k) || k.equals("pool") && p.explicitFields().contains("rarity") ? "explicit" : "default"));
        if (!report.natural.contains(key)) {
            var reasons = new ArrayList<String>();
            if (!s.canDistribute(id)) reasons.add("give");
            if (p.weight() == 0) reasons.add("weight=0");
            if (pool == null || pool.disabled()) reasons.add("pool");
            if (!LootRules.naturallyEligible(Presets.INSTANCE.activeMode(), p.modes(), Presets.hasChaosResult(p))) reasons.add("loot_modes");
            add(tr("natural"), line(reasons).withStyle(GOLD));
        }
        if (!report.random.contains(key)) {
            var reasons = new ArrayList<Object>();
            if (!report.natural.contains(key)) reasons.add(tr("natural"));
            if (!flags.random()) reasons.add("random_writ=false");
            if (pool == null || !pool.kind().equals("rarity") || pool.weight() <= 0) reasons.add("pool");
            if (!p.professions().isEmpty() && Collections.disjoint(p.professions(), Presets.validProfessions())) reasons.add("allowed_professions");
            if (Presets.isWritResult(p.result()) || p.variants().stream().anyMatch(it -> Presets.isWritResult(it.result()))) reasons.add("result=writ");
            if (!p.sources().isEmpty() && !report.general.contains(key) && !s.rolls().reachableFromChests().contains(key)) reasons.add("sources");
            add(tr("random"), line(reasons.toArray()).withStyle(GOLD));
        }
        for (var group : List.of(s.chests(), s.entities())) {
            String kind = group == s.chests() ? "source" : "boss";
            for (var roll : group.rolls().stream().sorted(Comparator.comparing(LootRules.Source::lootTable)).toList()) {
                if (!includes(roll, key)) continue;
                for (var d : roll.declarations().toList()) {
                    if (!p.sources().isEmpty() && !p.sources().contains(d.key())) continue;
                    if (LootRules.effectiveWeight(p.rarity(), s.rarities(), d.overrides(), d.inheritGlobalWeights()) <= 0) continue;
                    add(kind, d.mode(), link(kind, d.key()), copy(roll.lootTable()), roll.chance());
                }
            }
        }
        issues(resource, "errors", "warnings", "skipped");
        return show(page);
    }

    private boolean includes(LootRules.Source roll, String key) {
        return s.rolls().draws().get(roll).tiers().stream().flatMap(t -> t.entries().stream()).anyMatch(c -> c.id().equals(key));
    }

    private static Component old(SnapshotView.Stack stack) {
        return stack == null ? Component.literal("—") : line(stack.count() + "×", CommandReport.display(stack.id()),
                stack.serialized() != null && stack.serialized().contains("tag") ? "+NBT" : "");
    }

    int hand(ItemStack stack, int page) {
        if (stack.isEmpty()) return fail(tr("empty_hand"));
        if (stack.is(Writ.RANDOM.get())) {
            add(tr("random"), report.random.size(), flag(!report.random.isEmpty()));
            return show(page);
        }
        if (stack.is(Writ.CHAOS.get())) {
            chaosSummary();
            return show(page);
        }
        if (!stack.is(Writ.NORMAL.get())) return fail(tr("other"));
        var root = stack.getTag();
        var view = SnapshotView.parse(root);
        boolean legacy = root == null || !root.contains("contract_version");
        boolean supported = legacy || root.contains("contract_version", Tag.TAG_INT)
                && root.getInt("contract_version") == PresetChecks.CONTRACT_VERSION;
        add("contract_version", legacy ? tr("legacy") : root.getInt("contract_version"),
                "display_snapshot", view.kind(), tr("snapshot_" + view.kind().name().toLowerCase(Locale.ROOT)));
        if (!supported) error(Component.translatable("writ.message.version_unsupported"));
        if (view.kind() == SnapshotView.Kind.LEGACY) view.legacy().forEach(value -> add(CommandReport.display(value)));
        boolean comparable = view.costA() != null;
        if (comparable) {
            var pool = view.poolId().isEmpty() ? "writ:" + view.rarity() : view.poolId();
            add(tr("old"), CommandReport.display(pool), color(pool, view.poolColor()), CommandReport.display(view.professions().toString()), CommandReport.display(view.variantId()));
            add(tr("old"), old(view.costA()), "+", old(view.costB()), "→", old(view.result()));
        }
        var id = root == null || root.getString("preset_id").isBlank() ? null : ResourceLocation.tryParse(root.getString("preset_id"));
        if (id == null) {
            error("preset_id", tr("empty"));
            return show(page);
        }
        var p = s.presets().get(id);
        add(link("preset", id), state(id), "selected_variant", root.contains("selected_variant") ? CommandReport.display(VariantRules.selected(root)) : "—");
        if (p == null) return show(page);
        int index = Presets.selection(p, root);
        boolean select = s.selectionFailure(id) == null && VariantRules.canRequest(true, root, stack.getCount())
                && (!p.variants().isEmpty() || index < 0);
        var v = index <= 0 ? null : p.variants().get(index - 1);
        add(tr("select"), flag(select), tr("sign"), flag(supported && index >= 0 && s.failure(id) == null
                && Presets.canIssueResult(s, v == null ? p.result() : v.result())));
        var pool = s.pools().get(p.rarity());
        add(tr("current"), link("pool", p.rarity()), color(p.rarity(), pool == null ? null : pool.color()), new TreeSet<>(p.professions()));
        if (comparable) {
            add(tr("old"), CommandReport.display(view.presetName()), CommandReport.display(view.presetTranslationKey()), CommandReport.display(view.poolKind()), CommandReport.display(view.poolLabel()),
                    CommandReport.display(view.variantLabel()), view.variantIndex() + "/" + view.variantTotal());
            add(tr("current"), Objects.toString(p.displayName(), ""), Objects.toString(p.displayTranslationKey(), ""),
                    pool == null ? "—" : pool.kind() + " " + pool.label(), index < 0 ? "—" : (index + 1) + "/" + ReloadStats.options(p));
        }
        if (index < 0) error("selected_variant", tr("invalid_choice"));
        else if (ReloadStats.options(p) > 0) {
            add(tr("current"), item(v == null ? p.costA() : v.costA()), "+", item(v == null ? p.costB() : v.costB()), "→", item(v == null ? p.result() : v.result()));
            add(tr("current"), params(p, v));
        }
        add(tr("no_history"));
        flags(id);
        return show(page);
    }
}
