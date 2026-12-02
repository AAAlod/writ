package ke.writ.crystal.item;

import ke.writ.crystal.config.CrystalToolsConfig;
import ke.writ.crystal.enlightenment.EnlightenmentFeedback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 点化晶石：可重复使用、最大堆叠 1 的村民培养工具。 */
public class EnlightenmentCrystalItem extends Item {

    public EnlightenmentCrystalItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("writ.crystal.enlightenment.tooltip.usage")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("writ.crystal.enlightenment.tooltip.cooldown",
                        EnlightenmentFeedback.configuredSeconds(CrystalToolsConfig.conversionCooldownTicks()),
                        EnlightenmentFeedback.configuredSeconds(CrystalToolsConfig.experienceCooldownTicks()))
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
