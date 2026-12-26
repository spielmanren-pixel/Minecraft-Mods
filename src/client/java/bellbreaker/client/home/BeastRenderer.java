package bellbreaker.client.home;

import bellbreaker.Bellbreaker;
import bellbreaker.home.Beast;
import bellbreaker.home.Beasts;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;

public final class BeastRenderer extends MobRenderer<Beast, BeastRenderer.State, BeastModel> {
	public static final class State extends LivingEntityRenderState {
		int act;
		float since, bite;
	}

	private static final Map<String, Float> SHADOWS = Map.of("crawler", 0.5f, "burster", 0.55f, "lobber", 0.7f, "shellback", 0.9f, "kite", 0.6f, "delver", 0.5f, "bull", 1.7f, "bellwether", 3.2f);
	private final Identifier skin;
	private final boolean small;

	private BeastRenderer(EntityRendererProvider.Context context, String name, ModelLayerLocation layer) {
		super(context, new BeastModel(name, context.bakeLayer(layer)), SHADOWS.get(name));
		skin = Bellbreaker.id("textures/entity/" + name + ".png");
		small = !name.equals("bull") && !name.equals("bellwether");
		RenderType eyes = RenderTypes.eyes(Bellbreaker.id("textures/entity/" + name + "_eyes.png"));
		addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return eyes;
			}
		});
	}

	@SuppressWarnings("unchecked")
	public static void register() {
		Map<String, ModelLayerLocation> layers = new HashMap<>();
		Beasts.ALL.forEach((name, type) -> {
			ModelLayerLocation layer = new ModelLayerLocation(Bellbreaker.id(name), "main");
			layers.put(name, layer);
			ModelLayerRegistry.registerModelLayer(layer, () -> BeastModel.layer(name));
			EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, (EntityType<Beast>) (EntityType<?>) type, c -> new BeastRenderer(c, name, layer));
		});
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Beasts.STONE, c -> new ThrownItemRenderer<>(c, 1.6f, false));
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Beast b, State s, float partial) {
		super.extractRenderState(b, s, partial);
		s.act = b.act();
		s.since = b.since(partial);
		s.bite = b.getSwingAnimation(partial);
	}

	/** Many legged things end up on their backs. */
	@Override
	protected float getFlipDegrees() {
		return small ? 180 : 90;
	}


	@Override
	public Identifier getTextureLocation(State s) {
		return skin;
	}
}
