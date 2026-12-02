package ke.writ.crystal.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 阶段 05 雷击工具的公共基类：最大堆叠 1、只描述原型用法与反噬差异。 */
public abstract class LightningToolItem extends Item {

    protected LightningToolItem(Properties properties) {
        super(properties);
    }

    /** 晶石直接接触会反噬使用者；法杖免除这一下直接接触反噬。 */
    public abstract boolean causesDirectBacklash();

    public abstract String tooltipUsageKey();

    public abstract String tooltipNoteKey();

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(tooltipUsageKey()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(tooltipNoteKey()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
