package net.levelsfr.createadvancedoptimization.gametest;

import com.simibubi.create.content.fluids.spout.SpoutBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.behaviour.BeltProcessingBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.kinetics.deployer.DeployerItemHandler;
import com.simibubi.create.content.logistics.depot.DepotBehaviour;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinOperatingBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

final class MachineFixtures {

    static final BlockPos MACHINE = new BlockPos(2, 1, 2);
    static final ResourceLocation BASIN_RECIPE = ResourceLocation.fromNamespaceAndPath("cao_gametest", "basin_mixing");

    private MachineFixtures() {
    }

    static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", name)).defaultBlockState();
    }

    static <T extends BlockEntity> T place(GameTestHelper helper, BlockPos pos, BlockState state, Class<T> type) {
        helper.setBlock(pos, state);
        return type.cast(helper.getLevel().getBlockEntity(helper.absolutePos(pos)));
    }

    static BeltBlockEntity belt(GameTestHelper helper, BlockPos pos, int length) {
        BeltBlockEntity belt = place(helper, pos, block("belt").setValue(BeltBlock.HORIZONTAL_FACING, Direction.EAST), BeltBlockEntity.class);
        belt.setController(belt.getBlockPos());
        belt.beltLength = length;
        belt.setSpeed(64);
        if (belt.getMovementFacing() != Direction.EAST) {
            belt.setSpeed(-belt.getSpeed());
        }
        return belt;
    }

    static SpoutRig spout(GameTestHelper helper, BlockPos pos, int waterAmount) {
        var spout = place(helper, pos, block("spout"), SpoutBlockEntity.class);
        var depot = place(helper, pos.below(2), block("depot"), SmartBlockEntity.class);
        var tank = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, spout.getBlockPos(), Direction.UP);
        if (waterAmount > 0) {
            tank.fill(new FluidStack(Fluids.WATER, waterAmount), IFluidHandler.FluidAction.EXECUTE);
        }
        spout.processingTicks = -1;
        return new SpoutRig(spout, spout.getBehaviour(BeltProcessingBehaviour.TYPE),
            depot.getBehaviour(TransportedItemStackHandlerBehaviour.TYPE), tank, depot.getBehaviour(DepotBehaviour.TYPE));
    }

    static TestBasinOperator basin(GameTestHelper helper, BlockPos pos, ItemStack input) {
        var basin = place(helper, pos, block("basin"), BasinBlockEntity.class);
        basin.inputInventory.setStackInSlot(0, input);
        return new TestBasinOperator(basin);
    }

    record SpoutRig(SpoutBlockEntity spout, BeltProcessingBehaviour processing,
                    TransportedItemStackHandlerBehaviour inventory, IFluidHandler tank, DepotBehaviour depot) {

        BeltProcessingBehaviour.ProcessingResult receive(ItemStack stack) {
            return processing.handleReceivedItem(new TransportedItemStack(stack), inventory);
        }

        BeltProcessingBehaviour.ProcessingResult hold(TransportedItemStack stack) {
            return processing.handleHeldItem(stack, inventory);
        }
    }

    static final class TestDeployerHandler extends DeployerItemHandler {
        ItemStack held;
        boolean valid = true;
        int writes;

        TestDeployerHandler(DeployerBlockEntity deployer, ItemStack held) {
            super(deployer);
            this.held = held;
        }

        @Override
        public ItemStack getHeld() {
            return held;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return valid;
        }

        @Override
        public void set(ItemStack stack) {
            held = stack;
            writes++;
        }
    }

    static final class TestBasinOperator extends BasinOperatingBlockEntity {
        final BasinBlockEntity basin;
        private final Object key = new Object();

        TestBasinOperator(BasinBlockEntity basin) {
            super(basin.getType(), basin.getBlockPos().above(2), basin.getBlockState());
            this.basin = basin;
            setLevel(basin.getLevel());
        }

        List<Recipe<?>> recipes() {
            return getMatchingRecipes();
        }

        @Override
        protected Optional<BasinBlockEntity> getBasin() {
            return Optional.of(basin);
        }

        @Override
        protected boolean matchStaticFilters(RecipeHolder<? extends Recipe<?>> recipe) {
            return recipe.id().equals(BASIN_RECIPE);
        }

        @Override
        protected Object getRecipeCacheKey() {
            return key;
        }

        @Override
        protected boolean isRunning() {
            return false;
        }

        @Override
        protected void onBasinRemoved() {
        }
    }
}
