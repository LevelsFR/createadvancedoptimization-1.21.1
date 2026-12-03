package net.levelsfr.createadvancedoptimization.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.content.fluids.spout.SpoutBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.transport.BeltMovementHandler.TransportedEntityInfo;
import com.simibubi.create.content.kinetics.belt.transport.BeltFunnelInteractionHandler;
import com.simibubi.create.content.kinetics.belt.transport.BeltInventory;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.crafter.RecipeGridHandler;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.logistics.funnel.BeltFunnelBlock;
import com.simibubi.create.content.logistics.funnel.FunnelBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.InvManipulationBehaviour;
import com.simibubi.create.foundation.item.ItemHelper.ExtractionCountMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.createmod.catnip.math.Pointing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.simibubi.create.content.kinetics.belt.behaviour.BeltProcessingBehaviour.ProcessingResult.HOLD;
import static com.simibubi.create.content.kinetics.belt.behaviour.BeltProcessingBehaviour.ProcessingResult.PASS;
import static net.levelsfr.createadvancedoptimization.gametest.MachineFixtures.MACHINE;

@GameTestHolder("cao_parity")
@PrefixGameTestTemplate(false)
public final class NativeParityGameTests {

    @GameTest(template = "empty")
    public static void expectedReleaseActuallyLoaded(GameTestHelper helper) {
        verifyRelease(helper);
        helper.succeed();
    }

    static void verifyRelease(GameTestHelper helper) {
        String actual = ModList.get().getModContainerById("createadvancedoptimization")
            .map(container -> container.getModInfo().getVersion().toString()).orElse("none");
        String expected = System.getProperty("cao.validation.expectedVersion", "1.7");
        helper.assertTrue(actual.equals(expected), "Expected CAO " + expected + " but loaded " + actual);
        if (Boolean.getBoolean("cao.validation.dedicated")) {
            helper.assertTrue(helper.getLevel().getServer().isDedicatedServer(), "Expected a dedicated server");
        }
    }

