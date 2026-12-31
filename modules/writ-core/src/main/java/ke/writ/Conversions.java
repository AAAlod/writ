package ke.writ;

import com.google.common.collect.MapMaker;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingConversionEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Carry only Writ state across a known one-to-one replacement. Never match entities by proximity. */
public final class Conversions {
    private static final String IDENTITY = Writ.ID + ":doll_identity";
    // Hidden villagers can resume tracking without a join, or unload without another leave.
    // A weak value survives while the level owns the entity, without pinning unloaded villagers.
    private static final Map<ServerLevel, Map<UUID, Villager>> VILLAGERS = new HashMap<>();

    private Conversions() { }

    static UUID identity(Entity entity) {
        var data = entity.getPersistentData();
        return data.hasUUID(IDENTITY) ? data.getUUID(IDENTITY) : entity.getUUID();
    }

    static Villager resolve(ServerLevel level, UUID id) {
        Villager alias = VILLAGERS.getOrDefault(level, Map.of()).get(id);
        if (alias != null && !alias.isRemoved() && level.getEntity(alias.getUUID()) == alias && id.equals(identity(alias)))
            return alias;
        return level.getEntity(id) instanceof Villager villager && !villager.isRemoved() && id.equals(identity(villager))
                ? villager : null;
    }

    @SubscribeEvent
    public static void converted(LivingConversionEvent.Post event) {
        inherit(event.getOutcome(), event.getEntity());
    }

    // Also called by the three vanilla paths that Forge 47.4.10 does not report as conversion events.
    public static void inherit(Entity outcome, Entity original) {
        if (!(outcome instanceof LivingEntity) || !(original instanceof LivingEntity)
                || !(outcome.level() instanceof ServerLevel level) || original == outcome) return;
        var from = original.getPersistentData();
        var to = outcome.getPersistentData();
        if (from.contains(ContractExemption.ID))
            to.put(ContractExemption.ID, from.get(ContractExemption.ID).copy());

        boolean villager = original.getType() == EntityType.VILLAGER;
        boolean cured = original.getType() == EntityType.ZOMBIE_VILLAGER && outcome.getType() == EntityType.VILLAGER;
        if ((cured || villager && outcome.getType() == EntityType.ZOMBIE_VILLAGER) && from.contains(Writ.ID))
            to.put(Writ.ID, from.get(Writ.ID).copy());

        if (villager || from.hasUUID(IDENTITY)) {
            to.putUUID(IDENTITY, identity(original));
            // Some conversions fire Post after insertion, others before it.
            if (outcome.isAddedToWorld()) index(level, outcome);
        }
    }

    private static void index(ServerLevel level, Entity entity) {
        if (!(entity instanceof Villager villager) || entity.getType() != EntityType.VILLAGER) return;
        UUID id = identity(entity);
        if (!id.equals(entity.getUUID()))
            VILLAGERS.computeIfAbsent(level, ignored -> new MapMaker().weakValues().makeMap()).put(id, villager);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level) index(level, event.getEntity());
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (!entity.isRemoved() || entity.getType() != EntityType.VILLAGER
                || !(event.getLevel() instanceof ServerLevel level)) return;
        var aliases = VILLAGERS.get(level);
        if (aliases != null) aliases.remove(identity(entity), entity);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) VILLAGERS.remove(level);
    }
}
