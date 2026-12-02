package ke.writ;

import io.netty.buffer.Unpooled;
import java.util.List;
import ke.writ.crystal.CrystalToolsModule;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Writ.ID)
@PrefixGameTestTemplate(false)
public final class LightningHostGameTests {
    @GameTest(template = "empty")
    public static void integratedLightningRecipesLoadAndSync(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = level.getRecipeManager();
        var crystal = recipes.byKey(new ResourceLocation(Writ.ID, "lightning_crystal")).orElseThrow();
        var staff = recipes.byKey(new ResourceLocation(Writ.ID, "lightning_staff")).orElseThrow();
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        List<Recipe<?>> decoded;
        try {
            new ClientboundUpdateRecipesPacket(List.of(crystal, staff)).write(buffer);
            decoded = new ClientboundUpdateRecipesPacket(buffer).getRecipes();
        } finally {
            buffer.release();
        }
        helper.assertTrue(decoded.size() == 2 && decoded.get(0) instanceof ShapelessRecipe
                && decoded.get(1) instanceof ShapelessRecipe, "both integrated recipes must sync as shapeless");
        var crystalRecipe = (ShapelessRecipe) decoded.get(0);
        var staffRecipe = (ShapelessRecipe) decoded.get(1);
        var player = helper.makeMockPlayer();
        var grid = new TransientCraftingContainer(new CraftingMenu(0, player.getInventory()), 3, 3);
        grid.setItem(1, new ItemStack(CrystalToolsModule.ENLIGHTENMENT_CRYSTAL.get()));
        grid.setItem(7, EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.CHANNELING, 3)));
        helper.assertTrue(crystalRecipe.matches(grid, level)
                        && crystalRecipe.assemble(grid, level.registryAccess()).is(CrystalToolsModule.LIGHTNING_CRYSTAL.get()),
                "an integrated recipe decoded from the network should accept a Channeling book");
        grid.setItem(7, EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.MENDING, 1)));
        helper.assertFalse(crystalRecipe.matches(grid, level), "a book without Channeling must not match");
        grid.setItem(1, new ItemStack(Items.STICK));
        grid.setItem(7, new ItemStack(CrystalToolsModule.LIGHTNING_CRYSTAL.get()));
        helper.assertTrue(staffRecipe.matches(grid, level)
                        && staffRecipe.assemble(grid, level.registryAccess()).is(CrystalToolsModule.LIGHTNING_STAFF.get()),
                "the integrated staff recipe must accept its crystal and stick");
        helper.succeed();
    }
}
