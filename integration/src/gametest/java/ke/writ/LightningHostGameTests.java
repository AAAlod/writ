package ke.writ;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import ke.writ.crystal.CrystalToolsModule;
import ke.writ.crystal.cooldown.CooldownTracker;
import ke.writ.crystal.crafting.ChannelingBookIngredient;
import ke.writ.crystal.lightning.LightningMode;
import ke.writ.crystal.lightning.LightningModeSelector;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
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
        var directStaff = recipes.byKey(new ResourceLocation(Writ.ID, "lightning_staff_direct")).orElseThrow();
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        List<Recipe<?>> decoded;
        try {
            new ClientboundUpdateRecipesPacket(List.of(crystal, staff, directStaff)).write(buffer);
            decoded = new ClientboundUpdateRecipesPacket(buffer).getRecipes();
        } finally {
            buffer.release();
        }
        helper.assertTrue(decoded.size() == 3 && decoded.stream().allMatch(ShapelessRecipe.class::isInstance),
                "all three integrated recipes must sync as shapeless");
        var crystalRecipe = (ShapelessRecipe) decoded.get(0);
        var staffRecipe = (ShapelessRecipe) decoded.get(1);
        var directStaffRecipe = (ShapelessRecipe) decoded.get(2);
        var ingredient = crystalRecipe.getIngredients().stream()
                .filter(ChannelingBookIngredient.class::isInstance).findFirst().orElseThrow();
        helper.assertTrue(ingredient.getItems().length > 0
                        && Arrays.stream(ingredient.getItems()).allMatch(ingredient),
                "the synced ingredient should offer a display sample that it accepts");
        var player = helper.makeMockPlayer();
        var grid = new TransientCraftingContainer(new CraftingMenu(0, player.getInventory()), 3, 3);
        grid.setItem(1, new ItemStack(CrystalToolsModule.ENLIGHTENMENT_CRYSTAL.get()));
        grid.setItem(7, EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.CHANNELING, 3)));
        helper.assertTrue(crystalRecipe.matches(grid, level)
                        && crystalRecipe.assemble(grid, level.registryAccess()).is(CrystalToolsModule.LIGHTNING_CRYSTAL.get()),
                "an integrated recipe decoded from the network should accept a Channeling book");
        helper.assertFalse(directStaffRecipe.matches(grid, level), "the direct staff recipe needs a stick");
        grid.setItem(0, new ItemStack(Items.STICK));
        helper.assertTrue(directStaffRecipe.matches(grid, level),
                "the synced direct staff recipe should accept a stick, crystal and Channeling book in shuffled slots");
        var result = directStaffRecipe.assemble(grid, level.registryAccess());
        helper.assertTrue(result.is(CrystalToolsModule.LIGHTNING_STAFF.get()) && result.getCount() == 1,
                "the synced direct staff recipe must craft exactly one staff");
        grid.setItem(7, EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.MENDING, 1)));
        helper.assertFalse(directStaffRecipe.matches(grid, level), "a book without Channeling must not craft a staff");
        grid.setItem(0, ItemStack.EMPTY);
        helper.assertFalse(crystalRecipe.matches(grid, level), "a book without Channeling must not match");
        grid.setItem(1, new ItemStack(Items.STICK));
        grid.setItem(7, new ItemStack(CrystalToolsModule.LIGHTNING_CRYSTAL.get()));
        helper.assertTrue(staffRecipe.matches(grid, level)
                        && staffRecipe.assemble(grid, level.registryAccess()).is(CrystalToolsModule.LIGHTNING_STAFF.get()),
                "the integrated staff recipe must accept its crystal and stick");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void exemptionBlocksDirectLightningButAllowsEnlightenment(GameTestHelper helper) {
        var caster = new SigningGameTests.Recorder(helper, false);
        var trainer = CrystalHostGameTests.testPlayer(helper);
        var villager = protectedVillager(helper, caster, new BlockPos(3, 1, 2));
        standCaster(helper, caster, new BlockPos(2, 1, 2));
        standCaster(helper, trainer, new BlockPos(2, 1, 3));
        caster.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CrystalToolsModule.LIGHTNING_CRYSTAL.get()));
        trainer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CrystalToolsModule.ENLIGHTENMENT_CRYSTAL.get()));

        helper.assertTrue(caster.interactOn(villager, InteractionHand.MAIN_HAND).consumesAction(),
                "the host should consume a refused lightning click");
        helper.assertTrue(caster.messages.equals(List.of("writ.message.lightning_blocked_by_exemption")),
                "the action bar must explain why the tool strike was blocked");
        helper.assertTrue(villager.isAlive() && !villager.isOnFire() && !isCoolingDown(caster),
                "a refused precise strike must not touch the villager or start cooldown");
        trainer.interactOn(villager, InteractionHand.MAIN_HAND);
        helper.assertTrue(villager.getVillagerXp() == 1 && ContractExemption.isActive(villager),
                "the protected villager should still gain XP from enlightenment");
        helper.assertTrue(ContractExemption.remove(caster, villager) == ContractExemption.Result.REMOVED,
                "the owner should be able to remove protection");
        helper.runAfterDelay(1, () -> {
            caster.interactOn(villager, InteractionHand.MAIN_HAND);
            helper.assertTrue(villager.isRemoved() && isCoolingDown(caster),
                    "after removal the same tool should convert the villager and start cooldown");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void exemptionBlocksToolLightningSplashButAllowsNaturalLightning(GameTestHelper helper) {
        var caster = new SigningGameTests.Recorder(helper, false);
        standCaster(helper, caster, new BlockPos(2, 1, 2));
        var villager = protectedVillager(helper, caster, new BlockPos(4, 1, 2));
        var targetPos = new BlockPos(3, 1, 2);
        helper.setBlock(targetPos.below(), Blocks.STONE);
        var creeper = helper.spawn(EntityType.CREEPER, targetPos);
        creeper.setNoAi(true);
        caster.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CrystalToolsModule.LIGHTNING_STAFF.get()));
        LightningModeSelector.setMode(caster.getUUID(), LightningMode.REAL);
        try {
            caster.interactOn(villager, InteractionHand.MAIN_HAND);
            helper.assertTrue(caster.messages.equals(List.of("writ.message.lightning_blocked_by_exemption")),
                    "the action bar must explain why the tool strike was blocked");
            helper.assertFalse(isCoolingDown(caster), "a refused real strike must not start cooldown");
            caster.interactOn(creeper, InteractionHand.MAIN_HAND);
        } finally {
            LightningModeSelector.clear(caster.getUUID());
        }
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(creeper.isPowered() && isCoolingDown(caster),
                    "the real tool bolt should settle normally on the selected target");
            helper.assertTrue(villager.isAlive() && !villager.isOnFire() && ContractExemption.isActive(villager),
                    "a protected villager must be spared by a nearby tool bolt");
            var bolt = EntityType.LIGHTNING_BOLT.create(helper.getLevel());
            bolt.moveTo(villager.getX(), villager.getY() + 0.5D, villager.getZ());
            helper.assertTrue(helper.getLevel().addFreshEntity(bolt), "the vanilla bolt should spawn");
            helper.runAfterDelay(4, () -> {
                helper.assertTrue(villager.isRemoved(), "an unmarked vanilla bolt should still convert the villager");
                helper.succeed();
            });
        });
    }

    private static Villager protectedVillager(GameTestHelper helper, ServerPlayer owner, BlockPos pos) {
        helper.setBlock(pos.below(), Blocks.STONE);
        var villager = helper.spawn(EntityType.VILLAGER, pos);
        villager.setNoAi(true);
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
        helper.assertTrue(ContractExemption.apply(owner, villager, OptionalInt.empty()) == ContractExemption.Result.APPLIED,
                "the host must apply its real exemption state");
        return villager;
    }

    private static void standCaster(GameTestHelper helper, ServerPlayer caster, BlockPos pos) {
        var worldPos = helper.absolutePos(pos);
        caster.moveTo(worldPos.getX() + 0.5D, worldPos.getY(), worldPos.getZ() + 0.5D);
    }

    private static boolean isCoolingDown(ServerPlayer caster) {
        return CooldownTracker.isCoolingDown(caster.getUUID(), CooldownTracker.Action.LIGHTNING,
                caster.getServer().getTickCount());
    }
}
