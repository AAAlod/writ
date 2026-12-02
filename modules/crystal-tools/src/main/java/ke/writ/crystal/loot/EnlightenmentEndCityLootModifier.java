package ke.writ.crystal.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import ke.writ.crystal.CrystalToolsModule;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import org.jetbrains.annotations.NotNull;

/**
 * 末地城宝藏追加点化晶石：按原版战利品表实例做一次 {@code forge:loot_table_id} + {@code
 * minecraft:random_chance}（0.2）判定；命中时在保留原版战利品的前提下追加 1 枚。
 *
 * <p>概率与表名放在数据 JSON（data/writ/loot_modifiers/enlightenment_crystal_end_city.json）的条件里，
 * 数据包可以覆盖该 JSON 的条件来调整概率，无需改代码。</p>
 */
public class EnlightenmentEndCityLootModifier extends LootModifier {

    public static final Codec<EnlightenmentEndCityLootModifier> CODEC = RecordCodecBuilder.create(instance ->
            codecStart(instance).apply(instance, EnlightenmentEndCityLootModifier::new));

    public EnlightenmentEndCityLootModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        generatedLoot.add(new ItemStack(CrystalToolsModule.ENLIGHTENMENT_CRYSTAL.get()));
        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
