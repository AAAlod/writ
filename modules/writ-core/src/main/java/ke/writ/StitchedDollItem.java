package ke.writ;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

final class StitchedDollItem extends Item {
    static final String BINDING_TAG = "writ_doll";
    static final int APPEARANCES = 63;
    private static final String TARGET = "target";
    private static final String APPEARANCE = "appearance";

    StitchedDollItem() {
        super(new Properties());
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return hasBinding(stack) ? 1 : super.getMaxStackSize(stack);
    }

    private static boolean hasBinding(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().contains(BINDING_TAG);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        UUID id = target(stack);
        if (id == null) {
            if (!hasBinding(stack)) lines.add(Component.translatable("writ.tooltip.doll_blank", Component.keybind("key.use")).withStyle(ChatFormatting.GRAY));
            return;
        }
        lines.add(Component.translatable("writ.tooltip.doll_bound").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("writ.tooltip.doll_direct", Component.keybind("key.use")).withStyle(ChatFormatting.GRAY));
        if (!Texts.detailsHeld.getAsBoolean()) {
            lines.add(Component.translatable("writ.tooltip.expand_hint").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        CompoundTag tag = stack.getTagElement(BINDING_TAG);
        ResourceLocation profession = ResourceLocation.tryParse(tag.getString("profession"));
        if (profession != null && tag.getInt("range") > 0) {
            Component name = tag.contains("name", Tag.TAG_STRING) ? Component.literal(tag.getString("name"))
                    : Component.translatable("entity.minecraft.villager");
            lines.add(Component.translatable("writ.tooltip.doll_snapshot", name, Texts.profession(profession)).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("writ.tooltip.doll_range", tag.getInt("range")).withStyle(ChatFormatting.GRAY));
        } else lines.add(Component.translatable("writ.tooltip.doll_legacy").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("writ.tooltip.doll_target", id.toString().substring(0, 8)).withStyle(ChatFormatting.DARK_GRAY));
    }

    static UUID target(ItemStack stack) {
        CompoundTag tag = stack.getTagElement(BINDING_TAG);
        return appearance(tag) != 0 ? tag.getUUID(TARGET) : null;
    }

    static int appearance(ItemStack stack) {
        return appearance(stack.getTagElement(BINDING_TAG));
    }

    private static int appearance(CompoundTag tag) {
        if (tag == null || !tag.hasUUID(TARGET) || !tag.contains(APPEARANCE, Tag.TAG_INT)) return 0;
        int index = tag.getInt(APPEARANCE);
        return index >= 1 && index <= APPEARANCES ? index : 0;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        UUID target = target(stack);
        if (target == null || player.isShiftKeyDown() || player.isSpectator()) {
            return InteractionResultHolder.pass(stack);
        }
        if (level.isClientSide) {
            return new InteractionResultHolder<>(DollInput.clientUse.apply(hand, target), stack);
        } else if (player instanceof ServerPlayer serverPlayer) {
            if (DollInput.takePress(serverPlayer, hand, target)) DollInput.direct(serverPlayer, hand);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    static void interact(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget().getType() != EntityType.VILLAGER || !event.getItemStack().is(Writ.STITCHED_DOLL.get())
                || !event.getEntity().isShiftKeyDown() || event.getEntity().isSpectator()) return;

        Villager villager = (Villager) event.getTarget();
        if (!villager.isAlive() || !event.getEntity().isAlive()) return;
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer player) use(player, event.getHand(), villager);
    }

    private static void use(ServerPlayer player, InteractionHand hand, Villager villager) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(Writ.STITCHED_DOLL.get()) || player.serverLevel() != villager.level()) return;
        if (ContractExemption.isActive(villager)) {
            player.displayClientMessage(Component.translatable("writ.message.contract_exempt"), true);
            return;
        }
        if (hasBinding(stack)) return;
        if (villager.isBaby()) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
                player.getInventory().setChanged();
            }
            villager.playSound(SoundEvents.VILLAGER_YES, 1.0F, villager.getVoicePitch());
            player.displayClientMessage(Component.translatable("writ.message.doll_taken"), true);
            return;
        }

        int slot = stack.getCount() > 1 ? player.getInventory().getFreeSlot() : -1;
        if (stack.getCount() > 1 && slot < 0) {
            player.displayClientMessage(Component.translatable("writ.message.doll_needs_slot"), true);
            return;
        }

        ItemStack bound = slot < 0 ? stack : stack.copyWithCount(1);
        CompoundTag tag = bound.getOrCreateTagElement(BINDING_TAG);
        tag.putUUID(TARGET, Conversions.identity(villager));
        tag.putInt(APPEARANCE, player.getRandom().nextInt(APPEARANCES) + 1);
        var profession = ForgeRegistries.VILLAGER_PROFESSIONS.getKey(villager.getVillagerData().getProfession());
        if (profession != null) tag.putString("profession", profession.toString());
        if (villager.hasCustomName()) tag.putString("name", villager.getCustomName().getString(128));
        tag.putInt("range", Writ.dollMaxFollowDistance());
        if (slot >= 0) {
            stack.shrink(1);
            player.getInventory().setItem(slot, bound);
        }
        player.getInventory().setChanged();
        player.displayClientMessage(Component.translatable("writ.message.doll_bound", villager.getName()), true);
        player.playNotifySound(SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.45F, 1.2F);
    }
}
