package ke.writ;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraftforge.common.crafting.conditions.*;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.*;

@Mod.EventBusSubscriber(modid = Writ.ID)
@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class ReloadBaselineGameTests {
    private static ICondition.IContext context;
    private static boolean tagsReady;

    @SubscribeEvent
    public static void observeReload(AddReloadListenerEvent event) {
        event.addListener((ResourceManagerReloadListener) manager -> {
            context = event.getConditionContext();
            tagsReady = !new TagEmptyCondition("probe:ingots").test(context)
                    && new TagEmptyCondition("probe:absent").test(context);
        });
    }

    @GameTest(template = "empty")
    public static void optionalDependency(GameTestHelper h) {
        var json = com.google.gson.JsonParser.parseString("""
                {"conditions":[{"type":"forge:mod_loaded","modid":"absent_probe"}],
                 "trade":{"result":{"item":"absent_probe:missing"}}}
                """).getAsJsonObject();
        h.assertFalse(net.minecraftforge.common.crafting.CraftingHelper.processConditions(json, "conditions", context),
                "missing dependency should skip before resolving its item");
        json.add("conditions", com.google.gson.JsonParser.parseString("""
                [{"type":"forge:tag_empty","tag":"probe:ingots"}]
                """));
        h.assertFalse(net.minecraftforge.common.crafting.CraftingHelper.processConditions(json, "conditions", context),
                "tag condition did not use this reload's context");
        h.succeed();
    }

    static void load(Presets presets, ResourceManager manager) {
        reload(presets, manager, false).join();
    }

    static CompletableFuture<Void> reload(Presets presets, ResourceManager manager, boolean interrupt) {
        var profiler = InactiveProfiler.INSTANCE;
        return presets.reloadListener(context).reload(new PreparableReloadListener.PreparationBarrier() {
            public <T> CompletableFuture<T> wait(T value) {
                if (interrupt) return CompletableFuture.failedFuture(new IllegalStateException("aborted before apply"));
                return CompletableFuture.completedFuture(value);
            }
        }, manager, profiler, profiler, Runnable::run, Runnable::run);
    }

    @GameTest(template = "empty", batch = "isolated_builtin_baseline")
    public static void builtinBaseline(GameTestHelper h) throws Exception {
        h.assertTrue(tagsReady, "item tags unavailable in Forge reload apply");
        // The development mod pack also contains gametest/resources (writ:example).
        var vanilla = h.getLevel().getServer().getResourceManager().listPacks()
                .filter(pack -> pack.packId().equals("vanilla")).findFirst().orElseThrow();
        Path root = Path.of("../src/main/resources");
        if (!Files.isDirectory(root.resolve("data/writ/writs/presets")))
            root = Path.of("../modules/writ-core/src/main/resources");
        var packs = List.of(vanilla, new net.minecraft.server.packs.PathPackResources("core", root, false));
        var manager = new MultiPackResourceManager(PackType.SERVER_DATA, packs);
        var presets = new Presets();
        load(presets, manager);
        var lines = new ArrayList<String>();
        var base = presets.currentSnapshot();
        HeroGiftsGameTests.verifyDefaults(h, base);
        h.assertTrue(base.presets().size() == 128 && base.pools().size() == 6
                && base.sources().size() == 21 && base.bosses().size() == 4,
                "unexpected builtins " + base.presets().size() + " " + packs.stream().map(p -> p.packId()).toList());
        // Core 1.3.1 ships an empty exclude list and no allow lists. Compare every index.
        var expectedChaos = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKeys().stream()
                .filter(id -> !new net.minecraft.world.item.ItemStack(net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(id)).isEmpty())
                .map(Object::toString).filter(id -> !ChaosSampler.HARD_DENY.contains(id)).sorted().toList();
        h.assertTrue(base.chaos().size() == expectedChaos.size() && base.chaos().resultSize() == expectedChaos.size(),
                "empty tags changed chaos size");
        for (int i = 0; i < expectedChaos.size(); i++) {
            int index = i;
            var pair = base.chaos().sample(bound -> index).orElseThrow();
            h.assertTrue(pair.payment().equals(expectedChaos.get(i)) && pair.result().equals(pair.payment()),
                    "empty tags changed chaos index " + i);
        }
        // Project the original fields explicitly so adding optional metadata cannot change the fixture.
        new TreeMap<>(base.pools()).forEach((id, pool) -> {
            h.assertTrue(pool.color() == null, "unexpected built-in color override: " + id);
            lines.add("pool Pool[id=" + pool.id() + ", weight=" + pool.weight() + ", kind=" + pool.kind()
                    + ", label=" + pool.label() + ", translationKey=" + pool.translationKey() + ", disabled=" + pool.disabled() + "]");
        });
        new TreeMap<>(base.presets()).forEach((id, p) -> {
            lines.add("preset " + id + " " + p.rarity() + " " + p.weight() + " " + new TreeSet<>(p.modes())
                    + " " + new TreeSet<>(p.professions()) + " " + new TreeSet<>(p.sources()) + " general=" + p.generalLoot());
            lines.add("default " + p.defaultId() + " " + Presets.offerFor(p, null).createTag());
            for (var v : p.variants()) lines.add("variant " + v.id() + " " + Presets.offerFor(p, v).createTag());
        });
        for (var mode : ObtainMode.values()) {
            presets.startMode(mode);
            var s = presets.currentSnapshot();
            h.assertTrue(s.origins().equals(base.origins()) && !s.origins().isEmpty(), "mode change lost resource metadata");
            lines.add(mode.name());
            lines.add("natural " + ids(s.candidates()));
            lines.add("general " + ids(s.candidates().stream().filter(c ->
                    s.presets().get(ResourceLocation.parse(c.id())).generalLoot()
                    && "rarity".equals(s.pools().get(c.rarity()).kind()) && s.rarities().get(c.rarity()) > 0).toList()));
            // The additional GameTest profession has no 1.3.1 reference line. Check it separately.
            var professions = new TreeSet<>(Presets.validProfessions());
            h.assertTrue(professions.remove(GiftProfessionFixture.ID) && professions.size() == 13, "unexpected registry for baseline");
            for (var candidate : Presets.randomCandidates(s, GiftProfessionFixture.ID))
                h.assertTrue(s.presets().get(ResourceLocation.parse(candidate.id())).professions().isEmpty(),
                        "test farmer inherited a restricted vanilla profession");
            for (var profession : professions)
                lines.add("random " + profession + " " + ids(Presets.randomCandidates(s, profession)));
            for (var group : List.of(s.sources(), s.bosses())) {
                for (var source : new TreeMap<>(group).values()) {
                    var weights = new TreeMap<String, Integer>();
                    s.rarities().forEach((id, w) -> weights.put(id, LootRules.effectiveWeight(id, s.rarities(),
                            source.overrides(), source.inheritGlobalWeights())));
                    var bounds = new ArrayList<Long>();
                    var draw = s.rolls().draws().get(source);
                    var actual = draw.tiers().stream().flatMap(tier -> tier.entries().stream()).toList();
                    h.assertTrue(ids(actual).equals(ids(s.candidates().stream().filter(c -> LootRules.reachableAt(c, s.rarities(), source)).toList()))
                            && draw.tiers().stream().allMatch(tier -> tier.weight() == weights.get(tier.pool())),
                            "prepared drop differs from baseline projection " + source.resourceId());
                    var selected = draw.pick(bound -> {
                        bounds.add(bound);
                        return bounds.size() == 1 ? bound - 1 : 0;
                    });
                    lines.add(source.resourceId() + " " + source.lootTable() + " " + source.chance() + " " + weights
                            + " " + bounds + " " + selected.orElse("-") + " " + ids(s.candidates().stream()
                            .filter(c -> LootRules.reachableAt(c, s.rarities(), source)).toList()));
                }
            }
        }
        var normal = presets.contractFor(base, "writ:terracotta");
        var chosen = normal.copy();
        presets.switchVariant(chosen, false);
        var old = normal.copy();
        old.getOrCreateTag().put("display_snapshot", TagParser.parseTag("{name:'Terracotta',rarity:'r',summary:'32 terracotta'}"));
        var rng = RandomSource.create(13);
        var random = java.util.stream.IntStream.range(0, 100)
                .mapToObj(i -> presets.randomPreset(base, ResourceLocation.parse("minecraft:farmer"), rng).orElseThrow())
                .filter(id -> !base.presets().get(ResourceLocation.parse(id)).variants().isEmpty()).findFirst().orElseThrow();
        var converted = presets.contractFor(base, random);
        for (var item : List.of(normal, chosen, old, converted)) lines.add("item " + item.save(new CompoundTag()));
        var villager = h.spawn(net.minecraft.world.entity.EntityType.VILLAGER, new net.minecraft.core.BlockPos(1, 1, 1));
        villager.setVillagerData(villager.getVillagerData().setProfession(net.minecraft.world.entity.npc.VillagerProfession.MASON));
        villager.getOffers().clear();
        villager.getOffers().add(presets.offer(chosen, villager));
        lines.add("signed " + villager.getOffers().createTag());
        try (var input = ReloadBaselineGameTests.class.getResourceAsStream("/writ-builtin-131.txt");
             var reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                     Objects.requireNonNull(input), java.nio.charset.StandardCharsets.UTF_8))) {
            var expected = reader.lines().toList();
            h.assertTrue(lines.size() == expected.size(), "baseline length changed: " + lines.size());
            for (int i = 0; i < lines.size(); i++) {
                if (!lines.get(i).equals(expected.get(i))) {
                    h.fail("1.3.1 mismatch at line " + (i + 1) + ": " + lines.get(i));
                    return;
                }
            }
            // Read the pre-migration stacks and signed offers independently of today's writers.
            for (String line : expected) {
                if (line.startsWith("item ")) {
                    var stack = net.minecraft.world.item.ItemStack.of(TagParser.parseTag(line.substring(5)));
                    h.assertTrue(stack.is(Writ.NORMAL.get()) && presets.offer(stack, villager) != null,
                            "old stack no longer signs: " + line);
                } else if (line.startsWith("signed ")) {
                    var offers = new net.minecraft.world.item.trading.MerchantOffers(TagParser.parseTag(line.substring(7)));
                    h.assertTrue(offers.createTag().equals(villager.getOffers().createTag()), "signed offer changed");
                }
            }
        }
        h.succeed();
    }

    private static List<String> ids(List<LootRules.Candidate> candidates) {
        return candidates.stream().map(LootRules.Candidate::id).sorted().toList();
    }
}
