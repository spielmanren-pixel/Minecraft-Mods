package dev.onebrain;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/** Several people, one body. */
public class OneBrain implements ModInitializer {
	public static final String ID = "onebrain";
	public static final Logger LOG = LoggerFactory.getLogger("One Brain");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	public static Path settingsFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("onebrain.json");
	}

	@Override
	public void onInitialize() {
		Net.init();
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> Commands.register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Game game = Game.current();
			if (game != null) {
				game.tick();
			}
		});
		// Everyone gets their own things back before the world is saved for the last time.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			Game game = Game.current();
			if (game != null) {
				game.stop(null);
			}
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof ServerPlayer player && Game.isBody(player)) {
				Game.current().onHurt(player, source, taken);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			Game game = Game.current();
			if (game == null) {
				return;
			}
			if (entity instanceof ServerPlayer player && Game.isBody(player)) {
				game.onDeath(source);
			} else if (entity instanceof EnderDragon) {
				game.onDragonDead();
			}
		});
	}
}
