package ke.writ;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

final class HeroGifts extends LootModifier {
    static final Codec<HeroGifts> CODEC = RecordCodecBuilder.create(instance -> codecStart(instance).apply(instance, HeroGifts::new));
    HeroGifts(LootItemCondition[] conditions) { super(conditions); }

    @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        var id = context.getQueriedLootTableId();
        if (id == null || loot.isEmpty() || !(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof Villager villager))
            return loot;
        var profession = BuiltInRegistries.VILLAGER_PROFESSION.getKey(villager.getVillagerData().getProfession());
        if (profession == null) return loot;
        var snapshot = Presets.INSTANCE.currentSnapshot();
        var mapping = snapshot.gifts().mappings().get(profession);
        if (mapping == null || !mapping.tables().contains(id.toString())) return loot;
        return replace(loot, snapshot, mapping, Writ.heroGiftParameters(), context.getRandom());
    }

    static ObjectArrayList<ItemStack> replace(ObjectArrayList<ItemStack> loot, Presets.Snapshot snapshot,
                                             GiftData.Mapping mapping, Writ.HeroGiftParams params, net.minecraft.util.RandomSource random) {
        if (!params.valid() || !params.enabled() || !mapping.enabled() || loot.stream().allMatch(ItemStack::isEmpty)) return loot;
        var rates = mapping.resolve(params);
        if (!rates.valid()) return loot;
        // Preserve the 1.3.1 integer RNG sequence. Only fractional rates need a finer roll.
        double roll = rates.integral() ? random.nextInt(100) : random.nextDouble() * 100;
        boolean chaosAvailable = snapshot.chaos().size() > 0 && snapshot.chaos().resultSize() > 0;
        boolean randomAvailable = Presets.hasAnyUsableRandomCandidate(snapshot);
        return switch (decide(roll, rates, chaosAvailable, randomAvailable)) {
            case CHAOS -> ObjectArrayList.of(new ItemStack(Writ.CHAOS.get()));
            case RANDOM -> ObjectArrayList.of(new ItemStack(Writ.RANDOM.get()));
            case ORIGINAL -> loot;
        };
    }

    @Override public Codec<? extends IGlobalLootModifier> codec() { return CODEC; }
    enum GiftAction { ORIGINAL, RANDOM, CHAOS }

    static GiftAction decide(int roll, int randomPercent, int chaosPercent,
                             boolean chaosAvailable, boolean randomAvailable) {
        return decide(roll, new GiftData.Rates(java.math.BigDecimal.valueOf(randomPercent),
                java.math.BigDecimal.valueOf(chaosPercent)), chaosAvailable, randomAvailable);
    }

    static GiftAction decide(double roll, GiftData.Rates rates, boolean chaosAvailable, boolean randomAvailable) {
        if (!Double.isFinite(roll) || roll < 0 || roll >= 100 || !rates.valid()) return GiftAction.ORIGINAL;
        if (roll < rates.chaos().doubleValue()) return chaosAvailable ? GiftAction.CHAOS : GiftAction.ORIGINAL;
        if (roll < rates.total().doubleValue()) return randomAvailable ? GiftAction.RANDOM : GiftAction.ORIGINAL;
        return GiftAction.ORIGINAL;
    }
}
