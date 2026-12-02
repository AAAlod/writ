package ke.writ.crystal.crafting;

import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.common.crafting.IIngredientSerializer;
import org.jetbrains.annotations.Nullable;

import java.util.stream.Stream;

/**
 * 雷击晶石配方的「带引雷的附魔书」ingredient：引雷等级 **至少为 1**，同一本书允许有额外附魔。
 *
 * <p>用自定义 ingredient 而不是 {@code forge:partial_nbt}，因为 partial NBT 只能把等级固定为某个值
 * （{@code lvl:1s}），无法表达「>= 1」。JSON 使用格式：</p>
 *
 * <pre>{@code
 * { "type": "writ:channeling_book" }
 * }</pre>
 *
 * <p>序列化器在 {@code FMLCommonSetupEvent} 里通过 {@code CraftingHelper.register} 注册；服务端配方加载
 * 与配方网络同步（{@code Ingredient#toNetwork}/{@code fromNetwork} 走该序列化器）都会使用这个 ID，
 * 因此客户端与服务端必须安装同一版本模组。注册 ID 与 Java 导入路径见阶段 05 交接稿。</p>
 */
public final class ChannelingBookIngredient extends Ingredient {

    /** 自定义 ingredient 的注册 ID：{@code writ:channeling_book}。 */
    public static final ResourceLocation ID = new ResourceLocation("writ", "channeling_book");

    private static final ChannelingBookIngredient INSTANCE = new ChannelingBookIngredient();

    private ChannelingBookIngredient() {
        // 供配方书/JEI 等展示用的样本物品（匹配仍由 test 决定）。
        super(Stream.of(new ItemValue(EnchantedBookItem.createForEnchantment(
                new EnchantmentInstance(Enchantments.CHANNELING, 1)))));
    }

    public static ChannelingBookIngredient instance() {
        return INSTANCE;
    }

    @Override
    public boolean test(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.ENCHANTED_BOOK)) {
            return false;
        }
        // 附魔书的附魔存在 StoredEnchantments 里；EnchantmentHelper.getEnchantments 对附魔书会读这个键
        // （getTagEnchantmentLevel/getItemEnchantmentLevel 只读普通 Enchantments 键，对书恒为 0）。
        return EnchantmentHelper.getEnchantments(stack).getOrDefault(Enchantments.CHANNELING, 0) >= 1;
    }

    @Override
    public boolean isSimple() {
        // 必须为 false：ShapelessRecipe 对 simple ingredient 只按物品匹配，会忽略 NBT/附魔。
        return false;
    }

    @Override
    public IIngredientSerializer<? extends Ingredient> getSerializer() {
        return Serializer.INSTANCE;
    }

    @Override
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("type", ID.toString());
        return json;
    }

    /** 无字段的 JSON/buffer 序列化器；自定义类型通过 {@code CraftingHelper} 按 ID 反查。 */
    public static final class Serializer implements IIngredientSerializer<ChannelingBookIngredient> {

        public static final Serializer INSTANCE = new Serializer();

        private Serializer() {
        }

        @Override
        public ChannelingBookIngredient parse(JsonObject json) {
            return ChannelingBookIngredient.INSTANCE;
        }

        @Override
        public ChannelingBookIngredient parse(FriendlyByteBuf buffer) {
            return ChannelingBookIngredient.INSTANCE;
        }

        @Override
        public void write(FriendlyByteBuf buffer, ChannelingBookIngredient ingredient) {
            // 无字段。
        }
    }
}
