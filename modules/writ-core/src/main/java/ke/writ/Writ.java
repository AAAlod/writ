package ke.writ;

import com.mojang.logging.LogUtils;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;
import com.mojang.serialization.Codec;
import net.minecraftforge.common.loot.IGlobalLootModifier;

public final class Writ {
    public static final String ID = "writ";
    static final int CONFIG_SCHEMA_VERSION = 1;
    static final Logger LOG = LogUtils.getLogger();
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<Codec<? extends IGlobalLootModifier>> LOOT_MODIFIERS = DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, ID);
    private static final RegistryObject<Codec<? extends IGlobalLootModifier>> CHEST_LOOT = LOOT_MODIFIERS.register("chest_loot", () -> ChestLoot.CODEC);
    private static final RegistryObject<Codec<? extends IGlobalLootModifier>> HERO_GIFTS = LOOT_MODIFIERS.register("hero_gifts", () -> HeroGifts.CODEC);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB, ID);
    public static final RegistryObject<Item> NORMAL = ITEMS.register("trade_writ", () -> new WritItem(new Item.Properties()));
    public static final RegistryObject<Item> RANDOM = ITEMS.register("random_writ", () -> new WritItem(new Item.Properties()));
    public static final RegistryObject<Item> CHAOS = ITEMS.register("chaos_writ", () -> new WritItem(new Item.Properties()));
    static final RegistryObject<Item> STITCHED_DOLL = ITEMS.register("stitched_doll", StitchedDollItem::new);
    private static final RegistryObject<Codec<? extends IGlobalLootModifier>> DOLL_LOOT =
            LOOT_MODIFIERS.register("stitched_doll", () -> StitchedDollLoot.CODEC);
    private static final RegistryObject<CreativeModeTab> TAB = TABS.register("writs", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.writ")).withTabsBefore(CreativeModeTabs.SPAWN_EGGS).icon(() -> new ItemStack(NORMAL.get())).displayItems((p, out) -> { out.accept(NORMAL.get()); out.accept(RANDOM.get()); out.accept(CHAOS.get()); out.accept(STITCHED_DOLL.get()); }).build());
    static final DollFollowing DOLL_FOLLOWING = new DollFollowing();
    private static final ForgeConfigSpec CONFIG;
    private static final ForgeConfigSpec.IntValue DOLL_MAX_FOLLOW_DISTANCE;
    private static ObtainMode configuredMode = ObtainMode.TRADE;
    private static final ForgeConfigSpec.IntValue NORMAL_LIMIT, CHAOS_LIMIT, TOTAL_LIMIT;
    private static final ForgeConfigSpec.ConfigValue<String> OBTAIN_MODE;
    private static final ForgeConfigSpec.IntValue CHAOS_USES, CHAOS_XP;
    private static final ForgeConfigSpec.DoubleValue CHAOS_MULTIPLIER;
    private static final ForgeConfigSpec.DoubleValue GENERAL_LOOT_CHANCE;
    private static final ForgeConfigSpec.BooleanValue HERO_GIFTS_ENABLED;
    private static final ForgeConfigSpec.IntValue HERO_GIFTS_RANDOM, HERO_GIFTS_CHAOS;
    record ChaosParams(int uses, int xp, float multiplier) { }
    private static volatile ChaosParams chaosParameters = new ChaosParams(12, 0, 0.05f);
    static ChaosParams chaosParameters() { return chaosParameters; }
    record HeroGiftParams(boolean enabled, int randomPercent, int chaosPercent, boolean valid) { }
    private static boolean invalidGiftConfig;
    private static volatile HeroGiftParams heroGiftParams = new HeroGiftParams(false, 0, 0, false);
    static HeroGiftParams heroGiftParameters() { return heroGiftParams; }
    static double generalLootChance() { return GENERAL_LOOT_CHANCE.get(); }
    static void refreshHeroGiftParameters() {
        boolean enabled = HERO_GIFTS_ENABLED.get();
        int random = HERO_GIFTS_RANDOM.get(), chaos = HERO_GIFTS_CHAOS.get();
        boolean valid = !invalidGiftConfig && random >= 0 && chaos >= 0 && (long) random + chaos <= 100;
        if (!valid && !invalidGiftConfig) LOG.error("Invalid hero_gifts percentages: random_percent={}, chaos_percent={}; hero gift replacement disabled", random, chaos);
        heroGiftParams = new HeroGiftParams(enabled, random, chaos, valid);
    }
    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Internal configuration schema version. Do not edit; used by Writ's recovery logic.")
                .defineInRange("schema_version", CONFIG_SCHEMA_VERSION, 0, Integer.MAX_VALUE);
        GENERAL_LOOT_CHANCE = b.comment("Two general writ rolls per eligible Overworld chest, barrel or chest minecart.",
                        "Chance per roll. Set to 0 to disable these rolls.",
                        "Read at game or dedicated server process startup. Restart the process to apply changes.")
                .defineInRange("general_loot_chance", 0.25, 0.0, 1.0);
        NORMAL_LIMIT = b.comment("Maximum trade and random writs one villager can accept together. 0 disables both.",
                        "Read at game or dedicated server process startup. The server checks the limit on each use.",
                        "Lowering it never removes trades already added.")
                .defineInRange("max_normal_added_per_villager", 8, 0, 1000000);
        CHAOS_LIMIT = b.comment("Maximum chaos writs one villager can accept. 0 disables chaos writs.",
                        "Read at game or dedicated server process startup. The server checks the limit on each use.",
                        "Lowering it never removes trades already added.")
                .defineInRange("max_chaos_added_per_villager", 3, 0, 1000000);
        TOTAL_LIMIT = b.comment("Maximum trade, random and chaos writs combined that one villager can accept; applies on top of the two limits above.",
                        "Trade and random writs share normalAppliedCount; chaos writs use chaosAppliedCount.",
                        "Read at game or dedicated server process startup. The server checks the limit on each use.")
                .defineInRange("max_total_added_per_villager", 10, 0, 2000000);
        b.push("chaos_writ");
        OBTAIN_MODE = b.comment("How chaos writs are obtained:",
                        "  TRADE   - Chaos Writ Unlock writs drop naturally; villagers that sign one sell chaos writs. The crafting recipe is removed.",
                        "  CRAFT_9 - Nine trade writs craft one chaos writ. Writs that sell chaos writs no longer drop naturally.",
                        "Village hero gifts are independent of these two chaos writ sources.",
                        "Any other value falls back to TRADE. Read at game or dedicated server process startup; restart it after changing this setting.")
                .define("obtain_mode", "TRADE", value -> value != null);
        CHAOS_USES = b.comment("Uses of each new chaos trade before the villager must restock. Read at game or dedicated server process startup; existing trades keep their values.")
                .defineInRange("max_uses", 12, 1, Integer.MAX_VALUE);
        CHAOS_XP = b.comment("Villager experience granted per chaos trade. Read at game or dedicated server process startup; existing trades keep their values.")
                .defineInRange("villager_xp", 0, 0, Integer.MAX_VALUE);
        CHAOS_MULTIPLIER = b.comment("Vanilla price multiplier of new chaos trades: how strongly demand and reputation change the price.",
                        "Read at game or dedicated server process startup; existing trades keep their values.")
                .defineInRange("price_multiplier", 0.05, 0.0, (double) Float.MAX_VALUE);
        b.pop();
        b.push("hero_gifts");
        HERO_GIFTS_ENABLED = b.comment(
                "Set to false to disable all writ replacements for village hero gifts, including profession overrides.",
                "Profession data inherits each omitted percentage from the global settings below.",
                "All hero_gifts settings are read at game or dedicated server process startup. Restart to apply changes.")
            .define("enabled", true);
        HERO_GIFTS_RANDOM = b.comment(
                "Chance (0-100) that a hero gift becomes one random writ.",
                "If the global random_percent + chaos_percent exceeds 100, replacements stop for all professions.")
            .defineInRange("random_percent", 8, 0, 100);
        HERO_GIFTS_CHAOS = b.comment(
                "Chance (0-100) that a hero gift becomes one chaos writ.",
                "The remaining chance keeps the vanilla gift.")
            .defineInRange("chaos_percent", 2, 0, 100);
        b.pop();
        b.push("stitched_doll");
        DOLL_MAX_FOLLOW_DISTANCE = b.comment(
                "Maximum straight-line distance (blocks) for a stitched doll to pull a loaded villager in the same dimension.",
                "Read by the server at game or dedicated server process startup; restart it after changing this setting.")
                .defineInRange("max_follow_distance", 32, 3, Integer.MAX_VALUE);
        b.pop();
        CONFIG = b.build();
    }
    public Writ(IEventBus bus) {
        Path configPath = FMLPaths.CONFIGDIR.get().resolve("writ-common.toml");
        ConfigFile.LoadResult loaded = ConfigFile.load(CONFIG, configPath, CONFIG_SCHEMA_VERSION);
        switch (loaded.status()) {
            case INVALID_GIFTS -> {
                invalidGiftConfig = true;
                LOG.error("{} Hero gift replacement disabled until restart.", loaded.message());
            }
            case CREATED, UPGRADED, CORRECTED -> LOG.info("Writ config {}: {} ({})", configPath, loaded.status(), loaded.message());
            case SAVE_FAILED, BACKUP_FAILED, RECOVERED, INCOMPATIBLE, FAILED -> LOG.warn("Writ config {}: {} ({})", configPath, loaded.status(), loaded.message());
            case LOADED -> LOG.debug("Writ config {}: {}", configPath, loaded.message());
        }
        try {
            applyConfig();
        } catch (RuntimeException invalid) {
            LOG.error("Could not apply Writ settings from {}. Using defaults in memory.", configPath, invalid);
            ConfigFile.defaults(CONFIG, invalid.toString());
            applyConfig();
        }
        VariantNet.register();
        DollInput.register();
        ITEMS.register(bus); TABS.register(bus); LOOT_MODIFIERS.register(bus);
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.addListener(ContractExemption::registerCommands);
        MinecraftForge.EVENT_BUS.register(new BossDrops());
        MinecraftForge.EVENT_BUS.register(new ContainerPayments());
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, StitchedDollItem::interact);
        MinecraftForge.EVENT_BUS.register(DOLL_FOLLOWING);
        MinecraftForge.EVENT_BUS.register(Conversions.class);
    }
    static int dollMaxFollowDistance() { return DOLL_MAX_FOLLOW_DISTANCE.get(); }

    private static void applyConfig() {
        float multiplier = CHAOS_MULTIPLIER.get().floatValue();
        PresetChecks.trade(CHAOS_USES.get(), CHAOS_XP.get(), multiplier);
        chaosParameters = new ChaosParams(CHAOS_USES.get(), CHAOS_XP.get(), multiplier);
        refreshHeroGiftParameters();
        Object raw = OBTAIN_MODE.get();
        ObtainMode mode = ObtainMode.parse(raw);
        if (!(raw instanceof String text) || !text.equals(mode.name())) LOG.error("Invalid chaos_writ.obtain_mode {}; using TRADE until restart", raw);
        configuredMode = mode;
        Presets.INSTANCE.startMode(configuredMode);
    }
    static ObtainMode recipeMode() {
        if (Presets.INSTANCE.modeReady()) return Presets.INSTANCE.activeMode();
        return configuredMode;
    }
    @SubscribeEvent public void reload(AddReloadListenerEvent event) {
        Presets.INSTANCE.startMode(configuredMode);
        event.addListener(Presets.INSTANCE.reloadListener(event.getConditionContext()));
        event.addListener(new RecipeFilter(event.getServerResources().getRecipeManager()));
    }
    @SubscribeEvent public void serverAboutToStart(ServerAboutToStartEvent event) {
        Presets.INSTANCE.startMode(configuredMode);
        refreshHeroGiftParameters();
    }
    @SubscribeEvent public void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) VariantNet.logout(player);
    }
    @SubscribeEvent public void serverStopped(ServerStoppedEvent event) {
        VariantNet.discardSessions();
        Presets.INSTANCE.stopMode();
        heroGiftParams = new HeroGiftParams(false, 0, 0, false);
    }
    @SubscribeEvent public void syncDatapacks(OnDatapackSyncEvent event) {
        // A full sync follows successful reload. A single player's login must not dismiss anyone's screen.
        if (event.getPlayer() == null) VariantNet.closeStaleSessions(Presets.INSTANCE.currentSnapshot());
        // Vanilla sends the recipe definitions and then the initial known-recipe book after this event.
        if (Presets.INSTANCE.activeMode() != ObtainMode.CRAFT_9) return;
        var manager = event.getPlayerList().getServer().getRecipeManager();
        manager.byKey(new net.minecraft.resources.ResourceLocation(RecipeRules.CHAOS_RECIPE))
                .ifPresent(recipe -> event.getPlayers().forEach(player -> player.getRecipeBook().add(recipe)));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void interact(PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        boolean normal = stack.is(NORMAL.get()), random = stack.is(RANDOM.get()), chaos = stack.is(CHAOS.get());
        if (!normal && !random && !chaos) return;
        if (event.getTarget().getType() != EntityType.VILLAGER) {
            if (!event.getLevel().isClientSide && isOtherMerchant(event.getTarget()))
                event.getEntity().displayClientMessage(Component.translatable("writ.message.other_merchant"), true);
            return;
        }
        // Provisional Forge event path: client/server behavior must be verified in a real client.
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (event.getLevel().isClientSide) return;
        sign(event.getEntity(), (Villager) event.getTarget(), stack, event.getHand());
    }

    static void sign(Player player, Villager v, ItemStack stack, InteractionHand hand) {
        if (player.isSpectator()) return;
        if (!v.isAlive()) { message(player, "villager.dead"); return; }
        if (!player.isAlive()) { message(player, "player_dead"); return; }
        if (ContractExemption.isActive(v)) {
            refuse(player, v, Component.translatable("writ.message.contract_exempt"));
            return;
        }
        boolean normal = stack.is(NORMAL.get()), random = stack.is(RANDOM.get());
        boolean usesNormalQuota = normal || random;
        // Same eligibility rule as before; each cause gets its own wording so the player knows what to fix.
        VillagerProfession profession = v.getVillagerData().getProfession();
        String ineligible = v.isBaby() ? "villager.baby" : profession == VillagerProfession.NONE ? "villager.unemployed" : profession == VillagerProfession.NITWIT ? "villager.nitwit" : v.getVillagerXp() <= 0 ? "villager.novice" : null;
        if (ineligible != null) { refuse(player, v, Component.translatable("writ.message." + ineligible)); return; }
        if (v.isTrading()) { message(player, "busy"); return; }
        CompoundTag root = v.getPersistentData();
        if (root.contains(ID) && !root.contains(ID, Tag.TAG_COMPOUND)) { message(player, "invalid_data"); return; }
        CompoundTag data = root.getCompound(ID);
        if (root.contains(ID) && (!data.contains("version", Tag.TAG_INT) || !data.contains("normalAppliedCount", Tag.TAG_INT) || !data.contains("chaosAppliedCount", Tag.TAG_INT))) { LOG.error("Incomplete contract data on villager {}", v.getUUID()); message(player, "invalid_data"); return; }
        if (!validCounter(data, "normalAppliedCount") || !validCounter(data, "chaosAppliedCount") || (data.contains("version") && (!data.contains("version", Tag.TAG_INT) || data.getInt("version") != 1))) { LOG.error("Invalid contract data on villager {}", v.getUUID()); message(player, "invalid_data"); return; }
        int n = data.getInt("normalAppliedCount"), c = data.getInt("chaosAppliedCount");
        if (!Limits.allows(n, c, NORMAL_LIMIT.get(), CHAOS_LIMIT.get(), TOTAL_LIMIT.get(), usesNormalQuota)) { refuse(player, v, Component.translatable("writ.message.limit." + ((long) n + c >= TOTAL_LIMIT.get() ? "total" : usesNormalQuota ? "trade" : "chaos"))); return; }
        MerchantOffer offer;
        if (random) {
            Presets.Snapshot snapshot = Presets.INSTANCE.currentSnapshot();
            ResourceLocation professionId = BuiltInRegistries.VILLAGER_PROFESSION.getKey(profession);
            var candidates = Presets.randomCandidates(snapshot, professionId);
            Inventory inventory = player.getInventory();
            int slot = inventory.getFreeSlot();
            if (!player.getAbilities().instabuild && stack.getCount() == 1)
                slot = hand == InteractionHand.MAIN_HAND ? inventory.selected : Inventory.SLOT_OFFHAND;
            // Check every eligible outcome before rolling. Refusing only after a draw would bias retries.
            if (slot < 0 && Presets.mayNeedSelection(snapshot, candidates)) {
                message(player, "random.needs_slot");
                return;
            }
            Optional<String> selected = Presets.randomPreset(snapshot, candidates, v.level().getRandom());
            if (selected.isEmpty()) { message(player, "random.empty_pool"); return; }
            Presets.Preset preset = snapshot.presets().get(ResourceLocation.tryParse(selected.get()));
            if (!preset.variants().isEmpty()) {
                ItemStack contract = Presets.INSTANCE.contractFor(snapshot, selected.get());
                if (contract.isEmpty()) { message(player, "random.empty_pool"); return; }
                storeRandomDraw(player, v, slot, stack, contract);
                return;
            }
            offer = Presets.offerFor(preset, null);
        } else {
            Presets.OfferResult resolution = normal ? Presets.INSTANCE.resolveOffer(stack, v) : null;
            offer = normal ? resolution.offer() : Chaos.offer(v.level().getRandom());
            if (offer == null) {
                if (normal && resolution.failure().equals("profession_mismatch")) refuse(player, v, Component.translatable("writ.message.profession_mismatch", Texts.professions(Presets.INSTANCE.professionsOf(stack))));
                else message(player, !normal ? "empty_pool" : resolution.failure().equals("preset_missing") && (!stack.hasTag() || stack.getTag().getString("preset_id").isEmpty()) ? "blank" : resolution.failure());
                return;
            }
        }
        v.getOffers().add(offer);
        data.putInt("version", 1);
        data.putInt("normalAppliedCount", n);
        data.putInt("chaosAppliedCount", c);
        data.putInt(usesNormalQuota ? "normalAppliedCount" : "chaosAppliedCount", usesNormalQuota ? n + 1 : c + 1);
        root.put(ID, data);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        // Mirror vanilla's own cues: the villager agrees aloud and sparkles as it does when it gains trades.
        v.playSound(SoundEvents.VILLAGER_YES, 1.0F, v.getVoicePitch());
        v.level().broadcastEntityEvent(v, (byte) 14);
        player.displayClientMessage(Component.translatable("writ.message.success", Texts.trade(offer)), true);
    }
    private static void storeRandomDraw(Player player, Villager villager, int slot,
                                        ItemStack random, ItemStack contract) {
        Inventory inventory = player.getInventory();
        if (!player.getAbilities().instabuild) random.shrink(1);
        inventory.setItem(slot, contract);
        inventory.setChanged();
        if (player instanceof ServerPlayer serverPlayer && serverPlayer.connection != null
                && VariantNet.openRandom(serverPlayer, slot, contract, villager)) return;
        message(player, "random.choose");
    }

    /** The villager itself turns the writ down: it shakes its head, as it does when it has nothing to trade. */
    private static void refuse(Player player, Villager v, Component reason) {
        v.setUnhappyCounter(40);
        v.playSound(SoundEvents.VILLAGER_NO, 1.0F, v.getVoicePitch());
        player.displayClientMessage(reason, true);
    }
    private static boolean validCounter(CompoundTag tag, String key) { return !tag.contains(key) || (tag.contains(key, Tag.TAG_INT) && tag.getInt(key) >= 0); }
    static boolean isOtherMerchant(net.minecraft.world.entity.Entity entity) { return entity.getType() != EntityType.VILLAGER && entity instanceof Merchant; }
    private static void message(Player player, String key) { player.displayClientMessage(Component.translatable("writ.message." + key), true); }
}
