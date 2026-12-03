package net.levelsfr.createadvancedoptimization.gametest;

import com.simibubi.create.content.kinetics.belt.transport.BeltInventory;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.crafter.RecipeGridHandler;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.sun.management.ThreadMXBean;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.createmod.catnip.math.Pointing;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("cao_performance")
@PrefixGameTestTemplate(false)
public final class ServerPerformanceGameTest {

    private static final int WARMUP = 240;
    private static final int SAMPLES = 360;
    private static final int BATCH = 96;
    private static final int PHASE = WARMUP + SAMPLES;
    private static final boolean MULTIPLE_WORKLOADS = Boolean.getBoolean("cao.validation.workloads");
    private static final Workload[] WORKLOADS = Workload.values();
    private static final Lane[] LANES = Lane.values();
    private static final int STEPS = PHASE * (MULTIPLE_WORKLOADS ? WORKLOADS.length : 1);

    private static Measurement active;
    private static int dedicatedDeadline;

    @SubscribeEvent
    public static void onDedicatedServerStarted(ServerStartedEvent event) {
        if (!Boolean.getBoolean("cao.validation.dedicated")) {
            return;
        }
        MinecraftServer server = event.getServer();
        server.execute(() -> {
            dedicatedDeadline = server.getTickCount() + STEPS + 150;
            server.tickRateManager().requestGameToSprint(STEPS + 150);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                "test run samemachineworkloadondedicatedserver");
        });
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pre(ServerTickEvent.Pre event) {
        if (active != null) {
            active.startTick();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void post(ServerTickEvent.Post event) {
        if (active != null && active.finishTick()) {
            active = null;
            if (dedicatedDeadline != 0) {
                event.getServer().halt(false);
            }
        }
        if (dedicatedDeadline != 0 && event.getServer().getTickCount() >= dedicatedDeadline) {
            event.getServer().halt(false);
        }
    }

    @GameTest(template = "empty", timeoutTicks = PHASE * 3 + 100)
    public static void sameMachineWorkloadOnDedicatedServer(GameTestHelper helper) {
        NativeParityGameTests.verifyRelease(helper);
        Measurement measurement = new Measurement(helper);
        active = measurement;
        helper.onEachTick(measurement::exercise);
    }

    private enum Workload {
        REPEATED(96, 96, 96, 96, 96),
        MIXED(32, 48, 24, 24, 64),
        LOGISTICS(128, 48, 128, 8, 8);

        private final int[] operations;

        Workload(int... operations) {
            this.operations = operations;
        }
    }

    private enum Lane {
        BELTS, SPOUTS, DEPLOYERS, BASINS, CRAFTERS
    }

    private static final class Measurement {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final MachineFixtures.SpoutRig spout;
        private final MachineFixtures.TestBasinOperator basin;
        private final MachineFixtures.TestBasinOperator idleBasin;
        private final MachineFixtures.TestDeployerHandler deployer;
        private final BeltBlockEntity emptyController;
        private final BeltBlockEntity activeController;
        private final BeltInventory emptyBelt;
        private final BeltInventory activeBelt;
        private final TransportedItemStack payload = new TransportedItemStack(new ItemStack(Items.STONE, 4));
        private final ItemStack filling = new ItemStack(Items.AMETHYST_SHARD, 8);
        private final ItemStack[] variedFilling = {
            new ItemStack(Items.AMETHYST_SHARD), new ItemStack(Items.QUARTZ),
            new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.GLASS_BOTTLE)
        };
        private final ItemStack deployerInput = new ItemStack(Items.STONE, 7);
        private final ThreadMXBean allocation = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);
        private final long thread = Thread.currentThread().threadId();
        private final Class<?> profiler;
        private final StringBuilder samples = new StringBuilder();
        private final long[] laneWall = new long[LANES.length];
        private final long[] laneCpu = new long[LANES.length];
        private final long[] laneBytes = new long[LANES.length];
        private long workCpu;
        private long started;
        private long startingBytes;
        private long workNanos;
        private long workBytes;
        private long observed;
        private int step;
        private boolean executed;

        private Measurement(GameTestHelper helper) {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            spout = MachineFixtures.spout(helper, new BlockPos(1, 2, 1), 500);
            basin = MachineFixtures.basin(helper, new BlockPos(3, 1, 1), new ItemStack(Items.AMETHYST_SHARD));
            idleBasin = MULTIPLE_WORKLOADS
                ? MachineFixtures.basin(helper, new BlockPos(4, 1, 3), new ItemStack(Items.COPPER_INGOT)) : null;
            deployer = new MachineFixtures.TestDeployerHandler(MachineFixtures.place(helper, new BlockPos(3, 1, 3),
                MachineFixtures.block("deployer"), DeployerBlockEntity.class), new ItemStack(Items.STONE, 64));
            emptyController = MachineFixtures.belt(helper, new BlockPos(1, 1, 3), 16);
            activeController = MachineFixtures.belt(helper, new BlockPos(1, 1, 2), 16);
            emptyBelt = new BeltInventory(emptyController);
            activeBelt = new BeltInventory(activeController);
            activeBelt.addItem(payload);
            if (MULTIPLE_WORKLOADS) {
                samples.append("workload,");
                var recipes = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING);
                System.out.printf("CAO benchmark crafting population: %d recipes, candidates by dimensions ", recipes.size());
                for (int height = 1; height <= 3; height++) {
                    for (int width = 1; width <= 3; width++) {
                        int w = width;
                        int h = height;
                        long impossible = recipes.stream().filter(holder -> holder.value().getClass() == ShapedRecipe.class
                            && (((ShapedRecipe) holder.value()).getWidth() != w || ((ShapedRecipe) holder.value()).getHeight() != h)).count();
                        System.out.printf("%dx%d=%d ", width, height, recipes.size() - impossible);
                    }
                }
                System.out.println();
            }
            samples.append("tick,server_ns,workload_ns,server_bytes,workload_bytes,observed");
            if (MULTIPLE_WORKLOADS) {
                samples.append(",workload_cpu_ns");
                for (Lane lane : LANES) {
                    String name = lane.name().toLowerCase(Locale.ROOT);
                    samples.append(',').append(name).append("_ns,").append(name).append("_cpu_ns,").append(name).append("_bytes");
                }
            }
            samples.append('\n');
            if (Boolean.getBoolean("cao.validation.profile")) {
                try {
                    profiler = Class.forName("net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager");
                    Object result = profiler.getMethod("start", MinecraftServer.class, int.class, String.class)
                        .invoke(null, server, 120, "Performance GameTest");
                    helper.assertTrue(result.toString().equals("STARTED"), "Profiler failed to start");
                } catch (ReflectiveOperationException exception) {
                    throw new IllegalStateException(exception);
                }
            } else {
                profiler = null;
            }
        }