    @GameTest(template = "empty")
    public static void movingBeltRetainsCountAndReverses(GameTestHelper helper) {
        var belt = MachineFixtures.belt(helper, MACHINE, 12);
        BeltInventory inventory = new BeltInventory(belt);
        TransportedItemStack item = new TransportedItemStack(new ItemStack(Items.STONE, 7));
        item.beltPosition = 2;
        inventory.addItem(item);
        belt.setSpeed(0);
        inventory.tick();
        helper.assertTrue(item.beltPosition == 2 && inventory.getTransportedItems().size() == 1, "Stopped belt lost its queued item");
        belt.setSpeed(64);
        inventory.tick();
        float moved = item.beltPosition;
        helper.assertTrue(moved != 2, "Moving belt failed to move the item");
        belt.setSpeed(-64);
        inventory.tick();
        helper.assertTrue(Math.abs(item.beltPosition - 2) < 0.0001F, "Reversal did not undo the first movement");
        helper.assertTrue(item.stack.getCount() == 7 && !item.locked, "Belt mutated the payload");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void beltStillRemovesStalePassengers(GameTestHelper helper) {
        var fixture = MachineFixtures.belt(helper, MACHINE, 8);
        // Supply a kinetic source for this direct controller tick so validation cannot zero the speed.
        var belt = new BeltBlockEntity(fixture.getType(), fixture.getBlockPos(), fixture.getBlockState()) {
            @Override
            public float getGeneratedSpeed() {
                return 64;
            }
        };
        belt.setLevel(helper.getLevel());
        belt.setController(belt.getBlockPos());
        belt.beltLength = 8;
        belt.setSpeed(64);
        var rider = EntityType.ARMOR_STAND.create(helper.getLevel());
        var info = new TransportedEntityInfo(belt.getBlockPos(), belt.getBlockState());
        for (int tick = 0; tick < 5; tick++) {
            info.tick();
        }
        belt.passengers = new HashMap<>();
        belt.passengers.put(rider, info);
        belt.tick();
        helper.assertTrue(belt.passengers.isEmpty(), "Belt skipped cleanup of a nonempty passenger map");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void blockingExactFunnelRejectsShortStackThenInsertsExactAmount(GameTestHelper helper) {
        var fixture = funnel(helper, true, false);
        TransportedItemStack small = transported(3);
        helper.assertTrue(BeltFunnelInteractionHandler.checkForFunnels(fixture.inventory, small, 0.8F), "Exact funnel failed to block");
        helper.assertTrue(small.beltPosition == 0.5F && small.stack.getCount() == 3 && fixture.targetCount() == 0,
            "Exact rejection moved or inserted the short stack");
        TransportedItemStack large = transported(7);
        helper.assertTrue(BeltFunnelInteractionHandler.checkForFunnels(fixture.inventory, large, 0.8F), "Exact funnel failed to stop at intake");
        helper.assertTrue(large.stack.getCount() == 2 && fixture.targetCount() == 5, "Exact insertion did not transfer precisely five");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void upToFunnelAcceptsShortStack(GameTestHelper helper) {
        var fixture = funnel(helper, true, true);
        var shortStack = transported(3);
        helper.assertTrue(BeltFunnelInteractionHandler.checkForFunnels(fixture.inventory, shortStack, 0.8F), "Expected a blocking funnel");
        helper.assertTrue(shortStack.stack.isEmpty() && fixture.targetCount() == 3, "UPTO should accept all three items");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lateralExactRejectionDoesNotBlockTravel(GameTestHelper helper) {
        var fixture = funnel(helper, false, false);
        var shortStack = transported(3);
        helper.assertTrue(!BeltFunnelInteractionHandler.checkForFunnels(fixture.inventory, shortStack, 0.8F), "Lateral rejection blocked travel");
        helper.assertTrue(shortStack.beltPosition == 0.2F && shortStack.stack.getCount() == 3 && fixture.targetCount() == 0,
            "Lateral rejection mutated the stack or belt position");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fullFunnelDestinationKeepsAllItemsOnBelt(GameTestHelper helper) {
        var fixture = funnel(helper, true, false);
        var target = fixture.insertion.getInventory();
        for (int slot = 0; slot < target.getSlots(); slot++) {
            target.insertItem(slot, new ItemStack(Items.COBBLESTONE, 64), false);
        }
        var stack = transported(5);
        helper.assertTrue(BeltFunnelInteractionHandler.checkForFunnels(fixture.inventory, stack, 0.8F)
            && stack.beltPosition == 0.5F && stack.stack.getCount() == 5,
            "A full destination moved or consumed the stack");
        helper.assertTrue(target.getStackInSlot(0).is(Items.COBBLESTONE), "Failed simulated insertion wrote to the destination");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void spoutWaitsForRequiredFluidAndStartsAtNativeDuration(GameTestHelper helper) {
        var setup = MachineFixtures.spout(helper, MACHINE.above(), 80);
        var item = new TransportedItemStack(new ItemStack(Items.AMETHYST_SHARD, 4));
        helper.assertTrue(setup.hold(item) == HOLD && setup.spout().processingTicks == -1, "Spout started with insufficient fluid");
        setup.tank().fill(new FluidStack(Fluids.WATER, 170), FluidAction.EXECUTE);
        helper.assertTrue(setup.hold(item) == HOLD && setup.spout().processingTicks == SpoutBlockEntity.FILLING_TIME,
            "Spout did not start at the native processing duration");
        helper.assertTrue(item.stack.getCount() == 4 && setup.tank().getFluidInTank(0).getAmount() == 250,
            "Spout consumed input before the completion tick");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void completedSpoutConvertsOneItemAndDrainsExactAmount(GameTestHelper helper) {
        var setup = MachineFixtures.spout(helper, MACHINE.above(), 530);
        var stack = new TransportedItemStack(new ItemStack(Items.AMETHYST_SHARD));
        setup.depot().setCenteredHeldItem(stack);
        setup.spout().processingTicks = 5;
        helper.assertTrue(setup.hold(stack) == HOLD && setup.depot().getHeldItemStack().is(Items.PRISMARINE_SHARD),
            "Native spout completion did not deliver the recipe result");
        helper.assertTrue(setup.depot().getHeldItemStack().getCount() == 1 && setup.tank().getFluidInTank(0).getAmount() == 280,
            "Spout completion changed input/output accounting");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void spoutRequeriesCustomContainerCapacity(GameTestHelper helper) {
        var setup = MachineFixtures.spout(helper, MACHINE.above(), 400);
        ItemStack stack = new ItemStack(ValidationFixtures.DYNAMIC_CONTAINER.get());
        try {
            ValidationFixtures.fluidCapacity = 300;
            helper.assertTrue(setup.receive(stack) == HOLD, "An open custom container was rejected");
            ValidationFixtures.fluidCapacity = 0;
            helper.assertTrue(setup.receive(stack) == PASS, "A closed custom container reused a stale lookup");
            ValidationFixtures.fluidCapacity = 200;
            helper.assertTrue(setup.receive(stack) == HOLD, "A reopened custom container did not recover");
            setup.tank().drain(400, FluidAction.EXECUTE);
            setup.tank().fill(new FluidStack(Fluids.LAVA, 400), FluidAction.EXECUTE);
            helper.assertTrue(setup.receive(stack) == PASS, "A water-only custom container accepted lava");
        } finally {
            ValidationFixtures.fluidCapacity = 0;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void spoutHonorsCustomIngredientAndDatapackSync(GameTestHelper helper) {
        var setup = MachineFixtures.spout(helper, MACHINE.above(), 400);
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var id = ResourceLocation.fromNamespaceAndPath("cao_gametest", "component_filling");
        var recipe = new RecipeHolder<>(id, Recipe.CODEC.parse(level.registryAccess().createSerializationContext(JsonOps.INSTANCE),
            JsonParser.parseString("""
            {"type":"create:filling","ingredients":[
                 {"type":"neoforge:components","items":"minecraft:brick","components":{"minecraft:damage":1}},
                 {"type":"neoforge:single","fluid":"minecraft:water","amount":200}
             ],"results":[{"id":"minecraft:gold_nugget"}]}
            """)).getOrThrow());
        List<RecipeHolder<?>> originals = List.copyOf(manager.getRecipes());
        ItemStack plain = new ItemStack(Items.BRICK);
        ItemStack component = plain.copy();
        component.set(DataComponents.DAMAGE, 1);
        helper.assertTrue(setup.receive(component) == PASS, "Fixture matched before recipe installation");
        try {
            installRecipe(helper, originals, recipe);
            helper.assertTrue(setup.receive(plain) == PASS, "Custom ingredient matched a stack without the required component");
            helper.assertTrue(setup.receive(component) == HOLD, "Custom ingredient rejected the matching stack");
            helper.assertTrue(setup.receive(plain) == PASS, "A cached custom result leaked across components");
        } finally {
            restoreRecipes(helper, originals);
        }
        helper.assertTrue(setup.receive(component) == PASS, "A removed recipe remained visible after recipe sync");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deployerSimulationAndRealInsertionAgree(GameTestHelper helper) {
        var handler = deployer(helper, 60);
        ItemStack input = new ItemStack(Items.STONE, 7);
        int hand = handler.getSlots() - 1;
        helper.assertTrue(handler.insertItem(hand, input, true).getCount() == 3 && handler.held.getCount() == 60 && handler.writes == 0,
            "Simulation should report three remaining without changing the hand");
        helper.assertTrue(handler.insertItem(hand, input, false).getCount() == 3 && handler.held.getCount() == 64 && handler.writes == 1,
            "Real insertion changed the amount accepted");
        helper.assertTrue(handler.insertItem(hand, input, false) == input && handler.writes == 1,
            "A full hand accepted more items");
        helper.assertTrue(input.getCount() == 7, "Insertion mutated the input stack");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deployerHonorsFiltersAndItemComponents(GameTestHelper helper) {
        var handler = deployer(helper, 32);
        ItemStack input = new ItemStack(Items.STONE, 7);
        handler.valid = false;
        helper.assertTrue(handler.insertItem(0, input, false) == input, "Filtering should reject the input");
        handler.valid = true;
        input.set(DataComponents.CUSTOM_NAME, Component.literal("different"));
        helper.assertTrue(handler.insertItem(0, input, false) == input && handler.writes == 0,
            "Deployer stacked input with different components");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void overfilledDeployerFollowsNativePath(GameTestHelper helper) {
        var handler = deployer(helper, 65);
        ItemStack input = new ItemStack(Items.STONE, 3);
        boolean returnedInput = handler.insertItem(0, input, true) == input;
        helper.assertTrue(returnedInput == legacy(), "Expected the known legacy-only early return for an overfilled hand");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void basinRechecksRealFilterWithinSameTick(GameTestHelper helper) {
        var setup = MachineFixtures.basin(helper, MACHINE, new ItemStack(Items.AMETHYST_SHARD, 2));
        helper.assertTrue(setup.recipes().size() == 1, "Expected the fixture recipe before changing the filter");
        setup.basin.getFilter().setFilter(new ItemStack(Items.DIAMOND));
        helper.assertTrue(!setup.recipes().isEmpty() == legacy(), "Expected the known legacy-only stale result after a filter change");
        setup.basin.getFilter().setFilter(new ItemStack(Items.PRISMARINE_SHARD));
        helper.assertTrue(setup.recipes().size() == 1, "Matching output filter did not restore the recipe");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void basinRechecksOutputCapacityAndKeepsSimulationsReadOnly(GameTestHelper helper) {
        var setup = MachineFixtures.basin(helper, MACHINE, new ItemStack(Items.AMETHYST_SHARD, 2));
        var output = setup.basin.getOutputInventory();
        for (int slot = 0; slot < output.getSlots(); slot++) {
            output.setStackInSlot(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        helper.assertTrue(setup.recipes().isEmpty(), "A blocked basin matched a recipe before output space became available");
        output.setStackInSlot(0, ItemStack.EMPTY);
        helper.assertTrue(setup.recipes().size() == 1, "A free output slot did not unblock the recipe");
        helper.assertTrue(setup.basin.inputInventory.getStackInSlot(0).getCount() == 2 && output.getStackInSlot(0).isEmpty(),
            "Recipe matching consumed input or wrote an output during simulation");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crafterReevaluatesAddonRecipeConditionAndResult(GameTestHelper helper) {
        var fixtureRecipe = new DynamicCraftingRecipe();
        var holder = new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("cao_gametest", "dynamic_craft"), fixtureRecipe);
        List<RecipeHolder<?>> originals = List.copyOf(helper.getLevel().getRecipeManager().getRecipes());
        ItemStack previous;
        try {
            installRecipe(helper, originals, holder);
            previous = craft(helper, Items.SLIME_BALL.getDefaultInstance());
            helper.assertTrue(previous != null && previous.getCount() == 1, "Addon recipe did not assemble");
            fixtureRecipe.amount = 4;
            var updated = craft(helper, Items.SLIME_BALL.getDefaultInstance());
            helper.assertTrue(updated != null && updated.getCount() == (legacy() ? 1 : 4), "Unexpected world-dependent addon recipe output");
            fixtureRecipe.allowed = false;
            var blocked = craft(helper, Items.SLIME_BALL.getDefaultInstance());
            helper.assertTrue((blocked != null) == legacy(), "Expected the known legacy-only stale recipe after a condition change");
        } finally {
            restoreRecipes(helper, originals);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void mechanicalCrafterKeepsNonMirroredRecipeShape(GameTestHelper helper) {
        var grid = new RecipeGridHandler.GroupedItems(Items.BRICK.getDefaultInstance());
        new RecipeGridHandler.GroupedItems(Items.SLIME_BALL.getDefaultInstance()).mergeOnto(grid, Pointing.LEFT);
        var reversed = new RecipeGridHandler.GroupedItems(Items.SLIME_BALL.getDefaultInstance());
        new RecipeGridHandler.GroupedItems(Items.BRICK.getDefaultInstance()).mergeOnto(reversed, Pointing.LEFT);
        var level = helper.getLevel();
        var result = RecipeGridHandler.tryToApplyRecipe(level, grid);
        helper.assertTrue(result != null && result.is(Items.EMERALD), "Mechanical recipe shape did not match");
        helper.assertTrue(RecipeGridHandler.tryToApplyRecipe(level, reversed) == null, "Mechanical recipe matched its disabled mirror");
        helper.succeed();
    }

    private static FunnelFixture funnel(GameTestHelper helper, boolean blocking, boolean upTo) {
        var belt = MachineFixtures.belt(helper, MACHINE, 12);
        var inventory = new BeltInventory(belt);
        inventory.tick();
        Direction facing = blocking ? Direction.WEST : Direction.NORTH;
        BlockPos pos = MACHINE.above();
        helper.setBlock(pos.relative(facing.getOpposite()), Blocks.BARREL);
        var block = MachineFixtures.block("brass_belt_funnel").setValue(BeltFunnelBlock.HORIZONTAL_FACING, facing);
        var funnel = MachineFixtures.place(helper, pos, block, FunnelBlockEntity.class);
        var inserting = funnel.getBehaviour(InvManipulationBehaviour.TYPE);
        inserting.findNewCapability();
        var filter = funnel.getBehaviour(FilteringBehaviour.TYPE);
        CompoundTag data = new CompoundTag();
        data.put("Filter", new ItemStack(Items.STONE).saveOptional(helper.getLevel().registryAccess()));
        data.putInt("FilterAmount", 5);
        data.putBoolean("UpTo", upTo);
        filter.read(data, helper.getLevel().registryAccess(), false);
        helper.assertTrue(inserting.hasInventory() && funnel.getAmountToExtract() == 5
            && funnel.getModeToExtract() == (upTo ? ExtractionCountMode.UPTO : ExtractionCountMode.EXACTLY),
            "Funnel fixture must have a live destination and the requested count mode");
        return new FunnelFixture(inventory, inserting);
    }

    private static TransportedItemStack transported(int count) {
        var result = new TransportedItemStack(new ItemStack(Items.STONE, count));
        result.beltPosition = 0.2F;
        return result;
    }

    private static MachineFixtures.TestDeployerHandler deployer(GameTestHelper helper, int amount) {
        var block = MachineFixtures.place(helper, MACHINE, MachineFixtures.block("deployer"), DeployerBlockEntity.class);
        return new MachineFixtures.TestDeployerHandler(block, new ItemStack(Items.STONE, amount));
    }

    private static ItemStack craft(GameTestHelper helper, ItemStack stack) {
        return RecipeGridHandler.tryToApplyRecipe(helper.getLevel(), new RecipeGridHandler.GroupedItems(stack));
    }

    private static void installRecipe(GameTestHelper helper, List<RecipeHolder<?>> originals, RecipeHolder<?> fixture) {
        List<RecipeHolder<?>> recipes = new ArrayList<>(originals);
        recipes.add(fixture);
        restoreRecipes(helper, recipes);
    }

    private static void restoreRecipes(GameTestHelper helper, List<RecipeHolder<?>> recipes) {
        helper.getLevel().getRecipeManager().replaceRecipes(recipes);
        helper.getLevel().getServer().getPlayerList().reloadResources();
    }

    private static boolean legacy() {
        return "1.6".equals(System.getProperty("cao.validation.expectedVersion"));
    }

    private static final class DynamicCraftingRecipe extends ShapelessRecipe {
        private int amount = 1;
        private boolean allowed = true;

        private DynamicCraftingRecipe() {
            super("", CraftingBookCategory.MISC, Items.GOLD_NUGGET.getDefaultInstance(),
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.SLIME_BALL)));
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return allowed && super.matches(input, level);
        }

        @Override
        public ItemStack assemble(CraftingInput input, net.minecraft.core.HolderLookup.Provider registries) {
            return new ItemStack(Items.GOLD_NUGGET, amount);
        }
    }

    private record FunnelFixture(BeltInventory inventory, InvManipulationBehaviour insertion) {
        int targetCount() {
            return insertion.getInventory().getStackInSlot(0).getCount();
        }
    }
}
