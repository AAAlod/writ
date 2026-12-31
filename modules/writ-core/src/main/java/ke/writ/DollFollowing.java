package ke.writ;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

final class DollFollowing {
    private static final int CHECK_INTERVAL = 5;
    private static final int RETRY_INTERVAL = 20;
    private static final int DESTINATION_TIMEOUT = 600;
    private static final int GLOW_TICKS = 8;
    private static final double FOLLOW_DISTANCE_SQR = 9.0;
    private static final float SPEED = 1.0F;

    private final Map<ServerLevel, LevelState> levels = new HashMap<>();

    boolean direct(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        ServerLevel level = player.serverLevel();
        UUID id = StitchedDollItem.target(stack);
        if (target(level, player, id) == null) return false;

        LevelState state = levels.computeIfAbsent(level, ignored -> new LevelState());
        long now = level.getGameTime();
        BlockPos pos = player.blockPosition();
        for (Destination order : state.destinations.values()) {
            if (order.player() != player && order.id().equals(id) && validDestination(level, order, now)) return false;
        }

        Destination previous = state.destinations.get(player.getUUID());
        if (previous != null && previous.player() == player && previous.hand() == hand
                && previous.stack() == stack && previous.id().equals(id) && previous.pos().equals(pos)
                && now < previous.expires()) return true;

        state.destinations.put(player.getUUID(), new Destination(player, hand, stack, id, pos, now + DESTINATION_TIMEOUT));
        level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, false,
                pos.getX() + 0.5, pos.getY() + 0.15, pos.getZ() + 0.5, 6, 0.25, 0.05, 0.25, 0.0);
        return true;
    }

    @SubscribeEvent
    public void tick(TickEvent.LevelTickEvent event) {
        if (!(event.level instanceof ServerLevel level)) return;
        if (event.phase == TickEvent.Phase.START) {
            isolatePathFailure(level);
        } else {
            restorePathFailure(level);
            if (level.getGameTime() % CHECK_INTERVAL == 0) update(level, level.players());
        }
    }

    void isolatePathFailure(ServerLevel level) {
        LevelState state = levels.get(level);
        if (state == null) return;
        for (Follow follow : state.following.values()) {
            if (follow.move == null || follow.villager.isRemoved()) continue;
            var brain = follow.villager.getBrain();
            if (brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null) != follow.move) continue;
            // Vanilla records reachability against one shared timestamp. Keep the native timestamp
            // out of Brain while it is processing a route owned by the doll.
            follow.nativeFailure = brain.getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
            brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        }
    }

    void restorePathFailure(ServerLevel level) {
        LevelState state = levels.get(level);
        if (state != null) state.following.values().forEach(DollFollowing::restorePathFailure);
    }

    private static void restorePathFailure(Follow follow) {
        if (follow.nativeFailure == null) return;
        follow.villager.getBrain().setMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, follow.nativeFailure);
        follow.nativeFailure = null;
    }

    @SubscribeEvent
    public void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            LevelState state = levels.remove(level);
            if (state != null) state.following.values().forEach(DollFollowing::releaseMovement);
        }
    }

    void update(ServerLevel level, List<ServerPlayer> players) {
        LevelState state = levels.computeIfAbsent(level, ignored -> new LevelState());
        long now = level.getGameTime();
        Map<UUID, Candidate> choices = new HashMap<>();
        state.directRetryAt.values().removeIf(retryAt -> retryAt <= now);
        state.destinations.entrySet().removeIf(entry -> !players.contains(entry.getValue().player()));
        for (ServerPlayer player : players) {
            Destination destination = state.destinations.get(player.getUUID());
            Villager villager = destination == null ? null : target(level, player, destination.id());
            if (destination != null && (destination.player() != player
                    || !validDestination(level, destination, villager, now))) {
                state.destinations.remove(player.getUUID());
                destination = null;
                villager = null;
            }
            if (villager == null) villager = heldTarget(level, player, InteractionHand.MAIN_HAND);
            if (villager == null) villager = heldTarget(level, player, InteractionHand.OFF_HAND);
            if (villager == null || busy(villager)) continue;

            Follow current = state.following.get(villager.getUUID());
            choices.merge(villager.getUUID(), new Candidate(villager, player, destination),
                    (first, second) -> preferred(current, first, second));
        }

        state.following.entrySet().removeIf(entry -> {
            Follow follow = entry.getValue();
            Candidate next = choices.get(entry.getKey());
            if (next != null && next.player() == follow.player && next.villager() == follow.villager) return false;
            releaseMovement(follow);
            return true;
        });
        choices.forEach((id, candidate) -> {
            Follow follow = state.following.computeIfAbsent(id,
                    ignored -> new Follow(candidate.villager(), candidate.player()));
            if (follow.destination != candidate.destination()) {
                releaseMovement(follow);
                follow.destination = candidate.destination();
                follow.retryAt = 0;
            }
            if (follow.destination == null && follow.villager.distanceToSqr(follow.player) <= FOLLOW_DISTANCE_SQR) {
                releaseMovement(follow);
                follow.retryAt = 0;
                return;
            }
            if (!move(follow, state, now)) {
                state.destinations.remove(follow.player.getUUID(), follow.destination);
                follow.destination = null;
            }
        });
        if (state.following.isEmpty() && state.destinations.isEmpty() && state.directRetryAt.isEmpty()) levels.remove(level);
    }

    private static boolean validDestination(ServerLevel level, Destination destination, long now) {
        return validDestination(level, destination, target(level, destination.player(), destination.id()), now);
    }

    private static boolean validDestination(ServerLevel level, Destination destination, Villager villager, long now) {
        return villager != null && destination.player().getItemInHand(destination.hand()) == destination.stack()
                && destination.id().equals(StitchedDollItem.target(destination.stack()))
                && now < destination.expires() && level.hasChunkAt(destination.pos())
                && !villager.blockPosition().equals(destination.pos());
    }

    private static boolean move(Follow follow, LevelState state, long now) {
        Villager villager = follow.villager;
        var brain = villager.getBrain();
        WalkTarget current = brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null);
        if (follow.move != null && current == follow.move) {
            showOutline(follow);
            return true;
        }
        follow.move = null;
        if (now < follow.retryAt) return true;
        // GroundPathNavigation cannot start a new route while a villager is temporarily airborne.
        if (!villager.onGround() && !villager.isInWaterOrBubble()) return true;

        if (follow.destination == null) {
            // The outer check releases movement at 3 blocks; the Brain uses block Manhattan distance.
            follow.move = new WalkTarget(follow.player, SPEED, 1);
        } else {
            UUID id = villager.getUUID();
            if (now < state.directRetryAt.getOrDefault(id, 0L)) return true;
            state.directRetryAt.put(id, now + RETRY_INTERVAL);
            BlockPos pos = follow.destination.pos();
            var path = villager.getNavigation().createPath(pos, 0);
            if (path == null || !path.canReach() || !path.getTarget().equals(pos)) {
                follow.player.displayClientMessage(Component.translatable("writ.message.doll_destination_unreachable"), true);
                return false;
            }
            follow.move = new WalkTarget(pos, SPEED, 0);
        }
        brain.setMemory(MemoryModuleType.WALK_TARGET, follow.move);
        follow.retryAt = now + RETRY_INTERVAL;
        showOutline(follow);
        return true;
    }

    private static Candidate preferred(Follow current, Candidate first, Candidate second) {
        if ((first.destination() == null) != (second.destination() == null)) {
            return first.destination() != null ? first : second;
        }
        if (current != null) {
            if (first.player() == current.player) return first;
            if (second.player() == current.player) return second;
        }
        return first.player().getUUID().compareTo(second.player().getUUID()) <= 0 ? first : second;
    }

    private static Villager heldTarget(ServerLevel level, ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        return stack.is(Writ.STITCHED_DOLL.get()) ? target(level, player, StitchedDollItem.target(stack)) : null;
    }

    private static Villager target(ServerLevel level, ServerPlayer player, UUID id) {
        if (id == null || !player.isAlive() || player.isSpectator() || player.hasDisconnected()
                || player.serverLevel() != level) return null;
        Villager villager = Conversions.resolve(level, id);
        if (villager == null) return null;
        double range = Writ.dollMaxFollowDistance();
        if (villager.getType() != EntityType.VILLAGER || !villager.isAlive() || villager.isBaby() || villager.isNoAi()
                || villager.distanceToSqr(player) > range * range || ContractExemption.isActive(villager)) return null;
        return villager;
    }

    private static boolean busy(Villager villager) {
        var brain = villager.getBrain();
        return villager.isTrading() || villager.isPassenger() || villager.isSleeping()
                || brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID);
    }

    private static void showOutline(Follow follow) {
        Villager villager = follow.villager;
        if (villager.hasGlowingTag()) return;
        var existing = villager.getEffect(MobEffects.GLOWING);
        if (existing != null && (existing != follow.glow || existing.getDuration() > CHECK_INTERVAL
                || existing.getAmplifier() != 0 || existing.isAmbient() || existing.isVisible() || existing.showIcon())) return;

        villager.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_TICKS, 0, false, false, false));
        follow.glow = villager.getEffect(MobEffects.GLOWING);
    }

    private static void releaseMovement(Follow follow) {
        restorePathFailure(follow);
        if (follow.move == null || follow.villager.isRemoved()) return;
        var brain = follow.villager.getBrain();
        if (brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null) == follow.move) {
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            follow.villager.getNavigation().stop();
        }
        follow.move = null;
    }

    private static final class LevelState {
        final Map<UUID, Destination> destinations = new HashMap<>();
        final Map<UUID, Follow> following = new HashMap<>();
        final Map<UUID, Long> directRetryAt = new HashMap<>();
    }

    private record Destination(ServerPlayer player, InteractionHand hand, ItemStack stack, UUID id, BlockPos pos,
                               long expires) {}
    private record Candidate(Villager villager, ServerPlayer player, Destination destination) {}

    private static final class Follow {
        final Villager villager;
        final ServerPlayer player;
        Destination destination;
        WalkTarget move;
        MobEffectInstance glow;
        Optional<Long> nativeFailure;
        long retryAt;

        Follow(Villager villager, ServerPlayer player) {
            this.villager = villager;
            this.player = player;
        }
    }
}
