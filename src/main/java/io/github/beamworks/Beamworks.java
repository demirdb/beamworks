package io.github.beamworks;

import com.simibubi.create.api.stress.BlockStressValues;
import io.github.beamworks.block.AxisPartBlock;
import io.github.beamworks.block.ConduitBlock;
import io.github.beamworks.block.ConduitBlockEntity;
import io.github.beamworks.block.FacingPartBlock;
import io.github.beamworks.block.FinsBlock;
import io.github.beamworks.block.KineticFacingBlock;
import io.github.beamworks.block.MirrorBlock;
import io.github.beamworks.block.PartBlock;
import io.github.beamworks.block.PartBlockEntity;
import io.github.beamworks.block.ShutterBlock;
import io.github.beamworks.block.TestPowerBlock;
import io.github.beamworks.core.PartKind;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@Mod(Beamworks.ID)
public class Beamworks {
    public static final String ID = "beamworks";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, ID);

    /** Every machine part, in creative-tab order. */
    public static final List<DeferredBlock<? extends PartBlock>> PARTS = new ArrayList<>();

    public static final DeferredBlock<FacingPartBlock> CRYSTAL_EMITTER = part("crystal_emitter", p -> new FacingPartBlock(PartKind.CRYSTAL_EMITTER, p));
    public static final DeferredBlock<FacingPartBlock> ELECTRIC_EMITTER = part("electric_emitter", p -> new FacingPartBlock(PartKind.ELECTRIC_EMITTER, p));
    public static final DeferredBlock<FacingPartBlock> CAPACITOR = part("capacitor", p -> new FacingPartBlock(PartKind.CAPACITOR, p));
    public static final DeferredBlock<AxisPartBlock> AMPLIFIER = part("amplifier", p -> new AxisPartBlock(PartKind.AMPLIFIER, p));
    public static final DeferredBlock<AxisPartBlock> FOCUSING_LENS = part("focusing_lens", p -> new AxisPartBlock(PartKind.FOCUSING_LENS, p));
    public static final DeferredBlock<AxisPartBlock> WIDE_LENS = part("wide_lens", p -> new AxisPartBlock(PartKind.WIDE_LENS, p));
    public static final DeferredBlock<MirrorBlock> MIRROR = part("mirror", p -> new MirrorBlock(PartKind.MIRROR, p));
    public static final DeferredBlock<FacingPartBlock> PRISM = part("splitter_prism", p -> new FacingPartBlock(PartKind.PRISM, p));
    public static final DeferredBlock<ShutterBlock> SHUTTER = part("shutter_wheel", ShutterBlock::new);
    public static final DeferredBlock<FinsBlock> FINS = part("cooling_fins", p -> new FinsBlock(PartKind.FINS, p));

    public static final DeferredBlock<FacingPartBlock> PLASMA_EMITTER = part("plasma_emitter", p -> new FacingPartBlock(PartKind.PLASMA_EMITTER, p));
    public static final DeferredBlock<KineticFacingBlock> SONIC_EMITTER = part("sonic_emitter", p -> new KineticFacingBlock(PartKind.SONIC_EMITTER, p));
    public static final DeferredBlock<FacingPartBlock> COMBINER = part("combiner", p -> new FacingPartBlock(PartKind.COMBINER, p));
    public static final DeferredBlock<MirrorBlock> GATE_MIRROR = part("gate_mirror", p -> new MirrorBlock(PartKind.GATE_MIRROR, p));
    public static final DeferredBlock<FinsBlock> WATER_JACKET = part("water_jacket", p -> new FinsBlock(PartKind.WATER_JACKET, p));
    public static final DeferredBlock<KineticFacingBlock> COOLING_FAN = part("cooling_fan", p -> new KineticFacingBlock(PartKind.COOLING_FAN, p));

    public static final DeferredBlock<FinsBlock> THERMAL_GENERATOR = part("thermal_generator", p -> new FinsBlock(PartKind.THERMAL_GENERATOR, p));

    public static final DeferredHolder<FluidType, FluidType> PLASMA_TYPE = FLUID_TYPES.register("plasma_gas", () -> new FluidType(FluidType.Properties.create().lightLevel(10)));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> PLASMA_GAS = FLUIDS.register("plasma_gas", () -> new BaseFlowingFluid.Source(plasmaProperties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> PLASMA_FLOWING = FLUIDS.register("flowing_plasma_gas", () -> new BaseFlowingFluid.Flowing(plasmaProperties()));
    public static final DeferredItem<BucketItem> PLASMA_BUCKET = ITEMS.registerItem("plasma_gas_bucket", p -> new BucketItem(plasmaFluid(), p), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1));

    public static final DeferredBlock<ConduitBlock> CONDUIT = BLOCKS.registerBlock("power_conduit", ConduitBlock::new,
            partProperties().lightLevel(state -> state.getValue(PartBlock.GLOW) * 4));
    public static final DeferredItem<BlockItem> CONDUIT_ITEM = ITEMS.registerSimpleBlockItem(CONDUIT);
    public static final DeferredBlock<TestPowerBlock> TEST_POWER = BLOCKS.registerBlock("test_power_cell", TestPowerBlock::new, partProperties());
    public static final DeferredItem<BlockItem> TEST_POWER_ITEM = ITEMS.registerSimpleBlockItem(TEST_POWER);
    public static final DeferredItem<TunerItem> TUNER = ITEMS.registerItem("beam_tuner", TunerItem::new, new Item.Properties().stacksTo(1));

    public static final Supplier<BlockEntityType<PartBlockEntity>> PART_ENTITY = BLOCK_ENTITIES.register("part",
            () -> BlockEntityType.Builder.of(PartBlockEntity::new, PARTS.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    public static final Supplier<BlockEntityType<ConduitBlockEntity>> CONDUIT_ENTITY = BLOCK_ENTITIES.register("power_conduit",
            () -> BlockEntityType.Builder.of(ConduitBlockEntity::new, CONDUIT.get()).build(null));

    public static final Supplier<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.beamworks"))
            .icon(() -> new ItemStack(CRYSTAL_EMITTER.get()))
            .displayItems((params, out) -> {
                out.accept(TUNER.get());
                PARTS.forEach(b -> out.accept(b.get()));
                out.accept(CONDUIT.get());
                out.accept(PLASMA_BUCKET.get());
                out.accept(TEST_POWER.get());
            })
            .build());

    public Beamworks(IEventBus modBus, ModContainer container) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        FLUID_TYPES.register(modBus);
        FLUIDS.register(modBus);
        modBus.addListener(Beamworks::commonSetup);
        modBus.addListener(Beamworks::registerCapabilities);
        NeoForge.EVENT_BUS.addListener(BeamEffects::onLevelTick);
        NeoForge.EVENT_BUS.addListener(BeamEffects::onLevelUnload);
        container.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, PART_ENTITY.get(),
                (part, side) -> part.kind().energyCapacity > 0 ? part.energy() : null);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CONDUIT_ENTITY.get(), ConduitBlockEntity::side);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, PART_ENTITY.get(), (part, side) -> part.tank());
    }

    /** Stress cost per RPM, the same way Create's own machines define it. */
    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            BlockStressValues.IMPACTS.register(SHUTTER.get(), () -> 2.0);
            BlockStressValues.IMPACTS.register(COOLING_FAN.get(), () -> 4.0);
            BlockStressValues.IMPACTS.register(SONIC_EMITTER.get(), () -> 16.0);
        });
    }

    private static Fluid plasmaFluid() {
        return PLASMA_GAS.get();
    }

    private static BaseFlowingFluid.Properties plasmaProperties() {
        return new BaseFlowingFluid.Properties(PLASMA_TYPE, PLASMA_GAS, PLASMA_FLOWING).bucket(PLASMA_BUCKET);
    }

    private static BlockBehaviour.Properties partProperties() {
        return BlockBehaviour.Properties.of()
                .strength(1.5F, 6.0F)
                .sound(SoundType.COPPER)
                .noOcclusion()
                .isRedstoneConductor((state, level, pos) -> false);
    }

    private static <B extends PartBlock> DeferredBlock<B> part(String name, Function<BlockBehaviour.Properties, B> factory) {
        DeferredBlock<B> block = BLOCKS.registerBlock(name, factory,
                partProperties().lightLevel(state -> state.getValue(PartBlock.GLOW) * 4));
        ITEMS.registerSimpleBlockItem(block);
        PARTS.add(block);
        return block;
    }
}
