package ke.writ.crystal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ke.writ.crystal.CrystalToolsIds;
import ke.writ.crystal.CrystalToolsModule;
import ke.writ.crystal.enlightenment.EnlightenmentCooldownSync;
import ke.writ.crystal.enlightenment.EnlightenmentCooldownSync.Snapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

public final class EnlightenmentCooldownClient {
    private static final ModelResourceLocation CRYSTAL_MODEL = new ModelResourceLocation(
            new ResourceLocation(CrystalToolsIds.NAMESPACE, CrystalToolsIds.ENLIGHTENMENT_CRYSTAL_PATH), "inventory");
    private static final ResourceLocation GRAYSCALE_MODEL =
            new ResourceLocation(CrystalToolsIds.NAMESPACE, "item/enlightenment_crystal_cooldown");
    private static final int ITEM_ICON_SIZE = 16;
    private static final int MASK_COLOR = 0x7FFFFFFF;

    private static Snapshot cooldowns = Snapshot.EMPTY;

    private EnlightenmentCooldownClient() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(EnlightenmentCooldownClient::registerGrayscaleModel);
        bus.addListener(EnlightenmentCooldownClient::wrapCrystalModel);
        bus.addListener(EnlightenmentCooldownClient::registerDecorator);
        MinecraftForge.EVENT_BUS.addListener(EnlightenmentCooldownClient::onLogout);
        EnlightenmentCooldownSync.installClientReceiver((connection, snapshot) -> {
            var listener = Minecraft.getInstance().getConnection();
            if (listener != null && listener.getConnection() == connection) {
                cooldowns = snapshot;
            }
        });
    }

    private static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        cooldowns = Snapshot.EMPTY;
    }

    private static void registerGrayscaleModel(ModelEvent.RegisterAdditional event) {
        event.register(GRAYSCALE_MODEL);
    }

    private static void wrapCrystalModel(ModelEvent.ModifyBakingResult event) {
        BakedModel grayscale = event.getModels().get(GRAYSCALE_MODEL);
        if (grayscale != null) {
            event.getModels().computeIfPresent(CRYSTAL_MODEL, (id, normal) -> new CooldownModel(normal, grayscale));
        }
    }

    private static void registerDecorator(RegisterItemDecorationsEvent event) {
        event.register(CrystalToolsModule.ENLIGHTENMENT_CRYSTAL.get(),
                (graphics, font, stack, x, y) -> drawConversionMask(graphics, x, y));
    }

    private static boolean drawConversionMask(GuiGraphics graphics, int x, int y) {
        Minecraft minecraft = Minecraft.getInstance();
        var level = minecraft.level;
        if (level == null) {
            return false;
        }
        float remaining = cooldowns.conversionRemainingFraction(level.getGameTime(), minecraft.getFrameTime());
        if (remaining > 0) {
            // Match the vanilla cooldown overlay without marking the whole item as cooling down.
            int top = y + Mth.floor(ITEM_ICON_SIZE * (1.0F - remaining));
            int height = Mth.ceil(ITEM_ICON_SIZE * remaining);
            graphics.fill(RenderType.guiOverlay(), x, top, x + ITEM_ICON_SIZE, top + height, MASK_COLOR);
            return true;
        }
        return false;
    }

    private static final class CooldownModel extends BakedModelWrapper<BakedModel> {
        private final BakedModel grayscale;

        private CooldownModel(BakedModel normal, BakedModel grayscale) {
            super(normal);
            this.grayscale = grayscale;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            if (context == ItemDisplayContext.GUI) {
                var level = Minecraft.getInstance().level;
                if (level != null && cooldowns.experienceActive(level.getGameTime())) {
                    return grayscale.applyTransform(context, pose, leftHand);
                }
            }
            return originalModel.applyTransform(context, pose, leftHand);
        }
    }
}
