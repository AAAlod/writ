package ke.writ;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class WritInventory {
    private WritInventory() { }

    /** Insert only what fits and leave any remainder in the supplied stack for the caller to drop. */
    static void insert(Inventory inventory, ItemStack remaining) {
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
    }
}
