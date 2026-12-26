package ke.writ;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import static ke.writ.AdminCommands.*;
import static ke.writ.CommandReport.*;
import static net.minecraft.commands.Commands.*;
import static net.minecraft.ChatFormatting.*;

final class GiveCommand {
    static LiteralArgumentBuilder<CommandSourceStack> tree() {
        var preset = quantity(idArgument("preset"), false);
        preset.then(quantity(idArgument("variant"), true));
        preset.then(literal("variant").then(quantity(idArgument("variant"), true)));
        return literal("give").requires(src -> src.hasPermission(2))
                .then(argument("targets", EntityArgument.players()).then(preset));
    }

    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T quantity(T node, boolean selected) {
        return node.executes(c -> give(c, selected, 1)).then(literal("count")
                .then(argument("amount", IntegerArgumentType.integer(1, 64))
                        .executes(c -> give(c, selected, IntegerArgumentType.getInteger(c, "amount")))));
    }

    static ItemStack create(Presets.Snapshot snapshot, ResourceLocation key, String choice) {
        if (!snapshot.canDistribute(key)) return ItemStack.EMPTY;
        var p = snapshot.presets().get(key);
        var stack = Presets.INSTANCE.contractFor(snapshot, key.toString());
        if (!choice.equals("default") && !Presets.selectVariant(snapshot, p, stack, choice)) return ItemStack.EMPTY;
        return stack;
    }

    private static int give(CommandContext<CommandSourceStack> c, boolean selected, int amount) throws CommandSyntaxException {
        var targets = EntityArgument.getPlayers(c, "targets");
        var key = id(c, "preset");
        var choice = selected ? raw(c, "variant_id") : "default";
        var snapshot = Presets.INSTANCE.currentSnapshot();
        var template = create(snapshot, key, choice);
        var source = c.getSource();
        if (template.isEmpty()) {
            String reason = snapshot.selectionFailure(key);
            Component why = reason != null ? Component.translatable("writ.message." + reason)
                    : snapshot.canDistribute(key) ? tr("bad_choice", choice, "variant <id>") : tr("soft");
            source.sendFailure(line(link("preset", key), why));
            return 0;
        }
        String actual = template.getTag().contains("selected_variant") ? VariantRules.selected(template.getTag()) : "default";
        int complete = 0, inserted = 0, dropped = 0;
        for (var player : targets) {
            try {
                var delivery = deliver(player, template, amount);
                inserted += delivery.inserted();
                dropped += delivery.dropped();
                if (delivery.inserted() + delivery.dropped() == amount) complete++;
                else source.sendFailure(tr("partial", player.getScoreboardName(), delivery.inserted() + delivery.dropped(), amount));
            } catch (RuntimeException e) {
                Writ.LOG.error("Writ delivery failed for {}", player.getUUID(), e);
                source.sendFailure(tr("failed", player.getScoreboardName()));
            }
        }
        var summary = tr("given", template.getHoverName(), copy(actual), amount, complete, targets.size() - complete,
                inserted, dropped).withStyle(complete == targets.size() ? GREEN : GOLD);
        source.sendSuccess(() -> summary, false);
        return complete;
    }

    record Delivery(int inserted, int dropped) { }

    static Delivery deliver(ServerPlayer player, ItemStack template, int count) {
        if (player.isRemoved()) return new Delivery(0, 0);
        var inventory = player.getInventory();
        var remaining = template.copyWithCount(count);
        // Inventory.add clears unplaced items for creative players. Only submit known free space.
        while (!remaining.isEmpty()) {
            int slot = inventory.getSlotWithRemainingSpace(remaining);
            if (slot < 0) slot = inventory.getFreeSlot();
            if (slot < 0) break;
            int space = Math.min(remaining.getMaxStackSize(), inventory.getMaxStackSize()) - inventory.getItem(slot).getCount();
            if (space <= 0) break;
            var part = remaining.copyWithCount(Math.min(space, remaining.getCount()));
            int offered = part.getCount();
            if (!inventory.add(slot, part) || part.getCount() == offered) break;
            remaining.shrink(offered - part.getCount());
        }
        int inserted = count - remaining.getCount();
        if (inserted > 0) {
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
        }
        if (remaining.isEmpty()) return new Delivery(inserted, 0);
        var drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), remaining);
        drop.setDefaultPickUpDelay();
        BossDrops.glow(drop);
        boolean spawned = player.level().addFreshEntity(drop);
        return new Delivery(inserted, spawned ? count - inserted : 0);
    }
}
