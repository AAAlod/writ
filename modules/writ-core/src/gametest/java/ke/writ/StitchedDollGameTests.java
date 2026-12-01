package ke.writ;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class StitchedDollGameTests {
    private static ServerPlayer player(GameTestHelper h, String name) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.setShiftKeyDown(true);
        return player;
    }

    private static Villager villager(GameTestHelper h, int x, int z) {
        return h.spawn(EntityType.VILLAGER, new BlockPos(x, 2, z));
    }

    private static boolean interact(ServerPlayer player, InteractionHand hand, Villager villager) {
        return MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, hand, villager));
    }

    private static ItemStack bind(ServerPlayer player, InteractionHand hand, Villager villager) {
        player.setItemInHand(hand, new ItemStack(Writ.STITCHED_DOLL.get()));
        interact(player, hand, villager);
        return player.getItemInHand(hand);
    }

    @GameTest(template = "empty")
    public static void dollBindingIsSingleItemAndPersists(GameTestHelper h) {
        var player = player(h, "doll-binding");
        var target = villager(h, 1, 1);
        var other = villager(h, 2, 1);
        var empty = new ItemStack(Writ.STITCHED_DOLL.get(), 6);
        player.setItemInHand(InteractionHand.OFF_HAND, empty);
        h.assertTrue(empty.getMaxStackSize() == 64 && StitchedDollItem.appearance(empty) == 0, "wrong empty state");

        player.setShiftKeyDown(false);
        h.assertFalse(interact(player, InteractionHand.OFF_HAND, target), "normal interaction was consumed");
        player.setShiftKeyDown(true);
        var canceled = new PlayerInteractEvent.EntityInteract(player, InteractionHand.OFF_HAND, target);
        canceled.setCanceled(true);
        MinecraftForge.EVENT_BUS.post(canceled);
        h.assertTrue(empty.getCount() == 6 && empty.getTag() == null, "canceled interaction mutated the stack");

        h.assertTrue(interact(player, InteractionHand.OFF_HAND, target), "binding did not consume the interaction");
        ItemStack bound = player.getInventory().getItem(0);
        h.assertTrue(empty.getCount() == 5 && bound.getCount() == 1 && bound.getMaxStackSize() == 1,
                "binding did not split exactly one item");
        h.assertTrue(target.getUUID().equals(StitchedDollItem.target(bound)), "binding targeted the wrong UUID");
        int appearance = StitchedDollItem.appearance(bound);
        h.assertTrue(appearance >= 1 && appearance <= 63, "invalid bound appearance");
        ItemStack restored = ItemStack.of(bound.save(new CompoundTag()));
        h.assertTrue(target.getUUID().equals(StitchedDollItem.target(restored))
                && StitchedDollItem.appearance(restored) == appearance, "binding changed on reload");
        h.assertTrue(player.getInventory().add(restored) && bound.getCount() == 1
                && player.getInventory().getItem(1).getCount() == 1, "identical bound dolls merged");

        player.setItemInHand(InteractionHand.OFF_HAND, bound.copy());
        interact(player, InteractionHand.OFF_HAND, other);
        h.assertTrue(target.getUUID().equals(StitchedDollItem.target(player.getOffhandItem())), "existing binding was overwritten");
        var malformed = new ItemStack(Writ.STITCHED_DOLL.get());
        malformed.getOrCreateTag().putString(StitchedDollItem.BINDING_TAG, "invalid");
        player.setItemInHand(InteractionHand.OFF_HAND, malformed);
        interact(player, InteractionHand.OFF_HAND, target);
        h.assertTrue(StitchedDollItem.target(malformed) == null && StitchedDollItem.appearance(malformed) == 0
                && malformed.getMaxStackSize() == 1, "malformed binding was made usable");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void dollInventoryAndBabyRules(GameTestHelper h) {
        var player = player(h, "doll-baby");
        var target = villager(h, 1, 1);
        var baby = villager(h, 2, 1);
        baby.setBaby(true);
        for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        }
        var empty = new ItemStack(Writ.STITCHED_DOLL.get(), 4);
        player.setItemInHand(InteractionHand.OFF_HAND, empty);
        interact(player, InteractionHand.OFF_HAND, target);
        h.assertTrue(empty.getCount() == 4 && empty.getTag() == null, "adult binding changed a stack with no free slot");

        interact(player, InteractionHand.OFF_HAND, baby);
        h.assertTrue(empty.getCount() == 3 && empty.getTag() == null, "baby did not take exactly one empty doll");
        player.getAbilities().instabuild = true;
        interact(player, InteractionHand.OFF_HAND, baby);
        h.assertTrue(empty.getCount() == 3, "baby consumed a creative-mode doll");
        player.getAbilities().instabuild = false;

        ContractExemption.apply(player, baby, OptionalInt.empty());
        ContractExemption.apply(player, target, OptionalInt.empty());
        interact(player, InteractionHand.OFF_HAND, baby);
        interact(player, InteractionHand.OFF_HAND, target);
        h.assertTrue(empty.getCount() == 3 && empty.getTag() == null, "exemption did not stop doll interaction");

        var other = villager(h, 1, 2);
        var bound = bind(player, InteractionHand.OFF_HAND, other);
        h.assertTrue(other.getUUID().equals(StitchedDollItem.target(bound)), "single doll did not bind in-place with full inventory");
        ContractExemption.remove(player, baby);
        interact(player, InteractionHand.OFF_HAND, baby);
        h.assertTrue(bound.getCount() == 1, "baby consumed a bound doll");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void dollKeepsWithinThreeBlocksAndTransfersControl(GameTestHelper h) {
        var target = villager(h, 1, 1);
        target.setOnGround(true);
        var first = player(h, "doll-first");
        var second = player(h, "doll-second");
        first.moveTo(target.getX() + 3.0, target.getY(), target.getZ());
        second.moveTo(target.getX(), target.getY(), target.getZ() + 4.0);
        var bound = bind(first, InteractionHand.MAIN_HAND, target);
        var brain = target.getBrain();
        brain.eraseMemory(MemoryModuleType.WALK_TARGET);

        var controller = new DollFollowing();
        controller.update(h.getLevel(), List.of(first));
        h.assertFalse(brain.hasMemoryValue(MemoryModuleType.WALK_TARGET) || target.hasEffect(MobEffects.GLOWING),
                "holding a doll at three blocks started unnecessary movement");
        first.moveTo(target.getX() + 4.0, target.getY(), target.getZ());
        controller.update(h.getLevel(), List.of(first));
        var firstMove = brain.getMemory(MemoryModuleType.WALK_TARGET).orElseThrow();
        h.assertTrue(firstMove.getTarget().currentPosition().equals(first.position()), "the held doll did not pull the villager closer");
        h.assertTrue(target.hasEffect(MobEffects.GLOWING), "correcting distance did not highlight the villager");
        second.setItemInHand(InteractionHand.OFF_HAND, bound.copy());
        controller.update(h.getLevel(), List.of(second, first));
        h.assertTrue(brain.getMemory(MemoryModuleType.WALK_TARGET).orElseThrow() == firstMove,
                "a second holder displaced the active holder");

        first.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        controller.update(h.getLevel(), List.of(first, second));
        var secondMove = brain.getMemory(MemoryModuleType.WALK_TARGET).orElseThrow();
        h.assertTrue(secondMove.getTarget().currentPosition().equals(second.position()), "the offhand recipient did not take over");
        ContractExemption.apply(second, target, OptionalInt.empty());
        controller.update(h.getLevel(), List.of(first, second));
        h.assertFalse(brain.hasMemoryValue(MemoryModuleType.WALK_TARGET), "active movement survived a new exemption");
        h.assertTrue(target.getUUID().equals(StitchedDollItem.target(bound)), "exemption erased the saved binding");

        ContractExemption.remove(second, target);
        controller.update(h.getLevel(), List.of(second));
        var vanillaMove = new WalkTarget(target.blockPosition().north(2), 0.5F, 1);
        brain.setMemory(MemoryModuleType.WALK_TARGET, vanillaMove);
        second.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        controller.update(h.getLevel(), List.of(second));
        h.assertTrue(brain.getMemory(MemoryModuleType.WALK_TARGET).orElseThrow() == vanillaMove,
                "release erased movement owned by a vanilla task");
        h.succeed();
    }

    @GameTest(template = "doll_walk_path", timeoutTicks = 100)
    public static void dollWalksWithinThreeBlocksOnARealPath(GameTestHelper h) {
        pathFloor(h);
        var target = villager(h, 1, 1);
        target.setOnGround(true);
        var player = player(h, "doll-walk");
        player.moveTo(target.getX() + 4.0, target.getY(), target.getZ());
        bind(player, InteractionHand.MAIN_HAND, target);
        var controller = new DollFollowing();
        for (int tick = 1; tick <= 95; tick += 5) {
            h.runAfterDelay(tick, () -> controller.update(h.getLevel(), List.of(player)));
        }
        h.succeedWhen(() -> h.assertTrue(target.distanceToSqr(player) <= 9.0,
                "villager has not entered the three-block radius on a flat path"));
    }

    @GameTest(template = "doll_walk_path", timeoutTicks = 140)
    public static void dollReachesTheFixedClickedBlock(GameTestHelper h) {
        pathFloor(h);
        var target = villager(h, 1, 1);
        target.setOnGround(true);
        var player = player(h, "doll-point");
        player.moveTo(target.getX() + 4.0, target.getY(), target.getZ());
        var doll = bind(player, InteractionHand.MAIN_HAND, target);
        var controller = new DollFollowing();
        controller.update(h.getLevel(), List.of(player));
        BlockPos clicked = player.blockPosition();
        h.assertTrue(controller.direct(player, InteractionHand.MAIN_HAND, doll), "valid villager rejected a destination");
        controller.update(h.getLevel(), List.of(player));
        var move = target.getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElseThrow();
        h.assertTrue(move.getCloseEnoughDist() == 0 && move.getTarget().currentBlockPosition().equals(clicked),
                "right click did not replace following with an exact block destination");

        player.moveTo(player.getX(), player.getY(), player.getZ() + 1.0);
        h.assertTrue(move.getTarget().currentBlockPosition().equals(clicked), "destination followed a moving player");
        for (int tick = 1; tick <= 115; tick += 5) {
            h.runAfterDelay(tick, () -> controller.update(h.getLevel(), List.of(player)));
        }
        h.succeedWhen(() -> h.assertTrue(target.blockPosition().equals(clicked), "villager has not entered the original clicked block"));
    }

    @GameTest(template = "doll_walk_path")
    public static void dollUseRejectsAnUnreachableExactBlock(GameTestHelper h) {
        pathFloor(h);
        var target = villager(h, 1, 1);
        target.setOnGround(true);
        var player = player(h, "doll-unreachable");
        player.moveTo(target.getX(), target.getY() + 2.0, target.getZ());
        var doll = bind(player, InteractionHand.MAIN_HAND, target);
        player.setShiftKeyDown(false);
        h.assertTrue(doll.getItem().use(h.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "ordinary right click did not start a destination");
        Writ.DOLL_FOLLOWING.update(h.getLevel(), List.of(player));
        h.assertFalse(target.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET) || target.hasEffect(MobEffects.GLOWING),
                "an unreachable exact block accepted a partial route");

        player.releaseUsingItem();
        player.moveTo(target.getX() + 4.0, target.getY(), target.getZ());
        doll.getItem().use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        Writ.DOLL_FOLLOWING.update(h.getLevel(), List.of(player));
        h.assertTrue(target.getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElseThrow().getTarget()
                .currentBlockPosition().equals(player.blockPosition()), "the true item-use entry did not set an exact destination");
        player.releaseUsingItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        Writ.DOLL_FOLLOWING.update(h.getLevel(), List.of(player));
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void dollUsesConfiguredRangeAndPreservesOtherGlow(GameTestHelper h) {
        var target = villager(h, 1, 1);
        target.setOnGround(true);
        var player = player(h, "doll-range");
        var doll = bind(player, InteractionHand.OFF_HAND, target);
        int range = Writ.dollMaxFollowDistance();
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
        var original = target.getEffect(MobEffects.GLOWING);
        var controller = new DollFollowing();
        player.moveTo(target.getX() + range + 1.0, target.getY(), target.getZ());
        h.assertFalse(controller.direct(player, InteractionHand.OFF_HAND, doll), "out-of-range villager accepted a click");
        controller.update(h.getLevel(), List.of(player));
        h.assertFalse(target.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET), "out-of-range villager followed");

        player.moveTo(target.getX() + range, target.getY(), target.getZ());
        h.assertTrue(controller.direct(player, InteractionHand.OFF_HAND, doll), "villager at the range limit rejected a click");
        // An exact path to the fake player may be unavailable; passive follow uses the holder instead.
        var passive = new DollFollowing();
        passive.update(h.getLevel(), List.of(player));
        h.assertTrue(target.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET), "villager at the range limit did not follow");
        player.moveTo(target.getX() + range + 1.0, target.getY(), target.getZ());
        passive.update(h.getLevel(), List.of(player));
        h.assertFalse(target.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET), "out-of-range movement survived");
        h.assertTrue(target.getEffect(MobEffects.GLOWING) == original && original.getDuration() == 200,
                "the doll overwrote or removed an external glowing effect");
        h.succeed();
    }

    private static void pathFloor(GameTestHelper h) {
        for (int x = 0; x < 6; x++) {
            for (int z = 0; z < 3; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        }
    }

    @GameTest(template = "empty")
    public static void dollLootUsesOnlyWitchAndMansionTables(GameTestHelper h) {
        var level = h.getLevel();
        var witch = h.spawn(EntityType.WITCH, new BlockPos(1, 2, 1));
        var entityParams = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, witch.position())
                .withParameter(LootContextParams.THIS_ENTITY, witch)
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
                .create(LootContextParamSets.ENTITY);
        var chestParams = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, witch.position())
                .create(LootContextParamSets.CHEST);
        assertLoot(h, "entities/witch", entityParams, 4096, true);
        assertLoot(h, "chests/woodland_mansion", chestParams, 64, true);
        assertLoot(h, "entities/zombie", entityParams, 64, false);
        assertLoot(h, "chests/simple_dungeon", chestParams, 64, false);
        h.succeed();
    }

    private static void assertLoot(GameTestHelper h, String path, LootParams params, int seeds, boolean expected) {
        var table = h.getLevel().getServer().getLootData().getLootTable(new ResourceLocation("minecraft", path));
        boolean found = false;
        for (long seed = 1; seed <= seeds; seed++) {
            var dolls = table.getRandomItems(params, seed * 1234567).stream().filter(s -> s.is(Writ.STITCHED_DOLL.get())).toList();
            h.assertTrue(dolls.size() <= 1 && dolls.stream().allMatch(s -> s.getCount() == 1 && s.getTag() == null),
                    "loot generated duplicate or bound dolls for " + path);
            found |= !dolls.isEmpty();
            if (expected && found) return;
        }
        h.assertTrue(found == expected, "incorrect doll loot presence for " + path);
    }
}
