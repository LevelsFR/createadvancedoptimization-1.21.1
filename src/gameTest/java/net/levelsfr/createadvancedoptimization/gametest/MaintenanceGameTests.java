package net.levelsfr.createadvancedoptimization.gametest;

import com.simibubi.create.content.fluids.spout.FillingBySpout;
import com.simibubi.create.content.equipment.armor.DivingBootsItem;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.transport.BeltInventory;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.kinetics.crafter.RecipeGridHandler;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.kinetics.deployer.DeployerItemHandler;
import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinOperatingBlockEntity;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.levelsfr.createadvancedoptimization.diagnostics.OptimizationStats;
import net.levelsfr.createadvancedoptimization.diagnostics.packages.PackageEntityMonitor;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ReportWriter;
import net.levelsfr.createadvancedoptimization.mixin.accessor.EntityPersistentDataAccessor;
import net.levelsfr.createadvancedoptimization.optimization.spout.SpoutRecipeLookupOptimizer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.spongepowered.asm.mixin.MixinEnvironment;

@GameTestHolder("cao_gametest")
@PrefixGameTestTemplate(false)
public final class MaintenanceGameTests {

    private static final BlockPos MACHINE = new BlockPos(2, 1, 2);

    @GameTest(template = "empty")
    public static void allRegisteredMixinTargetsApply(GameTestHelper helper) {
        MixinEnvironment.getCurrentEnvironment().audit();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void spoutKeepsRecipeOrderAndLiveFluidChecks(GameTestHelper helper) {
        helper.assertTrue(CAOServerConfig.spoutRecipeCacheEnabled(), "Spout cache disabled");
        BlockEntity spout = place(helper, "spout");
        var level = helper.getLevel();
        ItemStack shard = new ItemStack(Items.AMETHYST_SHARD, 8);
        FluidStack water = new FluidStack(Fluids.WATER, 80);
        FluidStack lava = new FluidStack(Fluids.LAVA, 1000);
        long hits = OptimizationStats.snapshot().spoutCache().hits();
        helper.assertTrue(FillingBySpout.canItemBeFilled(level, shard), "Filling fixture missing");
        helper.assertTrue(SpoutRecipeLookupOptimizer.canItemBeFilled(spout, level, shard), "Expected fillable recipe");
        int required = SpoutRecipeLookupOptimizer.getRequiredAmountForItem(spout, level, shard, water);
        helper.assertTrue(required == 250 && required == FillingBySpout.getRequiredAmountForItem(level, shard, water),
            "Native required amount changed for an underfilled tank");
        helper.assertTrue(SpoutRecipeLookupOptimizer.getRequiredAmountForItem(spout, level, shard, lava) == -1,
            "A warm item cache must still check the current fluid");
        helper.assertTrue(OptimizationStats.snapshot().spoutCache().hits() >= hits + 2, "Repeated item lookups did not hit");
        SpoutRecipeLookupOptimizer.invalidate();
        long misses = OptimizationStats.snapshot().spoutCache().misses();
        helper.assertTrue(SpoutRecipeLookupOptimizer.canItemBeFilled(spout, level, shard), "Expected fillable recipe after invalidation");
        helper.assertTrue(OptimizationStats.snapshot().spoutCache().misses() > misses, "Invalidation reused a stale spout entry");

        ItemStack quartz = new ItemStack(Items.QUARTZ);
        int nativeAmount = FillingBySpout.getRequiredAmountForItem(level, quartz, water);
        helper.assertTrue(nativeAmount == 100 && SpoutRecipeLookupOptimizer.getRequiredAmountForItem(spout, level, quartz, water) == nativeAmount,
            "Multiple matching recipes must keep native result ordering");

        ItemStack rawGold = new ItemStack(Items.RAW_GOLD);
        FluidStack assemblyWater = new FluidStack(Fluids.WATER, 500);
        long lookups = OptimizationStats.snapshot().spoutCache().lookups();
        helper.assertTrue(SpoutRecipeLookupOptimizer.canItemBeFilled(spout, level, rawGold), "Expected a sequenced filling recipe");
        helper.assertTrue(SpoutRecipeLookupOptimizer.getRequiredAmountForItem(spout, level, rawGold, assemblyWater) == 250,
            "Expected the sequenced assembly fluid amount");
        helper.assertTrue(OptimizationStats.snapshot().spoutCache().lookups() == lookups, "Sequenced assembly entered the regular recipe cache");
        ItemStack transitional = FillingBySpout.fillItem(level, 250, rawGold, assemblyWater);
        helper.assertTrue(transitional.is(Items.RAW_GOLD), "The first fill should preserve the transitional item");
        helper.assertTrue(SpoutRecipeLookupOptimizer.getRequiredAmountForItem(spout, level, transitional, assemblyWater) == 250,
            "Expected the next sequenced step");
        helper.assertTrue(FillingBySpout.fillItem(level, 250, transitional, assemblyWater).is(Items.GOLD_INGOT),
            "Native sequence should complete after the second fill");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void basinRechecksDynamicMatchingInTheSameTick(GameTestHelper helper) {
        BasinBlockEntity basin = (BasinBlockEntity) place(helper, "basin");
        basin.inputInventory.setStackInSlot(0, new ItemStack(Items.AMETHYST_SHARD));
        TestBasinOperator operator = new TestBasinOperator(basin);
        operator.setLevel(helper.getLevel());
        helper.assertTrue(operator.recipes().size() == 1, "Expected a matching basin fixture");
        operator.allowMatch = false;
        helper.assertTrue(operator.recipes().isEmpty(), "The second lookup must respect a changed matching predicate");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crafterEvaluatesEachGridInTheSameTick(GameTestHelper helper) {
        CountingGrid first = new CountingGrid();
        CountingGrid second = new CountingGrid();
        ItemStack a = RecipeGridHandler.tryToApplyRecipe(helper.getLevel(), first);
        ItemStack b = RecipeGridHandler.tryToApplyRecipe(helper.getLevel(), second);
        helper.assertTrue(a != null && a.is(Items.SPRUCE_PLANKS) && ItemStack.matches(a, b), "Expected matching vanilla results");
        helper.assertTrue(first.calculations > 0 && second.calculations > 0, "A repeated recipe skipped native grid preparation");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crafterPreservesAddonRecipePriorityAndUnsyncedReplacement(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        var addon = new ShapedRecipe("", CraftingBookCategory.MISC,
            ShapedRecipePattern.of(java.util.Map.of('A', Ingredient.of(Items.STONE)), "AA"),
            new ItemStack(Items.GOLD_NUGGET), false) {
            @Override
            public boolean matches(CraftingInput input, Level world) {
                return input.width() == 1 && input.height() == 1 && input.getItem(0).is(Items.SPRUCE_LOG);
            }
        };
        var fixture = new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("cao_gametest", "addon_shape_override"), addon);
        try {
            ItemStack vanilla = RecipeGridHandler.tryToApplyRecipe(level, new CountingGrid());
            helper.assertTrue(vanilla != null && vanilla.is(Items.SPRUCE_PLANKS), "Expected vanilla recipe before replacement");
            List<RecipeHolder<?>> replacement = new ArrayList<>();
            replacement.add(fixture);
            replacement.addAll(original);
            manager.replaceRecipes(replacement);
            ItemStack preferred = RecipeGridHandler.tryToApplyRecipe(level, new CountingGrid());
            helper.assertTrue(preferred != null && preferred.is(Items.GOLD_NUGGET),
                "The addon override was pruned or lost its native priority");
            manager.replaceRecipes(original);
            ItemStack restored = RecipeGridHandler.tryToApplyRecipe(level, new CountingGrid());
            helper.assertTrue(restored != null && ItemStack.matches(restored, vanilla), "Replacement left stale candidates");
        } finally {
            manager.replaceRecipes(original);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deployerOnlyRejectsExactlyFullHands(GameTestHelper helper) {
        helper.assertTrue(CAOServerConfig.deployerFastRejectEnabled(), "Deployer fast reject disabled");
        DeployerBlockEntity deployer = (DeployerBlockEntity) place(helper, "deployer");
        ItemStack held = new ItemStack(Items.STONE, 64);
        ItemStack input = new ItemStack(Items.STONE, 3);
        DeployerItemHandler handler = new DeployerItemHandler(deployer) {
            @Override
            public ItemStack getHeld() {
                return held;
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return true;
            }
        };
        int hand = handler.getSlots() - 1;
        helper.assertTrue(handler.insertItem(hand, input, true) == input, "Exactly full hand should return the input unchanged");
        held.setCount(65);
        helper.assertTrue(handler.insertItem(hand, input, true) != input, "Overfilled hand must follow the native copy/split path");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void emptyBeltStillAppliesPendingInsertions(GameTestHelper helper) {
        helper.assertTrue(CAOServerConfig.beltTickFastPathsEnabled(), "Belt fast paths disabled");
        BeltBlockEntity belt = (BeltBlockEntity) place(helper, "belt");
        BeltInventory inventory = new BeltInventory(belt);
        belt.setSpeed(32);
        inventory.tick();
        helper.assertTrue(inventory.getTransportedItems().isEmpty(), "Inventory should start empty");
        belt.setSpeed(0);
        inventory.addItem(new TransportedItemStack(new ItemStack(Items.STONE)));
        inventory.tick();
        helper.assertTrue(inventory.getTransportedItems().size() == 1, "Pending insertion was lost");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void divingBootsAvoidEmptyDataAndClearStaleMarkers(GameTestHelper helper) throws ReflectiveOperationException {
        var entity = EntityType.ARMOR_STAND.create(helper.getLevel());
        var accessor = (EntityPersistentDataAccessor) entity;
        var affects = DivingBootsItem.class.getDeclaredMethod("affects", net.minecraft.world.entity.LivingEntity.class);
        affects.setAccessible(true);
        helper.assertTrue(accessor.cao$getPersistentData() == null, "Fixture unexpectedly allocated its own data");
        affects.invoke(null, entity);
        helper.assertTrue(accessor.cao$getPersistentData() == null, "A non-wearer allocated persistent data");
        entity.setItemSlot(EquipmentSlot.FEET, createItem("copper_diving_boots"));
        affects.invoke(null, entity);
        helper.assertTrue(entity.getPersistentData().getBoolean("HeavyBoots"), "The native marker was not installed");
        entity.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        affects.invoke(null, entity);
        helper.assertTrue(!entity.getPersistentData().contains("HeavyBoots"), "Stale marker was not cleared");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void profileFreezesSessionCountsAndWritesThreeReports(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var start = CreateProfilerManager.start(server, 5, "GameTest");
        helper.assertTrue(start == CreateProfilerManager.StartResult.STARTED, "Could not start the profiler");
        Vec3 position = Vec3.atCenterOf(helper.absolutePos(MACHINE));
        PackageEntity first = PackageEntity.fromItemStack(level, position, createItem("cardboard_package_12x10"));
        helper.assertTrue(level.addFreshEntity(first), "Could not spawn the first package");

        helper.runAfterDelay(4, () -> {
            var monitor = PackageEntityMonitor.getInstance();
            var session = CreateProfilerManager.stop();
            helper.assertTrue(session != null && session.tickSamples() > 0, "No completed ticks sampled");
            helper.assertTrue(session.sortedEntries().stream().anyMatch(entry -> entry.getKey() == ProfiledSection.PACKAGE_ENTITY_TICK),
                "No package ticks recorded on the server thread");
            helper.assertTrue(session.spawnedPackages(monitor) == 1, "The profile should include one observed package join");
            PackageEntity after = PackageEntity.fromItemStack(level, position.add(1, 0, 0), createItem("cardboard_package_12x10"));
            helper.assertTrue(level.addFreshEntity(after), "Could not spawn the second package");
            helper.assertTrue(session.spawnedPackages(monitor) == 1, "The completed profile included a later package");
            var live = monitor.collectReportSnapshot(server, 5);
            helper.assertTrue(live.diagnostics().active() == 2 && live.topChunks().stream().mapToInt(PackageEntityMonitor.ChunkPackageCount::count).sum() == 2,
                "The live snapshot disagrees with its chunk totals");
            try {
                var export = ReportWriter.writeReport(session, monitor, server);
                helper.assertTrue(Files.size(export.textReport()) > 0 && Files.size(export.htmlReport()) > 0,
                    "Missing text or HTML report");
                String json = Files.readString(export.jsonReport());
                helper.assertTrue(json.contains("\"timingModel\": \"server-tick-exclusive-v1\"")
                    && json.contains("\"worstTickSelfMs\""), "Missing timing metadata in JSON");
            } catch (IOException exception) {
                throw new java.io.UncheckedIOException(exception);
            }
            first.discard();
            after.discard();
            helper.succeed();
        });
    }

    private static ItemStack createItem(String item) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", item)));
    }

    private static BlockEntity place(GameTestHelper helper, String block) {
        helper.setBlock(MACHINE, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", block)));
        return helper.getLevel().getBlockEntity(helper.absolutePos(MACHINE));
    }

    private static final class CountingGrid extends RecipeGridHandler.GroupedItems {
        private int calculations;

        private CountingGrid() {
            super(new ItemStack(Items.SPRUCE_LOG));
        }

        @Override
        public void calcStats() {
            calculations++;
            super.calcStats();
        }
    }

    private static final class TestBasinOperator extends BasinOperatingBlockEntity {
        private final BasinBlockEntity basin;
        private final Object recipeKey = new Object();
        private boolean allowMatch = true;

        private TestBasinOperator(BasinBlockEntity basin) {
            super(basin.getType(), basin.getBlockPos().above(2), basin.getBlockState());
            this.basin = basin;
        }

        private List<Recipe<?>> recipes() {
            return getMatchingRecipes();
        }

        @Override
        protected Optional<BasinBlockEntity> getBasin() {
            return Optional.of(basin);
        }

        @Override
        protected <I extends RecipeInput> boolean matchBasinRecipe(Recipe<I> recipe) {
            return allowMatch;
        }

        @Override
        protected boolean matchStaticFilters(RecipeHolder<? extends Recipe<?>> recipe) {
            return recipe.id().equals(ResourceLocation.fromNamespaceAndPath("cao_gametest", "basin_mixing"));
        }

        @Override
        protected Object getRecipeCacheKey() {
            return recipeKey;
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
