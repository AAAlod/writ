package ke.writ;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = Writ.ID, value = Dist.CLIENT)
public final class DollClient {
    private static LocalPlayer pressedBy;

    static InteractionResult use(InteractionHand hand, UUID target) {
        Minecraft client = Minecraft.getInstance();
        var connection = client.getConnection();
        if (connection == null || !DollInput.supported(connection.getConnection())) return null;
        if (pressedBy == client.player) return InteractionResult.CONSUME;

        pressedBy = client.player;
        DollInput.send(hand, target);
        return InteractionResult.SUCCESS;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft client = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START
                && (client.player != pressedBy || !client.options.keyUse.isDown())) pressedBy = null;
    }

    @SubscribeEvent
    public static void releaseMouse(InputEvent.MouseButton.Post event) {
        if (event.getAction() == GLFW.GLFW_RELEASE && Minecraft.getInstance().options.keyUse.matchesMouse(event.getButton())) {
            pressedBy = null;
        }
    }

    @SubscribeEvent
    public static void releaseKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_RELEASE
                && Minecraft.getInstance().options.keyUse.matches(event.getKey(), event.getScanCode())) pressedBy = null;
    }
}
