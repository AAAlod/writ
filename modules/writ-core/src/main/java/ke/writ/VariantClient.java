package ke.writ;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

@Mod.EventBusSubscriber(modid = Writ.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VariantClient {
    private static UUID incoming;
    private static final List<VariantNet.Option> choices = new ArrayList<>();

    private static void receive(VariantNet.Options batch) {
        if (batch.offset() == 0) {
            incoming = batch.token();
            choices.clear();
        }
        if (!batch.token().equals(incoming) || batch.offset() != choices.size()) return;
        choices.addAll(batch.choices());
        if (choices.size() == batch.total()) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
                minecraft.setScreen(new WritSelectionScreen(batch.token(), List.copyOf(choices), batch.selected()));
            }
            choices.clear();
            incoming = null;
        }
    }

    private static void close(UUID token) {
        if (token.equals(incoming)) {
            incoming = null;
            choices.clear();
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof WritSelectionScreen screen && screen.matches(token)) {
            minecraft.setScreen(null);
            if (minecraft.player != null) minecraft.player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("writ.message.variant.stale"), true);
        }
    }

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            VariantBridge.install((player, hand, stack) -> {
                if (!miss()) return false;
                VariantNet.send(hand, stack);
                return true;
            });
            ItemProperties.register(Writ.STITCHED_DOLL.get(), new ResourceLocation(Writ.ID, "doll_appearance"),
                    (stack, level, entity, seed) -> StitchedDollItem.appearance(stack) / 64.0F);
            DollInput.clientUse = DollClient::use;
            VariantNet.installClient(VariantClient::receive, VariantClient::close);
            Texts.detailsHeld = net.minecraft.client.gui.screens.Screen::hasShiftDown;
            Texts.viewer = () -> Minecraft.getInstance().player;
        });
    }
    static boolean miss() {
        HitResult hit = Minecraft.getInstance().hitResult;
        return hit != null && hit.getType() == HitResult.Type.MISS;
    }

}
