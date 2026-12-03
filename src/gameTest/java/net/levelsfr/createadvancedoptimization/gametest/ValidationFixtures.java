package net.levelsfr.createadvancedoptimization.gametest;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("cao_gametest")
public final class ValidationFixtures {

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("cao_gametest");
    static final DeferredItem<Item> DYNAMIC_CONTAINER = ITEMS.register("dynamic_container", () -> new Item(new Item.Properties().stacksTo(1)));
    static int fluidCapacity;

    public ValidationFixtures(IEventBus bus) {
        ITEMS.register(bus);
        bus.addListener(this::registerCapabilities);
        NeoForge.EVENT_BUS.register(ServerPerformanceGameTest.class);
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> new DynamicFluidHandler(stack), DYNAMIC_CONTAINER);
    }

    private record DynamicFluidHandler(ItemStack getContainer) implements IFluidHandlerItem {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return fluidCapacity;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack fluid) {
            return fluid.is(Fluids.WATER);
        }

        @Override
        public int fill(FluidStack fluid, FluidAction action) {
            return isFluidValid(0, fluid) ? Math.min(fluidCapacity, fluid.getAmount()) : 0;
        }

        @Override
        public FluidStack drain(FluidStack fluid, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int amount, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }
}
