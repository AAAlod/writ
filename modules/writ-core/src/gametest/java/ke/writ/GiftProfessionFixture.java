package ke.writ;

import com.google.common.collect.ImmutableSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/** GameTest-only profession with the same path as minecraft:farmer and no gift AI of its own. */
@Mod.EventBusSubscriber(modid = Writ.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GiftProfessionFixture {
    static final ResourceLocation ID = ResourceLocation.parse("writ:farmer");

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.VILLAGER_PROFESSIONS, ID, () ->
                new VillagerProfession("writ:farmer", poi -> false, poi -> false, ImmutableSet.of(), ImmutableSet.of(), null));
    }
}
