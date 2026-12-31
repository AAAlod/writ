package ke.writ;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.frog.Tadpole;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.entity.Visibility;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class ConversionGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private static ServerPlayer owner(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "doll_owner"));
        player.setPos(h.absolutePos(POS).getCenter());
        player.setShiftKeyDown(true);
        return player;
    }

    private static ItemStack bind(ServerPlayer player, Villager villager) {
        player.setItemInHand(HAND, new ItemStack(Writ.STITCHED_DOLL.get()));
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, HAND, villager));
        return player.getMainHandItem();
    }

    private static <T extends LivingEntity> T replacement(LivingEntity old, Class<T> type) {
        return old.level().getEntitiesOfClass(type, old.getBoundingBox().inflate(1), e -> e.isAlive() && e != old).get(0);
    }

    private static ZombieVillager infect(GameTestHelper h, Villager villager) {
        var level = h.getLevel();
        var difficulty = level.getDifficulty();
        try {
            level.getServer().setDifficulty(Difficulty.HARD, true);
            h.spawn(EntityType.ZOMBIE, POS.east()).killedEntity(level, villager);
            return replacement(villager, ZombieVillager.class);
        } finally {
            level.getServer().setDifficulty(difficulty, true);
        }
    }

    private static Villager cure(ZombieVillager zombie) {
        var tag = zombie.saveWithoutId(new CompoundTag());
        tag.putInt("ConversionTime", 1);
        zombie.load(tag);
        zombie.tick();
        return replacement(zombie, Villager.class);
    }

    @GameTest(template = "empty", batch = "writ_infection")
    public static void contractsAndDollsSurviveRepeatedCures(GameTestHelper h) {
        var level = h.getLevel();
        var v = h.spawn(EntityType.VILLAGER, POS);
        v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.FARMER));
        v.setVillagerXp(1);
        var player = h.makeMockSurvivalPlayer();
        int initial = v.getOffers().size();
        var normal = new ItemStack(Writ.NORMAL.get(), 9);
        normal.getOrCreateTag().putString("preset_id", "writ:example");
        player.setItemInHand(HAND, normal);
        for (int i = 0; i < 9; i++) player.interactOn(v, HAND);
        var chaos = new ItemStack(Writ.CHAOS.get(), 3);
        player.setItemInHand(HAND, chaos);
        for (int i = 0; i < 3; i++) player.interactOn(v, HAND);
        h.assertTrue(normal.getCount() == 1 && chaos.getCount() == 1 && v.getOffers().size() == initial + 10, "quota setup");
        var owner = owner(h);
        var doll = bind(owner, v);
        var stored = doll.copy();
        UUID id = v.getUUID();
        h.assertTrue(id.equals(StitchedDollItem.target(doll)), "binding setup");
        v.getPersistentData().putString("othermod", "private");
        ContractExemption.apply(owner, v, OptionalInt.empty());
        var zombie = infect(h, v);
        h.assertTrue(ContractExemption.isActive(zombie) && !zombie.getPersistentData().contains("othermod"), "foreign data or exemption");
        var controller = new DollFollowing();
        h.assertFalse(controller.direct(owner, HAND, doll), "a zombie cannot follow");
        var saved = zombie.saveWithoutId(new CompoundTag());
        zombie.discard();
        var loaded = EntityType.ZOMBIE_VILLAGER.create(level);
        loaded.load(saved);
        h.assertTrue(level.addFreshEntity(loaded), "zombie reload");
        var cured = cure(loaded);
        h.assertTrue(ContractExemption.isActive(cured) && !controller.direct(owner, HAND, doll), "permanent protection");
        h.assertTrue(ContractExemption.remove(owner(h), cured) == ContractExemption.Result.NOT_OWNER
                && ContractExemption.remove(owner, cured) == ContractExemption.Result.REMOVED, "owner changed");
        h.assertTrue(controller.direct(owner, HAND, doll) && ItemStack.matches(stored, doll), "original doll failed after cure");
        h.assertTrue(id.equals(StitchedDollItem.target(bind(owner, cured))), "second doll bound to temporary UUID");
        var again = cure(infect(h, cured));
        var counts = again.getPersistentData().getCompound(Writ.ID);
        h.assertTrue(counts.getInt("normalAppliedCount") == 8 && counts.getInt("chaosAppliedCount") == 2, "lost counters");
        player.interactOn(again, HAND);
        player.setItemInHand(HAND, normal);
        player.interactOn(again, HAND);
        h.assertTrue(chaos.getCount() == 1 && normal.getCount() == 1 && again.getOffers().size() == initial + 10, "quota reset");
        var state = again.saveWithoutId(new CompoundTag());
        again.discard();
        h.assertTrue(Conversions.resolve(level, id) == null, "stale alias");
        var restored = EntityType.VILLAGER.create(level);
        restored.load(state);
        h.assertTrue(level.addFreshEntity(restored) && Conversions.resolve(level, id) == restored, "alias lost on reload");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "writ_doll_visibility")
    @SuppressWarnings("unchecked")
    public static void curedVillagerResumesTrackingWithoutRebinding(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var original = h.spawn(EntityType.VILLAGER, POS);
        var owner = owner(h);
        var doll = bind(owner, original);
        var id = original.getUUID();
        var cured = cure(infect(h, original));
        var controller = new DollFollowing();
        h.assertTrue(!id.equals(cured.getUUID()) && controller.direct(owner, HAND, doll), "initial cure");

        // Exercise the real visibility callbacks, including an unload while already hidden.
        var field = ServerLevel.class.getDeclaredField("entityManager");
        field.setAccessible(true);
        var manager = (PersistentEntitySectionManager<Entity>) field.get(level);
        var visibility = PersistentEntitySectionManager.class.getDeclaredField("chunkVisibility");
        visibility.setAccessible(true);
        var chunk = cured.chunkPosition();
        var previous = ((Map<Long, Visibility>) visibility.get(manager)).get(chunk.toLong());
        try {
            manager.updateChunkStatus(chunk, Visibility.TRACKED);
            h.assertTrue(Conversions.resolve(level, id) == cured, "lost when ticking stopped");
            manager.updateChunkStatus(chunk, Visibility.HIDDEN);
            h.assertTrue(!cured.isRemoved() && Conversions.resolve(level, id) == null
                    && !controller.direct(owner, HAND, doll), "hidden villager still reachable");
            manager.updateChunkStatus(chunk, Visibility.TRACKED);
            h.assertTrue(Conversions.resolve(level, id) == cured && controller.direct(owner, HAND, doll),
                    "same villager lost binding on resumed tracking");

            var state = cured.saveWithoutId(new CompoundTag());
            manager.updateChunkStatus(chunk, Visibility.HIDDEN);
            var unload = PersistentEntitySectionManager.class.getDeclaredMethod("unloadEntity", EntityAccess.class);
            unload.setAccessible(true);
            unload.invoke(manager, cured);
            manager.updateChunkStatus(chunk, previous);
            h.assertTrue(cured.isRemoved() && Conversions.resolve(level, id) == null, "resolved unloaded villager");
            var restored = EntityType.VILLAGER.create(level);
            restored.load(state);
            h.assertTrue(level.addFreshEntity(restored) && Conversions.resolve(level, id) == restored
                    && controller.direct(owner, HAND, doll), "binding lost on reload");
        } finally {
            manager.updateChunkStatus(chunk, previous);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "writ_expiry")
    public static void expiryContinuesDuringInfection(GameTestHelper h) {
        var v = h.spawn(EntityType.VILLAGER, POS);
        ContractExemption.apply(owner(h), v, OptionalInt.of(2));
        var protection = v.getPersistentData().getCompound(ContractExemption.ID).copy();
        var zombie = infect(h, v);
        zombie.setInvulnerable(true);
        h.assertTrue(protection.equals(zombie.getPersistentData().get(ContractExemption.ID)), "deadline changed");
        h.runAfterDelay(4, () -> {
            h.assertFalse(ContractExemption.isActive(zombie), "deadline paused");
            h.assertFalse(ContractExemption.isActive(cure(zombie)), "expired exemption renewed");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "writ_lightning")
    public static void lightningRetainsIdentityOnly(GameTestHelper h) {
        var v = h.spawn(EntityType.VILLAGER, POS);
        var player = owner(h);
        var doll = bind(player, v);
        v.getPersistentData().put(Writ.ID, new CompoundTag());
        ContractExemption.apply(player, v, OptionalInt.empty());
        v.thunderHit(h.getLevel(), EntityType.LIGHTNING_BOLT.create(h.getLevel()));
        var witch = replacement(v, Witch.class);
        h.assertTrue(ContractExemption.isActive(witch) && Conversions.identity(witch).equals(StitchedDollItem.target(doll))
                && !witch.getPersistentData().contains(Writ.ID), "witch state");
        ContractExemption.remove(player, witch);
        h.assertFalse(new DollFollowing().direct(player, HAND, doll), "witch followed a doll");
        // Simulate a mod converting the witch back to a villager and reporting the replacement to Forge.
        var restored = witch.convertTo(EntityType.VILLAGER, false);
        net.minecraftforge.event.ForgeEventFactory.onLivingConvert(witch, restored);
        h.assertTrue(new DollFollowing().direct(player, HAND, doll), "binding lost across non-villager form");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "writ_split")
    public static void splitDoesNotShareExemption(GameTestHelper h) {
        var slime = h.spawn(EntityType.SLIME, POS);
        slime.setSize(4, true);
        ContractExemption.apply(owner(h), slime, OptionalInt.empty());
        h.assertTrue(ContractExemption.isActive(slime), "slime not protected");
        slime.setHealth(0);
        slime.remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        var children = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Slime.class,
                slime.getBoundingBox().inflate(2), child -> child != slime && child.isAlive());
        h.assertTrue(children.size() >= 2 && children.stream().noneMatch(ContractExemption::isActive), "split inherited exemption");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void freezingRetainsExemption(GameTestHelper h) {
        var skeleton = h.spawn(EntityType.SKELETON, POS);
        ContractExemption.apply(owner(h), skeleton, OptionalInt.empty());
        var tag = skeleton.saveWithoutId(new CompoundTag());
        tag.putInt("StrayConversionTime", 0);
        skeleton.load(tag);
        skeleton.setIsInPowderSnow(true);
        skeleton.tick();
        h.assertTrue(ContractExemption.isActive(replacement(skeleton, Stray.class)), "freezing");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void metamorphosisRetainsExemption(GameTestHelper h) {
        var tadpole = h.spawn(EntityType.TADPOLE, POS);
        ContractExemption.apply(owner(h), tadpole, OptionalInt.of(40));
        var tag = tadpole.saveWithoutId(new CompoundTag());
        tag.putInt("Age", Tadpole.ticksToBeFrog - 1);
        tadpole.load(tag);
        tadpole.aiStep();
        h.assertTrue(ContractExemption.isActive(replacement(tadpole, Frog.class)), "metamorphosis");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void shearingRetainsExemptionButBreedingDoesNot(GameTestHelper h) {
        var mooshroom = h.spawn(EntityType.MOOSHROOM, POS);
        ContractExemption.apply(owner(h), mooshroom, OptionalInt.empty());
        mooshroom.shear(SoundSource.NEUTRAL);
        var cow = replacement(mooshroom, Cow.class);
        h.assertTrue(ContractExemption.isActive(cow), "shearing");
        h.assertFalse(ContractExemption.isActive(cow.getBreedOffspring(h.getLevel(), cow)), "offspring inherited exemption");
        h.succeed();
    }
}
