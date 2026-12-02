package ke.writ;

import java.lang.reflect.Field;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = Writ.ID, value = Dist.CLIENT)
public final class DollClient {
    private static final Field PREDICTION_HANDLER = ObfuscationReflectionHelper.findField(
            ClientLevel.class, "f_233599_");
    private static LocalPlayer pressedBy;

    static InteractionResult use(InteractionHand hand, UUID target) {
        Minecraft client = Minecraft.getInstance();
        var connection = client.getConnection();
        if (connection == null || client.level == null || !DollInput.supported(connection.getConnection())) {
            return InteractionResult.PASS;
        }
        if (pressedBy == client.player) return InteractionResult.CONSUME;

        var prediction = predictionHandler(client.level);
        if (!prediction.isPredicting()) return InteractionResult.PASS;
        pressedBy = client.player;
        DollInput.send(hand, target, prediction.currentSequence());
        return InteractionResult.SUCCESS;
    }

    private static BlockStatePredictionHandler predictionHandler(ClientLevel level) {
        try {
            return (BlockStatePredictionHandler) PREDICTION_HANDLER.get(level);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Cannot read the client item-use prediction", exception);
        }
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
