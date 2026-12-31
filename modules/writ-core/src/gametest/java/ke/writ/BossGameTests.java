package ke.writ;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.util.Map;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import net.minecraft.world.level.storage.LevelResource;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class BossGameTests {
    @GameTest(template = "empty")
    public static void bossSourceProbabilities(GameTestHelper h) {
        var snapshot = Presets.INSTANCE.currentSnapshot();
        var expected = Map.of("minecraft:ender_dragon", Map.of("writ:sr",40,"writ:ssr",40,"writ:ur",20), "minecraft:wither", Map.of("writ:ssr",50,"writ:ur",50),
                "minecraft:elder_guardian", Map.of("writ:sr",60,"writ:ssr",30,"writ:ur",10), "minecraft:warden", Map.of("writ:sr",40,"writ:ssr",40,"writ:ur",20));
        for (var e : expected.entrySet()) {
            var boss = snapshot.bosses().get(e.getKey());
            h.assertTrue(boss != null && !boss.inheritGlobalWeights() && boss.chance() == 0.30 && boss.overrides().equals(e.getValue()), "boss source invalid " + e.getKey());
        }
        var candidates = snapshot.candidates(); var weights = snapshot.rarities();
        var dragon = snapshot.bosses().get("minecraft:ender_dragon");
        // Tier roll 0..39 is SR, 40..79 SSR, 80..99 UR; each tier of the dragon line has one preset.
        for (var roll : Map.of(0L, "writ:dragon_breath_supply", 40L, "writ:end_crystal_supply", 99L, "writ:gear_skyfall_bow").entrySet()) {
            var calls = new java.util.concurrent.atomic.AtomicInteger();
            String picked = LootRules.select(candidates, weights, dragon, bound -> calls.getAndIncrement() == 0 ? roll.getKey() : 0).orElseThrow();
            h.assertTrue(picked.equals(roll.getValue()), "dragon tier roll " + roll.getKey() + " picked " + picked);
        }
        var wither = snapshot.bosses().get("minecraft:wither");
        var seen = new java.util.TreeSet<String>();
        for (long tier : new long[]{0, 99}) for (long pick = 0; pick < 3; pick++) { final long t = tier, p = pick; var calls = new java.util.concurrent.atomic.AtomicInteger();
            seen.add(LootRules.select(candidates, weights, wither, bound -> calls.getAndIncrement() == 0 ? t : Math.min(p, bound - 1)).orElseThrow()); }
        h.assertTrue(seen.equals(new java.util.TreeSet<>(java.util.Set.of("writ:wither_rose_supply","writ:nether_star_supply","writ:gear_edge_sword","writ:gear_bulwark_chestplate"))), "wither line " + seen);
        h.succeed();
    }
    // GameTest's helper attempts a login with a null Netty channel in this MDK.
    // Register only the UUID lookup synchronously, then always restore it.
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> online(GameTestHelper helper) throws Exception {
        Field field = PlayerList.class.getDeclaredField("playersByUUID");
        field.setAccessible(true);
        return (Map<UUID, ServerPlayer>) field.get(helper.getLevel().getServer().getPlayerList());
    }
    private static ServerPlayer player(GameTestHelper helper) {
        var player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), new GameProfile(UUID.randomUUID(), "boss-test"));
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        player.setPos(pos.getX(), pos.getY(), pos.getZ());
        return player;
    }
    private static int contracts(ServerPlayer p) {
        return p.getInventory().items.stream().filter(s -> s.is(Writ.NORMAL.get())).mapToInt(ItemStack::getCount).sum();
    }
    private static void favorableRoll(net.minecraft.world.entity.LivingEntity entity) {
        for (long seed = 0; seed < 10000; seed++) {
            entity.getRandom().setSeed(seed);
            if (entity.getRandom().nextDouble() < 0.30) { entity.getRandom().setSeed(seed); return; }
        }
        throw new IllegalStateException("no favorable deterministic seed");
    }
    public static final class FavorableDeathRoll {
        private final net.minecraft.world.entity.LivingEntity target;
        private FavorableDeathRoll(net.minecraft.world.entity.LivingEntity target) { this.target=target; }
        @net.minecraftforge.eventbus.api.SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
        public void beforeDeath(LivingDeathEvent event) { if (event.getEntity()==target) favorableRoll(target); }
    }
    private static void hurtFavorable(net.minecraft.world.entity.LivingEntity target, Runnable hurt) {
        var listener=new FavorableDeathRoll(target); MinecraftForge.EVENT_BUS.register(listener);
        try { hurt.run(); } finally { MinecraftForge.EVENT_BUS.unregister(listener); }
    }
    @GameTest(template = "empty")
    public static void witherPlayerDeathOnce(GameTestHelper h) throws Exception {
        var p = player(h); var online = online(h); online.put(p.getUUID(), p);
        try {
            var boss = h.spawn(EntityType.WITHER, new BlockPos(1, 1, 1)); boss.setHealth(1);
            hurtFavorable(boss, () -> boss.hurt(h.getLevel().damageSources().playerAttack(p), 100));
            h.assertTrue(boss.isDeadOrDying() && contracts(p) == 1, "player death must grant one contract");
            MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(boss, h.getLevel().damageSources().playerAttack(p)));
            h.assertTrue(contracts(p) == 1, "repeated death must not grant another");
        } finally { online.remove(p.getUUID()); }
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void witherNoCreditOrFakePlayer(GameTestHelper h) {
        var boss = h.spawn(EntityType.WITHER, new BlockPos(1, 1, 1)); boss.kill();
        var fake = FakePlayerFactory.getMinecraft(h.getLevel()); fake.getInventory().clearContent();
        var other = h.spawn(EntityType.WITHER, new BlockPos(1, 1, 1)); other.setHealth(1);
        hurtFavorable(other, () -> other.hurt(h.getLevel().damageSources().playerAttack(fake), 100));
        h.assertTrue(other.isDeadOrDying() && other.getKillCredit() == fake, "fixture must kill with FakePlayer credit");
        h.assertTrue(contracts(fake) == 0, "FakePlayer must not receive a contract");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(1, 1, 1))).inflate(8)).stream().noneMatch(e -> e.getItem().is(Writ.NORMAL.get())), "uncredited death dropped a contract");
        h.succeed();
    }
    private static final class DelayedArrow extends Arrow {
        DelayedArrow(ServerPlayer owner) {
            super(owner.level(), owner);
            setDeltaMovement(1, 0, 0);
            setBaseDamage(100);
        }

        void hit(net.minecraft.world.entity.Entity target) {
            onHitEntity(new EntityHitResult(target));
        }
    }

    @GameTest(template = "empty", batch = "isolated_posthumous_rewards")
    public static void delayedKillSurvivesRespawn(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var keep = level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean previous = keep.get();
        try {
            keep.set(false, level.getServer());
            delayedKill(h, false, false);
            keep.set(true, level.getServer());
            delayedKill(h, false, true);
            delayedKill(h, true, false);
        } finally {
            keep.set(previous, level.getServer());
        }
        h.succeed();
    }

    private static void delayedKill(GameTestHelper h, boolean full, boolean expectInventory) throws Exception {
        var level = h.getLevel();
        var player = new SigningGameTests.Recorder(h, true);
        player.setPos(h.absolutePos(new BlockPos(2, 1, 2)).getCenter());
        var players = online(h);
        players.put(player.getUUID(), player);
        try {
            if (full) for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
            var boss = h.spawn(EntityType.ELDER_GUARDIAN, new BlockPos(1, 1, 1));
            boss.setHealth(1);
            var arrow = new DelayedArrow(player);
            player.hurt(level.damageSources().genericKill(), 10000);
            h.assertTrue(!player.isAlive() && !player.isRemoved() && arrow.getOwner() == player, "missing death window");
            hurtFavorable(boss, () -> arrow.hit(boss));
            h.assertTrue(boss.isDeadOrDying() && boss.getKillCredit() == player, "lost kill credit");
            var drops = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3),
                    e -> e.getItem().is(Writ.NORMAL.get()));
            h.assertTrue(contracts(player) == (expectInventory ? 1 : 0) && drops.size() == (expectInventory ? 0 : 1),
                    "reward lost or duplicated before respawn");
            for (var drop : drops) {
                h.assertTrue(drop.getItem().getCount() == 1 && drop.hasGlowingTag()
                        && Math.abs(drop.getX() - player.getX()) < 0.01 && Math.abs(drop.getZ() - player.getZ()) < 0.01,
                        "expected a glowing reward at the death location");
            }
            String key = expectInventory ? "writ.message.boss_reward" : "writ.message.boss_death_dropped";
            h.assertTrue(player.chat.size() == 1 && player.chat.get(0).getKey().equals(key) && player.messages.isEmpty(),
                    "wrong chat feedback on death");
            var next = new ServerPlayer(level.getServer(), level, player.getGameProfile());
            next.restoreFrom(player, false);
            h.assertTrue(contracts(next) == (expectInventory ? 1 : 0) && drops.stream().noneMatch(ItemEntity::isRemoved),
                    "wrong reward after respawn");
            drops.forEach(ItemEntity::discard);
        } finally {
            players.remove(player.getUUID());
        }
    }

    @GameTest(template = "empty", batch = "isolated_posthumous_rewards")
    public static void deathRewardSummaryReportsOnlyConfirmedDrops(GameTestHelper h) {
        var level = h.getLevel();
        var player = new SigningGameTests.Recorder(h, true);
        player.setPos(h.absolutePos(new BlockPos(2, 1, 2)).getCenter());
        player.setHealth(0);
        var keep = level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean previous = keep.get();
        try {
            keep.set(false, level.getServer());
            var rewards = new BossDrops.Rewards(EntityType.WITHER.create(level));
            var stack = Presets.INSTANCE.contractFor(Presets.INSTANCE.currentSnapshot(), "writ:a_unlock");
            rewards.deliver(player, stack.copy());
            rewards.deliver(player, stack.copy());
            rewards.notifyPlayer(player);
            h.assertTrue(player.chat.size() == 1 && player.chat.get(0).getKey().equals("writ.message.boss_death_rewards")
                    && java.util.Arrays.equals(player.chat.get(0).getArgs(), new Object[]{0, 2}), "death drop summary");
            var interrupted = new BossDrops.Rewards(EntityType.WITHER.create(level));
            interrupted.deliver(player, stack.copy());
            var listener = new CancelRewards();
            MinecraftForge.EVENT_BUS.register(listener);
            try {
                interrupted.deliver(player, stack.copy());
            } finally {
                MinecraftForge.EVENT_BUS.unregister(listener);
            }
            interrupted.notifyPlayer(player);
            h.assertTrue(listener.attempts == 1 && contracts(player) == 0 && player.messages.isEmpty() && player.chat.size() == 2
                    && player.chat.get(1).getKey().equals("writ.message.boss_death_unconfirmed")
                    && java.util.Arrays.equals(player.chat.get(1).getArgs(), new Object[]{0, 1, 1}), "unconfirmed death drop");
        } finally {
            keep.set(previous, level.getServer());
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void fullInventoryDropsAtPlayer(GameTestHelper h) throws Exception {
        var p = player(h); var online = online(h); online.put(p.getUUID(), p);
        try {
            p.setPos(p.getX() + 10, p.getY(), p.getZ());
            for (int i = 0; i < p.getInventory().items.size(); i++) p.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
            var existing = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(3)).stream().map(ItemEntity::getUUID).collect(java.util.stream.Collectors.toSet());
            var boss = h.spawn(EntityType.WITHER, new BlockPos(1, 1, 1)); boss.setHealth(1);
            hurtFavorable(boss, () -> boss.hurt(h.getLevel().damageSources().playerAttack(p), 100));
            var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(3)).stream().filter(e -> !existing.contains(e.getUUID()) && e.getItem().is(Writ.NORMAL.get())).toList();
            h.assertTrue(contracts(p) == 0 && drops.size() == 1 && drops.get(0).getItem().getCount() == 1, "full inventory must drop exactly one contract");
            var reward = drops.get(0);
            long now = h.getLevel().getGameTime();
            BossDrops.expireGlow(reward, now + 199);
            h.assertTrue(reward.hasGlowingTag(), "reward stopped glowing before 10 seconds");
            BossDrops.expireGlow(reward, now + 200);
            h.assertFalse(reward.hasGlowingTag(), "reward glow outlasted 10 seconds");
            h.assertTrue(Math.abs(drops.get(0).getX() - p.getX()) < 0.01 && Math.abs(drops.get(0).getZ() - p.getZ()) < 0.01, "contract must drop at player, not boss");
            p.getAbilities().instabuild = true;
            var rewards = new BossDrops.Rewards(boss);
            for (int i = 0; i < 2; i++) rewards.deliver(p, reward.getItem().copy());
            var extra = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(p.blockPosition()).inflate(3),
                    e -> e != reward && !existing.contains(e.getUUID()) && e.getItem().is(Writ.NORMAL.get()));
            h.assertTrue(contracts(p) == 0 && extra.size() == 2
                    && extra.stream().allMatch(e -> e.getItem().getCount() == 1 && e.hasGlowingTag()), "creative rewards lost");
            extra.forEach(ItemEntity::discard);
        } finally { online.remove(p.getUUID()); }
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void dragonPlayerDeathOnce(GameTestHelper h) throws Exception {
        var p = player(h); var online = online(h); online.put(p.getUUID(), p);
        try {
            var dragon = h.spawn(EntityType.ENDER_DRAGON, new BlockPos(1, 2, 1));
            h.assertTrue(dragon.getDragonFight() == null, "fixture must have no dragon fight");
            dragon.setHealth(1);
            hurtFavorable(dragon, () -> dragon.hurt(dragon.head, h.getLevel().damageSources().playerAttack(p), 100));
            h.assertTrue(dragon.isDeadOrDying() && contracts(p) == 1, "dragon death must grant one contract");
            MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(dragon, h.getLevel().damageSources().playerAttack(p)));
            h.assertTrue(contracts(p) == 1, "dragon death must not grant twice");
            h.runAfterDelay(10, () -> {
                try {
                    h.assertTrue(dragon.dragonDeathTime > 0 && contracts(p) == 1, "dragon death animation must not grant twice");
                    h.succeed();
                } finally { online.remove(p.getUUID()); }
            });
        } catch (Throwable failure) { online.remove(p.getUUID()); throw failure; }
    }
    @GameTest(template = "empty")
    public static void disconnectedCreditGetsNothing(GameTestHelper h) {
        var p = player(h);
        var boss = h.spawn(EntityType.WITHER, new BlockPos(1, 1, 1)); boss.setHealth(1);
        hurtFavorable(boss, () -> boss.hurt(h.getLevel().damageSources().playerAttack(p), 100));
        h.assertTrue(boss.isDeadOrDying() && boss.getKillCredit() == p && contracts(p) == 0, "offline player credit must not receive a contract");
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void mobLootRuleControlsBossReward(GameTestHelper h) throws Exception {
        var rule = h.getLevel().getGameRules().getRule(GameRules.RULE_DOMOBLOOT);
        boolean previous = rule.get();
        var p = player(h); var online = online(h); online.put(p.getUUID(), p);
        try {
            rule.set(true, h.getLevel().getServer());
            var allowed = h.spawn(EntityType.WITHER, new BlockPos(1, 1, 1)); allowed.setHealth(1);
            hurtFavorable(allowed, () -> allowed.hurt(h.getLevel().damageSources().playerAttack(p), 100));
            h.assertTrue(allowed.isDeadOrDying() && contracts(p) == 1, "doMobLoot=true must award one");
            rule.set(false, h.getLevel().getServer());
            var blocked = h.spawn(EntityType.WITHER, new BlockPos(1, 1, 1)); blocked.setHealth(1);
            hurtFavorable(blocked, () -> blocked.hurt(h.getLevel().damageSources().playerAttack(p), 100));
            h.assertTrue(blocked.isDeadOrDying() && contracts(p) == 1, "doMobLoot=false must not award");
        } finally { rule.set(previous, h.getLevel().getServer()); online.remove(p.getUUID()); }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600, batch = "isolated_sourceSettlement")
    public static void composedSourceSettlement(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var root = server.getWorldPath(LevelResource.ROOT).resolve("datapacks/baseline-tests/data/settle/writs");
        var files = new java.util.ArrayList<java.nio.file.Path>();
        TestRestore.Action restore = () -> { for (var path : files) Files.deleteIfExists(path); };
        TestRestore.Action verify = () -> {
            var snapshot = Presets.INSTANCE.currentSnapshot();
            h.assertTrue(!snapshot.bosses().containsKey("minecraft:pig")
                    && !snapshot.entities().independent().containsKey("minecraft:pig")
                    && LootGameTests.generate(h, "test_unlisted").isEmpty(), "source rolls remained after reload");
        };
        try {
            var data = new java.util.TreeMap<String, String>();
            data.put("loot/pools/test", "{'weight':0,'kind':'rarity','label':'Test'}");
            for (String key : java.util.List.of("a", "b", "extra")) {
                String keys = key.equals("extra") ? "'settle:extra','settle:repeat'" : "'settle:" + key + "'";
                data.put("presets/" + key, "{'pool':'settle:test','sources':[" + keys + "],'weight':1,"
                        + "'trade':{'cost_a':'minecraft:apple','result':'minecraft:bread'}}");
            }
            String weights = "'pool_weights':{'settle:test':1}}";
            String entity = "{'entity':'minecraft:pig',";
            String table = "{'loot_table':'writ:chests/test_unlisted',";
            String independent = "'mode':'independent','contract_drop_chance':1," + weights;
            String shared = "'inherit_global_weights':false,'contract_drop_chance':1}";
            data.put("loot/bosses/main", entity + shared);
            data.put("loot/bosses/extra", entity + "'mode':'append'," + weights);
            data.put("loot/bosses/a", entity + independent);
            data.put("loot/bosses/b", entity + independent);
            data.put("loot/bosses/repeat", entity + independent);
            data.put("loot/sources/container", table + shared);
            data.put("loot/sources/more", table + "'mode':'append'," + weights);
            data.put("loot/sources/single", table + independent);
            data.put("presets/chest", "{'pool':'settle:test','sources':['settle:more','settle:single'],'weight':1,"
                    + "'trade':{'cost_a':'minecraft:apple','result':'minecraft:bread'}}");
            for (var entry : data.entrySet()) {
                var path = root.resolve(entry.getKey() + ".json");
                Files.createDirectories(path.getParent());
                Files.writeString(path, entry.getValue().replace((char) 39, '"'), StandardOpenOption.CREATE_NEW);
                files.add(path);
            }
            server.reloadResources(server.getPackRepository().getSelectedIds()).whenComplete((ignored, failure) -> server.execute(() -> {
                try {
                    if (failure != null) throw new IllegalStateException(failure);
                    var loot = LootGameTests.generate(h, "test_unlisted");
                    h.assertTrue(loot.size() == 3 && loot.stream().allMatch(stack -> stack.getTag().getString("preset_id").equals("settle:chest")),
                            "shared and independent chest rolls did not stack");
                    for (int free : new int[]{36, 1, 0}) checkRewards(h, free);
                    TestRestore.finish(h, restore, verify, null);
                } catch (Throwable e) { TestRestore.finish(h, restore, verify, e); }
            }));
        } catch (Throwable e) { TestRestore.finish(h, restore, verify, e); }
    }

    private static void checkRewards(GameTestHelper h, int free) throws Exception {
        var p = player(h);
        var players = online(h);
        players.put(p.getUUID(), p);
        try {
            for (int i = free; i < p.getInventory().items.size(); i++)
                p.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
            var area = new AABB(p.blockPosition()).inflate(3);
            var existing = h.getLevel().getEntitiesOfClass(ItemEntity.class, area);
            var pig = h.spawn(EntityType.PIG, new BlockPos(1, 1, 1));
            pig.hurt(h.getLevel().damageSources().playerAttack(p), 100);
            h.assertTrue(pig.isDeadOrDying(), "test entity survived");
            MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(pig, h.getLevel().damageSources().playerAttack(p)));
            var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, area).stream()
                    .filter(e -> !existing.contains(e) && e.getItem().is(Writ.NORMAL.get())).toList();
            int received = free == 0 ? 0 : free == 1 ? 2 : 4;
            h.assertTrue(contracts(p) == received && drops.size() == 4 - received
                    && drops.stream().allMatch(ItemEntity::hasGlowingTag), "reward count or glow wrong, free=" + free);
            var totals = new java.util.TreeMap<String, Integer>();
            java.util.stream.Stream.concat(p.getInventory().items.stream(), drops.stream().map(ItemEntity::getItem))
                    .filter(stack -> stack.is(Writ.NORMAL.get()))
                    .forEach(stack -> totals.merge(stack.getTag().getString("preset_id"), stack.getCount(), Integer::sum));
            h.assertTrue(totals.equals(Map.of("settle:extra", 2, "settle:a", 1, "settle:b", 1)), "wrong rewards " + totals);
            drops.forEach(ItemEntity::discard);
        } finally { players.remove(p.getUUID()); }
    }

    public static final class CollectRewards {
        final java.util.List<ItemEntity> captured = new java.util.ArrayList<>();
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public void collect(net.minecraftforge.event.entity.item.ItemTossEvent event) {
            if (event.getEntity().getItem().is(Writ.NORMAL.get())) {
                captured.add(event.getEntity());
                event.setCanceled(true);
            }
        }
    }

    public static final class CancelRewards {
        int attempts;
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public void cancel(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
            if (event.getEntity() instanceof ItemEntity item && item.getItem().is(Writ.NORMAL.get())) {
                attempts++;
                event.setCanceled(true);
            }
        }
    }

    @GameTest(template = "empty", batch = "isolated_bossFeedback")
    public static void combinedBossFeedback(GameTestHelper h) {
        class Recorder extends ServerPlayer {
            int messages, sounds;
            net.minecraft.network.chat.Component last;
            Recorder() {
                super(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "reward-test"));
            }
            @Override public void displayClientMessage(net.minecraft.network.chat.Component message, boolean actionBar) {
                h.assertTrue(actionBar, "reward sent as chat");
                last = message;
                messages++;
            }
            @Override public void playNotifySound(net.minecraft.sounds.SoundEvent sound, net.minecraft.sounds.SoundSource source,
                                                  float volume, float pitch) { sounds++; }
        }
        var p = new Recorder();
        var boss = EntityType.WITHER.create(h.getLevel());
        var rewards = new BossDrops.Rewards(boss);
        rewards.notifyPlayer(p);
        h.assertTrue(p.messages == 0 && p.sounds == 0, "empty settlement sent feedback");
        var snapshot = Presets.INSTANCE.currentSnapshot();
        rewards.deliver(p, Presets.INSTANCE.contractFor(snapshot, "writ:a_unlock"));
        rewards.deliver(p, Presets.INSTANCE.contractFor(snapshot, "writ:a_unlock"));
        rewards.notifyPlayer(p);
        h.assertTrue(p.messages == 1 && p.sounds == 1
                && p.last.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents message
                && message.getKey().equals("writ.message.boss_rewards")
                && java.util.Arrays.equals(message.getArgs(), new Object[]{2, 0}), "multi-reward feedback not combined");
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        p.setPos(h.absolutePos(new BlockPos(1, 1, 1)).getCenter());
        var listener = new CancelRewards();
        var interrupted = new BossDrops.Rewards(boss);
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            interrupted.deliver(p, Presets.INSTANCE.contractFor(snapshot, "writ:a_unlock"));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        interrupted.notifyPlayer(p);
        h.assertTrue(listener.attempts == 1 && p.messages == 2 && p.sounds == 1
                && p.last.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents warning
                && warning.getKey().equals("writ.message.boss_unconfirmed")
                && java.util.Arrays.equals(warning.getArgs(), new Object[]{0, 0, 1}), "cancelled drop reported as delivered");
        var collector = new CollectRewards();
        MinecraftForge.EVENT_BUS.register(collector);
        try {
            interrupted.deliver(p, Presets.INSTANCE.contractFor(snapshot, "writ:a_unlock"));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(collector);
        }
        h.assertTrue(collector.captured.size() == 1 && !collector.captured.get(0).hasGlowingTag() && contracts(p) == 0, "captured drop reissued or glowing");
        interrupted.deliver(p, Presets.INSTANCE.contractFor(snapshot, "writ:a_unlock"));
        p.getInventory().setItem(0, ItemStack.EMPTY);
        interrupted.deliver(p, Presets.INSTANCE.contractFor(snapshot, "writ:a_unlock"));
        interrupted.notifyPlayer(p);
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                item -> item.getItem().is(Writ.NORMAL.get()));
        h.assertTrue(drops.size() == 1 && drops.get(0).hasGlowingTag() && contracts(p) == 1 && p.messages == 3 && p.sounds == 2
                && p.last.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents mixed
                && mixed.getKey().equals("writ.message.boss_unconfirmed")
                && java.util.Arrays.equals(mixed.getArgs(), new Object[]{1, 1, 2}), "wrong mixed reward feedback");
        drops.forEach(ItemEntity::discard);
        h.succeed();
    }
}
