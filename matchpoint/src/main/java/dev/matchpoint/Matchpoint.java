package dev.matchpoint;

import com.mojang.brigadier.Command;
import net.minecraft.commands.arguments.IntegerArgument;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Matchpoint implements ModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("matchpoint");
	public static final WorldJournal JOURNAL = new WorldJournal();
	/** The running world's game, or null when no world is open. */
	private static volatile Game game;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("matchpoint", path);
	}

	public static Game game() {
		return game;
	}

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.serverboundPlay().registerLarge(Net.Action.TYPE, Net.Action.CODEC, Net.MAX_BYTES);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Net.StateMessage.TYPE, Net.StateMessage.CODEC, Net.MAX_BYTES);
		ServerPlayNetworking.registerGlobalReceiver(Net.Action.TYPE, (message, context) -> {
			if (game != null) game.onAction(context.player(), message.action(), message.data());
		});

		ServerLifecycleEvents.SERVER_STARTING.register(server -> game = new Game(server));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			game = null;
			JOURNAL.close();
		});
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> {
			if (game != null) game.save();
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (game != null) game.tick();
		});

		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> JOURNAL.onChunkLoad(level, chunk));
		ServerChunkEvents.CHUNK_UNLOAD.register(JOURNAL::onChunkUnload);
		ServerEntityEvents.ALLOW_LOAD.register((entity, level, reason, fromDisk) -> {
			if (!fromDisk && game != null && !JOURNAL.isRestoring() && !JOURNAL.isKnownOriginal(entity.getUUID()) && !game.mayMobJoin(entity)) return false;
			return JOURNAL.onEntityJoining(entity, level, reason, fromDisk);
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> JOURNAL.onEntityLoaded(entity));
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> JOURNAL.onEntityLeft(entity));

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (game != null) game.onJoin(handler.player);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			if (game != null) game.onLeave(handler.player);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
			game == null || !(entity instanceof ServerPlayer player) || game.allowDamage(player, source));
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (game != null && entity instanceof ServerPlayer player) game.beforeDeath(player);
			return true;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (game != null && entity instanceof ServerPlayer player && source.getEntity() instanceof ServerPlayer attacker) game.onHurt(player, attacker, taken);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (game != null && entity instanceof ServerPlayer player) game.onDeath(player);
			if (game != null && entity instanceof net.minecraft.world.entity.Mob mob && source.getEntity() instanceof ServerPlayer killer) game.onMobKilled(mob, killer);
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> {
			if (game != null && !alive) game.onRespawn(player);
		});

		UseItemCallback.EVENT.register((player, level, hand) -> blockIfFrozen(player));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> blockIfFrozen(player));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> blockIfFrozen(player));
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> blockIfFrozen(player));
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> blockIfFrozen(player));

		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("loadout")
			.then(Commands.argument("number", IntegerArgument.integer(1, 1000)).executes(c -> {
				String problem = game == null ? null : game.chooseLoadout(c.getSource().getPlayerOrException(), IntegerArgument.getInteger(c, "number"));
				if (problem != null) c.getSource().sendFailure(Component.literal(problem));
				return Command.SINGLE_SUCCESS;
			}))));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("mapvote")
			.then(Commands.argument("number", IntegerArgument.integer(1, 100)).executes(c -> {
				String problem = game == null ? null : game.vote(c.getSource().getPlayerOrException(), IntegerArgument.getInteger(c, "number"));
				if (problem != null) c.getSource().sendFailure(Component.literal(problem));
				return Command.SINGLE_SUCCESS;
			}))));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("records").executes(c -> {
			if (game != null) game.tellRecords(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})));
		// Open to everyone, or friends would be asked to confirm it. The menu itself checks who may use it.
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("matchpoint").executes(c -> {
			if (game != null) game.menus.open(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("ready").executes(c -> {
			String problem = game == null ? null : game.markReady(c.getSource().getPlayerOrException());
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		})));
	}

	/** Someone clicked something in the menu for friends. */
	public static void onMenuClick(ServerPlayer player, Identifier id, net.minecraft.nbt.Tag data) {
		if (game != null && id.equals(Menus.CLICK)) game.menus.onClick(player, data);
	}

	private static InteractionResult blockIfFrozen(Player player) {
		return player instanceof ServerPlayer && game != null && game.handsTied(player) ? InteractionResult.FAIL : InteractionResult.PASS;
	}
}
