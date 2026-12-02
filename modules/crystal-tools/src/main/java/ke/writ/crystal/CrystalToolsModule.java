package ke.writ.crystal;

import com.mojang.serialization.Codec;
import ke.writ.crystal.client.EnlightenmentCooldownClient;
import ke.writ.crystal.config.CrystalToolsConfig;
import ke.writ.crystal.crafting.ChannelingBookIngredient;
import ke.writ.crystal.enlightenment.EnlightenmentCooldownSync;
import ke.writ.crystal.event.CrystalToolEvents;
import ke.writ.crystal.event.LightningToolEvents;
import ke.writ.crystal.item.EnlightenmentCrystalItem;
import ke.writ.crystal.item.LightningCrystalItem;
import ke.writ.crystal.item.LightningStaffItem;
import ke.writ.crystal.loot.EnlightenmentEndCityLootModifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 点化晶石（阶段 04）与雷击原型（阶段 05）的正式初始化入口。
 *
 * <p>正式 Java 包为 {@code ke.writ.crystal}；资源命名空间为 {@code writ}。独立开发外壳与 Writ
 * 宿主各在自己的 Mod 构造期调用一次 {@link #init(IEventBus)}。本类不引用开发外壳、测试桩或
 * 宿主类型。</p>
 */
public final class CrystalToolsModule {

    /** 正式资源命名空间（与开发外壳 mod id 分开）。 */
    public static final String NAMESPACE = CrystalToolsIds.NAMESPACE;

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, NAMESPACE);

    private static final DeferredRegister<Codec<? extends IGlobalLootModifier>> GLOBAL_LOOT_MODIFIER_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, NAMESPACE);

    /** 点化晶石物品：{@code writ:enlightenment_crystal}，最大堆叠 1，重复使用不消耗。 */
    public static final RegistryObject<Item> ENLIGHTENMENT_CRYSTAL = ITEMS.register(
            CrystalToolsIds.ENLIGHTENMENT_CRYSTAL_PATH,
            () -> new EnlightenmentCrystalItem(new Item.Properties().stacksTo(1)));

    /** 阶段 05 原型：雷击晶石（直接接触反噬）。 */
    public static final RegistryObject<Item> LIGHTNING_CRYSTAL = ITEMS.register(
            CrystalToolsIds.LIGHTNING_CRYSTAL_PATH,
            () -> new LightningCrystalItem(new Item.Properties().stacksTo(1)));

    /** 阶段 05 原型：雷击法杖（免除直接接触反噬）。 */
    public static final RegistryObject<Item> LIGHTNING_STAFF = ITEMS.register(
            CrystalToolsIds.LIGHTNING_STAFF_PATH,
            () -> new LightningStaffItem(new Item.Properties().stacksTo(1)));

    /** 末地城战利品修改器序列化器：JSON type 为 {@code writ:end_city_enlightenment}。 */
    public static final RegistryObject<Codec<? extends IGlobalLootModifier>> END_CITY_ENLIGHTENMENT_SERIALIZER =
            GLOBAL_LOOT_MODIFIER_SERIALIZERS.register(
                    CrystalToolsIds.END_CITY_LOOT_MODIFIER_SERIALIZER_PATH,
                    () -> EnlightenmentEndCityLootModifier.CODEC);

    private static boolean initialized;

    private CrystalToolsModule() {
    }

    /**
     * 模块唯一初始化入口。必须且只能在宿主/外壳的 Mod 构造期调用一次。
     *
     * <p>宿主同步清单：调用本方法；把 {@link #ENLIGHTENMENT_CRYSTAL} 加入 {@code writ:writs}
     * 创造栏；合并 {@code assets/writ/lang} 与 {@code data/forge/loot_modifiers} 的共享列表；
     * 同步 {@code META-INF/accesstransformer.cfg} 中的最小条目；对专用服务器与最终单 JAR 做
     * 跨模块验收。详见导入清单。</p>
     */
    public static void init(IEventBus modEventBus) {
        if (initialized) {
            throw new IllegalStateException("CrystalToolsModule.init must be called exactly once");
        }
        initialized = true;

        ITEMS.register(modEventBus);
        GLOBAL_LOOT_MODIFIER_SERIALIZERS.register(modEventBus);
        EnlightenmentCooldownSync.register();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            EnlightenmentCooldownClient.register(modEventBus);
        }

        // 阶段 05：注册自定义配方 ingredient（writ:channeling_book，引雷等级 >=1 的附魔书）。
        modEventBus.addListener(CrystalToolsModule::onCommonSetup);

        // 服务器存档级配置：world/serverconfig/writ-crystal-tools-server.toml
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, CrystalToolsConfig.SPEC,
                CrystalToolsIds.SERVER_CONFIG_FILE);

        CrystalToolEvents.register();
        LightningToolEvents.register();
    }

    /**
     * 配方 ingredient 序列化器注册必须放在 common setup 的同步任务里（{@code enqueueWork}），
     * 保证服务端配方加载与客户端配方同步之前已注册；该表是 Forge 静态映射，不能并行注册。
     */
    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> CraftingHelper.register(ChannelingBookIngredient.ID,
                ChannelingBookIngredient.Serializer.INSTANCE));
    }

    /** 独立开发外壳的创造栏内容；正式宿主自行把物品加入 {@code writ:writs}。 */
    public static void addCreativeTabItems(CreativeModeTab.Output output) {
        output.accept(ENLIGHTENMENT_CRYSTAL.get());
        output.accept(LIGHTNING_CRYSTAL.get());
        output.accept(LIGHTNING_STAFF.get());
    }
}
