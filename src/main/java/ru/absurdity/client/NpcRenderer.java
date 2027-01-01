package ru.absurdity.client;

import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.util.Identifier;
import ru.absurdity.NpcEntity;

/** Человеческая фигура со своим скином. */
public class NpcRenderer extends BipedEntityRenderer<NpcEntity, BipedEntityRenderState,
        BipedEntityModel<BipedEntityRenderState>> {
    private final Identifier texture;

    public NpcRenderer(EntityRendererFactory.Context context, String name) {
        super(context, new BipedEntityModel<>(context.getPart(EntityModelLayers.PLAYER)), 0.5f);
        this.texture = Identifier.of("dynamic_absurdity", "textures/entity/" + name + ".png");
    }

    @Override
    public BipedEntityRenderState createRenderState() {
        return new BipedEntityRenderState();
    }

    @Override
    public Identifier getTexture(BipedEntityRenderState state) {
        return texture;
    }
}
