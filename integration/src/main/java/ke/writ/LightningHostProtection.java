package ke.writ;

import ke.writ.crystal.item.LightningToolItem;
import ke.writ.crystal.lightning.LightningPrototype;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityStruckByLightningEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

final class LightningHostProtection {
    private LightningHostProtection() {}

    static void register() {
        MinecraftForge.EVENT_BUS.register(new LightningHostProtection());
    }

    @SubscribeEvent
    public void onToolInteraction(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !(event.getItemStack().getItem() instanceof LightningToolItem)
                || !(event.getTarget() instanceof LivingEntity target) || target instanceof ArmorStand
                || !ContractExemption.isActive(target)) {
            return;
        }
        player.displayClientMessage(Component.translatable("writ.effect.contract_exemption.already_protected"), true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public void onToolLightning(EntityStruckByLightningEvent event) {
        if (!event.getEntity().level().isClientSide()
                && event.getEntity() instanceof LivingEntity target
                && LightningPrototype.isToolLightning(event.getLightning())
                && ContractExemption.isActive(target)) {
            event.setCanceled(true);
        }
    }
}