        private long bytes() {
            return allocation == null || !allocation.isThreadAllocatedMemoryEnabled()
                ? -1L : allocation.getThreadAllocatedBytes(thread);
        }

        private long cpu() {
            return allocation == null || !allocation.isCurrentThreadCpuTimeSupported() || !allocation.isThreadCpuTimeEnabled()
                ? -1L : allocation.getCurrentThreadCpuTime();
        }

        private void startTick() {
            startingBytes = bytes();
            started = System.nanoTime();
        }

        private void exercise() {
            // Hold the same test input speed on all three builds, including after kinetic validation.
            emptyController.setSpeed(-64);
            activeController.setSpeed(-64);
            long beforeBytes = bytes();
            long beforeCpu = MULTIPLE_WORKLOADS ? cpu() : -1;
            long before = System.nanoTime();
            long result = MULTIPLE_WORKLOADS ? exerciseLanes(WORKLOADS[step / PHASE]) : exerciseRepeated();
            workNanos = System.nanoTime() - before;
            workCpu = beforeCpu < 0L ? -1L : cpu() - beforeCpu;
            workBytes = beforeBytes < 0L ? -1L : bytes() - beforeBytes;
            observed = result;
            executed = true;
            helper.assertTrue(payload.beltPosition > 2 && activeBelt.getTransportedItems().size() == 1,
                "The moving-belt workload stopped transporting its payload");
        }

        private long exerciseRepeated() {
            long result = 0;
            for (int i = 0; i < BATCH; i++) {
                emptyBelt.tick();
                payload.beltPosition = 2;
                activeBelt.tick();
                result += Float.floatToIntBits(payload.beltPosition);
                result += spout.receive(filling).ordinal();
                result += deployer.insertItem(0, deployerInput, true).getCount();
                result += basin.recipes().size();
                ItemStack output = RecipeGridHandler.tryToApplyRecipe(helper.getLevel(),
                    new RecipeGridHandler.GroupedItems(Items.SPRUCE_LOG.getDefaultInstance()));
                result += output == null ? 0 : output.getCount();
            }
            return result;
        }

