package io.github.somethingsoff;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs only on the host's side. It adds nothing to the game's registries, so friends can join without having the mod.
 */
public class SomethingsOff implements ModInitializer {
	public static final String ID = "somethingsoff";
	private static final Logger LOG = LoggerFactory.getLogger(ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	/** Without the Minecraft version on the end. */
	public static String version() {
		return FabricLoader.getInstance().getModContainer(ID).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?").split("\\+")[0];
	}

	static void failed(String what, Throwable e) {
		LOG.warn("Problem with {}", what, e);
		failures++;
	}

	/** How many things have gone wrong, for the tests. */
	public static int failures;

	@Override
	public void onInitialize() {
		Settings.load();
		Triggers.register();
		TempMobs.register();
		Real.register();
		Safe.register();
		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> Commands.register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Sched.tick();
			Real.tick(server);
			server.getPlayerList().getPlayers().forEach(Triggers::tick);
			Director.tick(server);
		});
		// Items don't have their details until a world opens.
		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			Library.load();
			Real.load(server);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			Sched.cleanUp(null);
			TempMobs.removeAll();
			Real.save(server);
			Real.reset();
			Triggers.reset();
			Safe.reset();
			Director.reset();
			Settings.save();
		});
	}
}
