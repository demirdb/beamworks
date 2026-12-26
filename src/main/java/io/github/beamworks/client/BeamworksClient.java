package io.github.beamworks.client;

import io.github.beamworks.Beamworks;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@Mod(value = Beamworks.ID, dist = Dist.CLIENT)
public class BeamworksClient {
    public BeamworksClient(IEventBus modBus) {
        modBus.addListener(BeamworksClient::registerRenderers);
        modBus.addListener(BeamworksClient::registerModels);
        modBus.addListener(BeamworksClient::registerFluidLook);
    }

    private static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(BeamRenderer.SHUTTER_BLADE);
        event.register(BeamRenderer.FAN_BLADE);
    }

    /** Plasma gas reuses the water texture with a green tint. */
    private static void registerFluidLook(RegisterClientExtensionsEvent event) {
        event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return ResourceLocation.withDefaultNamespace("block/water_still");
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return ResourceLocation.withDefaultNamespace("block/water_flow");
            }

            @Override
            public int getTintColor() {
                return 0xE04DFF6A;
            }
        }, Beamworks.PLASMA_TYPE.get());
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Beamworks.PART_ENTITY.get(), BeamRenderer::new);
    }
}
