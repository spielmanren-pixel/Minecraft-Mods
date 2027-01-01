package dev.matchpoint;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Matchpoint implements ModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("matchpoint");
	public static final WorldJournal JOURNAL = new WorldJournal();
	/** The running world's game, or null when no world is open. */
	private static volatile Game game;

	private static java.util.Optional<net.minecraft.network.protocol.status.ServerStatus.Favicon> favicon;

	/** The picture next to a world in the list of servers. */
	public static java.util.Optional<net.minecraft.network.protocol.status.ServerStatus.Favicon> favicon() {
		if (favicon == null) try (var in = Matchpoint.class.getResourceAsStream("/assets/matchpoint/server.png")) {
			favicon = in == null ? java.util.Optional.empty() : java.util.Optional.of(new net.minecraft.network.protocol.status.ServerStatus.Favicon(in.readAllBytes()));
		} catch (java.io.IOException e) {
			favicon = java.util.Optional.empty();
		}
		return favicon;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("matchpoint", path);
	}

	public static Game game() {
		return game;
	}

	@Override
	public void onInitialize() {
		ProbeServer.start();
		PayloadTypeRegistry.serverboundPlay().registerLarge(Net.Action.TYPE, Net.Action.CODEC, Net.MAX_BYTES);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Net.StateMessage.TYPE, Net.StateMessage.CODEC, Net.MAX_BYTES);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Net.StatsMessage.TYPE, Net.StatsMessage.CODEC, Net.MAX_BYTES);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Net.RecapMessage.TYPE, Net.RecapMessage.CODEC, Net.MAX_BYTES);
		PayloadTypeRegistry.clientboundPlay().register(Net.ReplayMessage.TYPE, Net.ReplayMessage.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Net.FlightMessage.TYPE, Net.FlightMessage.CODEC);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Net.SoundsMessage.TYPE, Net.SoundsMessage.CODEC, Net.MAX_BYTES);
		ServerPlayNetworking.registerGlobalReceiver(Net.Action.TYPE, (message, context) -> {
			if (game != null) Guard.run("the panel asked for " + message.action(), () -> game.onAction(context.player(), message.action(), message.data()));
		});

		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			game = new Game(server);
			Blueprints.lobby();
		});
		// Nobody should stay stuck in spectator mode because the server stopped during a replay.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (game != null) Guard.run("closing the world", () -> {
				game.replays.stop();
				game.replays.settle();
				game.closing();
			});
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			game = null;
			Guard.forget();
			Moves.forget();
			JOURNAL.close();
		});
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> {
			if (game != null) Guard.run("saving", game::save);
		});
		ServerTickEvents.START_SERVER_TICK.register(server -> {
			if (game != null) Guard.run("measuring the speed", game.pace::worldBegins);
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> Guard.run("a page that moves", () -> Chest.tick(server)));
		ServerTickEvents.END_SERVER_TICK.register(server -> Guard.run("words that move", () -> Moves.tick(server)));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (game != null) Guard.tick(game);
		});

		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> JOURNAL.onChunkLoad(level, chunk));
		ServerChunkEvents.CHUNK_UNLOAD.register(JOURNAL::onChunkUnload);
		ServerEntityEvents.ALLOW_LOAD.register((entity, level, reason, fromDisk) -> {
			if (!fromDisk && game != null && !JOURNAL.isRestoring() && !Guard.ask("something new in the world", true, () -> (!(entity instanceof net.minecraft.world.entity.item.ItemEntity item) || game.mayDrop(item.getItem())) && (JOURNAL.isKnownOriginal(entity.getUUID()) || game.mayMobJoin(entity, reason)))) return false;
			return JOURNAL.onEntityJoining(entity, level, reason, fromDisk);
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> JOURNAL.onEntityLoaded(entity));
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> JOURNAL.onEntityLeft(entity));

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (game != null) Guard.run("someone joined", () -> game.onJoin(handler.player));
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			if (game != null) Guard.run("someone left", () -> game.onLeave(handler.player));
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> game == null || Guard.ask("a hit", true, () -> {
			// Stopped from fighting means mobs too, also with arrows.
			if (source.getEntity() instanceof ServerPlayer by && by != entity && game.blocks(by, Limit.FIGHT)) return false;
			if (game.spares(entity, source.getEntity())) return false;
			return !(entity instanceof ServerPlayer player) || game.allowDamage(player, source);
		}));
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> game == null || !(entity instanceof ServerPlayer player)
			|| Guard.ask("a last hit", true, () -> source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && game.goesDown(player) || game.allowDeath(player)));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (game != null) Guard.run("after a hit", () -> {
				if (entity instanceof ServerPlayer player) {
					if (taken > 0) game.replays.onHurt(player);
					if (source.getEntity() instanceof ServerPlayer attacker) game.onHurt(player, attacker, taken);
					if (source.getEntity() instanceof net.minecraft.world.entity.Mob mob) game.credit(player, mob);
				} else if (entity instanceof net.minecraft.world.entity.Mob && source.getEntity() instanceof ServerPlayer attacker) game.heroes.onMobHurt(attacker, taken);
			});
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (game != null) Guard.run("a death", () -> {
				if (entity instanceof ServerPlayer player) game.onDeath(player);
				else if (entity instanceof net.minecraft.world.entity.Mob mob && source.getEntity() instanceof ServerPlayer killer) game.onMobKilled(mob, killer);
			});
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> {
			if (game != null && !alive) Guard.run("a respawn", () -> game.onRespawn(player));
		});

		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (goesOn(player, hand)) return InteractionResult.SUCCESS;
			// Buckets pour without clicking a block's side, so they come here too.
			InteractionResult build = player.getItemInHand(hand).getItem() instanceof BucketItem ? refuse(player, Limit.BUILD) : InteractionResult.PASS;
			if (build == InteractionResult.PASS) build = refuse(player, Limit.ITEMS);
			if (build != InteractionResult.PASS) return build;
			return game != null && player instanceof ServerPlayer p && Guard.ask("using something", false, () -> game.onUse(p, player.getItemInHand(hand))) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (goesOn(player, hand)) return InteractionResult.SUCCESS;
			if (game != null && player instanceof ServerPlayer p && refuse(player, null) == InteractionResult.PASS && Guard.ask("a click", false, () -> game.onClick(p, hit.getBlockPos()))) return InteractionResult.SUCCESS;
			Boolean says = game != null && player instanceof ServerPlayer p && refuse(player, null) == InteractionResult.PASS ? Guard.ask("using something on a block", (Boolean) null, () -> game.onUseOn(p, hand, hit)) : null;
			if (says != null) return says ? InteractionResult.SUCCESS : InteractionResult.FAIL;
			Item held = player.getItemInHand(hand).getItem();
			// Clicking a chest opens it, unless sneaking, even with a block in hand.
			// An ender chest isn't a container in the world, but it opens like one.
			boolean opens = (level.getBlockEntity(hit.getBlockPos()) instanceof Container || level.getBlockState(hit.getBlockPos()).getBlock() instanceof EnderChestBlock) && !player.isShiftKeyDown();
			if (opens) return refuse(player, Limit.OPEN);
			return held instanceof BlockItem || held instanceof BucketItem || held instanceof FlintAndSteelItem ? refuse(player, Limit.BUILD) : refuse(player, null);
		});
		// Chest minecarts and boats with chests are containers too.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (goesOn(player, hand)) return InteractionResult.SUCCESS;
			InteractionResult result = refuse(player, entity instanceof Container && !player.isShiftKeyDown() ? Limit.OPEN : null);
			return result == InteractionResult.PASS && game != null && player instanceof ServerPlayer p && Guard.ask("clicking someone", false, () -> game.onMeet(p, entity)) ? InteractionResult.SUCCESS : result;
		});
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			InteractionResult result = refuse(player, Limit.BUILD);
			if (result == InteractionResult.PASS && game != null && player instanceof ServerPlayer p) Guard.run("hitting a block", () -> game.onKnock(p, pos));
			return result;
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (game != null && player instanceof ServerPlayer p && refuse(player, null) == InteractionResult.PASS && Guard.ask("hitting someone", false, () -> game.onMeet(p, entity))) return InteractionResult.FAIL;
			return refuse(player, Limit.FIGHT);
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> refuse(player, Limit.BUILD) == InteractionResult.PASS && (game == null || !(player instanceof ServerPlayer p) || Guard.ask("breaking a block", true, () -> game.onBreak(p, pos, state))));
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> game == null || Guard.ask("a chat message", true, () -> !game.refuses(sender, Limit.CHAT) && !game.typed(sender, message.signedContent()) && !game.chatToTeam(sender, message.signedContent()) && !game.watcherChat(sender, message.signedContent())));
		// Someone who's named in chat hears a soft ding, so a call for them isn't lost in a busy fight.
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			if (game != null) Guard.run("a name in chat", () -> game.mentions(sender, message.signedContent()));
		});
		// /say and /me are chatting too.
		ServerMessageEvents.ALLOW_COMMAND_MESSAGE.register((message, source, params) -> game == null || !(source.getEntity() instanceof ServerPlayer player) || !game.refuses(player, Limit.CHAT));

		Typed.register();
	}

	/** Whether someone has one of the menu's own pages open, rather than a real chest. */
	public static boolean onPage(ServerPlayer player) {
		return player.containerMenu instanceof Chest;
	}

	/** Someone who's looking at how they went down doesn't see who's there now. */
	public static boolean hidden(net.minecraft.world.entity.Entity what, ServerPlayer from) {
		return game != null && (game.killCam.hides(what, from) || game.replays.hides(what, from));
	}

	/** Whether someone is watching a game, and so hidden from everyone. */
	public static boolean unseen(ServerPlayer player) {
		return game != null && game.unseen(player);
	}

	/** Someone clicked something in the menu for friends. */
	public static void onMenuClick(ServerPlayer player, Identifier id, net.minecraft.nbt.Tag data) {
		if (game != null && id.equals(Menus.CLICK)) Guard.run("a click in the menu", () -> game.menus.onClick(player, data));
	}

	/** The owner's item for going on to the next test works anywhere, also when nothing else does. */
	private static boolean goesOn(Player player, net.minecraft.world.InteractionHand hand) {
		return game != null && player instanceof ServerPlayer p && Walkthrough.is(player.getItemInHand(hand)) && Guard.ask("going on to the next test", true, () -> game.goesOn(p));
	}

	/** Frozen players and the countdown stop everything. The owner can also stop someone from one thing. */
	private static InteractionResult refuse(Player player, Limit limit) {
		if (!(player instanceof ServerPlayer) || game == null) return InteractionResult.PASS;
		if (!game.handsTied(player) && (limit == null || !game.blocks(player, limit))) return InteractionResult.PASS;
		if (limit != null && !game.handsTied(player)) game.refuses(player, limit);
		// The game already took one away on their screen. Show them what they really have.
		((ServerPlayer) player).containerMenu.sendAllDataToRemote();
		return InteractionResult.FAIL;
	}
}
