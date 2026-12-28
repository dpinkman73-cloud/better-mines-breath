package breath;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.render.RenderLayer;
import net.fabricmc.fabric.api.client.rendereregistry.v1.EntityRendererRegistry;
import net.minecraft.client.render.entity.SilverfishEntityRenderer;
import net.minecraft.entity.mob.SilverfishEntity;
import net.minecraft.util.Identifier;

public class BreathClient implements ClientModInitializer {
    private static final Identifier TEXTURE = new Identifier("breath", "textures/entity/parasite.png");

    @Override
    public void onInitializeClient() {
        BlockRenderLayerMap.INSTANCE.putBlock(BreathMod.STONE_FLESH, RenderLayer.getCutoutMipped());
        EntityRendererRegistry.INSTANCE.register(BreathMod.PARASITE, (dispatcher, context) ->
                new SilverfishEntityRenderer(dispatcher) {
                    @Override
                    public Identifier getTexture(SilverfishEntity entity) {
                        return TEXTURE;
                    }
                });
    }
}
