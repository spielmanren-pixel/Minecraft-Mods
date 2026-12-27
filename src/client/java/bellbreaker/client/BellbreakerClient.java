package bellbreaker.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import bellbreaker.Net;
import bellbreaker.client.game.Game;
import bellbreaker.client.home.BeastRenderer;
import bellbreaker.client.home.Farewell;
import bellbreaker.client.home.Mood;
import bellbreaker.client.render.Renderer;
import bellbreaker.client.world.Baked;

public final class BellbreakerClient implements ClientModInitializer {
	/** Starts sculpting the canyon on background threads, so it is ready by the time a world opens. */
	public static void warmUp() {
		Baked.start();
		Renderer.preload();
	}

	@Override
	public void onInitializeClient() {
		BeastRenderer.register();
		ClientTickEvents.END_CLIENT_TICK.register(Game::tick);
		ClientTickEvents.END_CLIENT_TICK.register(Farewell::tick);
		ClientTickEvents.END_CLIENT_TICK.register(Mood::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(Farewell::draw);
		LevelRenderEvents.COLLECT_SUBMITS.register(Mood::draw);
		ClientPlayNetworking.registerGlobalReceiver(Net.Mood.TYPE, (p, c) -> Mood.set(p));
		ClientPlayNetworking.registerGlobalReceiver(Net.Sync.TYPE, (p, c) -> with(g -> g.sync(p)));
		ClientPlayNetworking.registerGlobalReceiver(Net.Pose.TYPE, (p, c) -> with(g -> g.pose(p)));
		ClientPlayNetworking.registerGlobalReceiver(Net.Creatures.TYPE, (p, c) -> with(g -> g.creatures(p)));
		ClientPlayNetworking.registerGlobalReceiver(Net.Act.TYPE, (p, c) -> with(g -> g.act(p)));
	}

	private static void with(java.util.function.Consumer<Game> action) {
		Game g = Game.get();
		if (g != null) action.accept(g);
	}
}