        private long exerciseLanes(Workload workload) {
            long observed = 0;
            for (Lane lane : LANES) {
                int id = lane.ordinal();
                long beforeBytes = bytes();
                long beforeCpu = cpu();
                long before = System.nanoTime();
                long result = 0;
                for (int i = 0; i < workload.operations[id]; i++) {
                    int outcome = switch (lane) {
                        case BELTS -> {
                            emptyBelt.tick();
                            payload.beltPosition = 2;
                            activeBelt.tick();
                            yield Float.floatToIntBits(payload.beltPosition);
                        }
                        case SPOUTS -> spout.receive(workload == Workload.REPEATED ? filling : variedFilling[i & 3]).ordinal();
                        case DEPLOYERS -> deployer.insertItem(0, deployerInput, true).getCount();
                        case BASINS -> (workload != Workload.REPEATED && (i & 1) != 0 ? idleBasin : basin).recipes().size();
                        case CRAFTERS -> {
                            ItemStack output = RecipeGridHandler.tryToApplyRecipe(helper.getLevel(),
                                craftingGrid(workload == Workload.REPEATED ? 0 : i % 8));
                            yield output == null ? 0 : 31 * Item.getId(output.getItem()) + output.getCount();
                        }
                    };
                    result = 31 * result + outcome;
                }
                laneWall[id] = System.nanoTime() - before;
                laneCpu[id] = beforeCpu < 0 ? -1 : cpu() - beforeCpu;
                laneBytes[id] = beforeBytes < 0 ? -1 : bytes() - beforeBytes;
                observed = Long.rotateLeft(observed, 7) ^ result;
            }
            return observed;
        }

        private RecipeGridHandler.GroupedItems craftingGrid(int shape) {
            return switch (shape) {
                case 0 -> grid(Items.SPRUCE_LOG);
                case 1 -> grid(Items.COPPER_INGOT);
                case 2 -> grid(Items.OAK_LOG);
                case 3 -> join(grid(Items.BRICK), grid(Items.SLIME_BALL), Pointing.LEFT);
                case 4 -> join(grid(Items.OAK_PLANKS), grid(Items.OAK_PLANKS), Pointing.DOWN);
                case 5 -> {
                    var row = join(grid(Items.OAK_PLANKS), grid(Items.OAK_PLANKS), Pointing.LEFT);
                    var second = join(grid(Items.OAK_PLANKS), grid(Items.OAK_PLANKS), Pointing.LEFT);
                    yield join(row, second, Pointing.DOWN);
                }
                case 6 -> join(grid(Items.IRON_INGOT), join(grid(Items.IRON_INGOT), grid(Items.IRON_INGOT), Pointing.LEFT), Pointing.LEFT);
                default -> join(grid(Items.AMETHYST_SHARD), grid(Items.AMETHYST_SHARD), Pointing.DOWN);
            };
        }

        private RecipeGridHandler.GroupedItems grid(Item item) {
            return new RecipeGridHandler.GroupedItems(item.getDefaultInstance());
        }

        private RecipeGridHandler.GroupedItems join(RecipeGridHandler.GroupedItems first, RecipeGridHandler.GroupedItems second, Pointing direction) {
            second.mergeOnto(first, direction);
            return first;
        }

        private boolean finishTick() {
            if (!executed || started == 0L) {
                return false;
            }
            long duration = System.nanoTime() - started;
            long tickBytes = startingBytes < 0L ? -1L : bytes() - startingBytes;
            executed = false;
            int phaseTick = step % PHASE;
            if (phaseTick >= WARMUP) {
                if (MULTIPLE_WORKLOADS) {
                    samples.append(WORKLOADS[step / PHASE].name().toLowerCase(Locale.ROOT)).append(',');
                }
                samples.append(phaseTick - WARMUP).append(',').append(duration).append(',').append(workNanos)
                    .append(',').append(tickBytes).append(',').append(workBytes).append(',').append(observed);
                if (MULTIPLE_WORKLOADS) {
                    samples.append(',').append(workCpu);
                    for (int i = 0; i < LANES.length; i++) {
                        samples.append(',').append(laneWall[i]).append(',').append(laneCpu[i]).append(',').append(laneBytes[i]);
                    }
                }
                samples.append('\n');
            }
            if (++step < STEPS) {
                return false;
            }
            if (profiler != null) {
                try {
                    Object session = profiler.getMethod("stop").invoke(null);
                    helper.assertTrue(session != null && !((java.util.List<?>) session.getClass().getMethod("sortedEntries").invoke(session)).isEmpty(),
                        "Profiler did not record the workload");
                } catch (ReflectiveOperationException exception) {
                    throw new IllegalStateException(exception);
                }
            }
            try {
                Files.writeString(Path.of("measurements.csv"), samples.toString());
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
            helper.succeed();
            return true;
        }
    }
}
