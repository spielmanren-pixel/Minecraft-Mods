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
		PayloadTypeRegistry.clientboundPlay().registerLarge(Net.StatsMessage.TYPE, Net.StatsMessage.CODEC, Net.MAX_BYTES);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Net.RecapMessage.TYPE, Net.RecapMessage.CODEC, Net.MAX_BYTES);
		PayloadTypeRegistry.clientboundPlay().register(Net.ReplayMessage.TYPE, Net.ReplayMessage.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Net.Action.TYPE, (message, context) -> {
			if (game != null) game.onAction(context.player(), message.action(), message.data());
		});

		ServerLifecycleEvents.SERVER_STARTING.register(server -> game = new Game(server));
		// Nobody should stay stuck in spectator mode because the server stopped during a replay.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (game != null) game.replays.stop();
			if (game != null) game.wardrobe.clear();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			game = null;
			Moves.forget();
			JOURNAL.close();
		});
		ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> {
			if (game != null) game.save();
		});
		ServerTickEvents.START_SERVER_TICK.register(server -> {
			if (game != null) game.pace.worldBegins();
		});
		ServerTickEvents.END_SERVER_TICK.register(Chest::tick);
		ServerTickEvents.END_SERVER_TICK.register(Moves::tick);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (game != null) game.tick();
		});

		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> JOURNAL.onChunkLoad(level, chunk));
		ServerChunkEvents.CHUNK_UNLOAD.register(JOURNAL::onChunkUnload);
		ServerEntityEvents.ALLOW_LOAD.register((entity, level, reason, fromDisk) -> {
			if (!fromDisk && game != null && entity instanceof net.minecraft.world.entity.item.ItemEntity item && !JOURNAL.isRestoring() && !game.mayDrop(item.getItem())) return false;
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
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (game == null) return true;
			// Stopped from fighting means mobs too, also with arrows.
			if (source.getEntity() instanceof ServerPlayer by && by != entity && game.blocks(by, Limit.FIGHT)) return false;
			if (game.spares(entity, source.getEntity())) return false;
			return !(entity instanceof ServerPlayer player) || game.allowDamage(player, source);
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			return game == null || !(entity instanceof ServerPlayer player) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && game.goesDown(player) || game.allowDeath(player);
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (game != null && entity instanceof ServerPlayer player && taken > 0) game.replays.onHurt(player);
			if (game != null && entity instanceof ServerPlayer player && source.getEntity() instanceof ServerPlayer attacker) game.onHurt(player, attacker, taken);
			if (game != null && entity instanceof net.minecraft.world.entity.Mob && source.getEntity() instanceof ServerPlayer attacker) game.heroes.onMobHurt(attacker, taken);
			if (game != null && entity instanceof ServerPlayer player && source.getEntity() instanceof net.minecraft.world.entity.Mob mob) game.credit(player, mob);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (game != null && entity instanceof ServerPlayer player) game.onDeath(player);
			if (game != null && entity instanceof net.minecraft.world.entity.Mob mob && source.getEntity() instanceof ServerPlayer killer) game.onMobKilled(mob, killer);
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, player, alive) -> {
			if (game != null && !alive) game.onRespawn(player);
		});

		UseItemCallback.EVENT.register((player, level, hand) -> {
			// Buckets pour without clicking a block's side, so they come here too.
			InteractionResult build = player.getItemInHand(hand).getItem() instanceof BucketItem ? refuse(player, Limit.BUILD) : InteractionResult.PASS;
			if (build == InteractionResult.PASS) build = refuse(player, Limit.ITEMS);
			if (build != InteractionResult.PASS) return build;
			return game != null && player instanceof ServerPlayer p && game.onUse(p, player.getItemInHand(hand)) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (game != null && player instanceof ServerPlayer p && refuse(player, null) == InteractionResult.PASS && game.onClick(p, hit.getBlockPos())) return InteractionResult.SUCCESS;
			Boolean says = game != null && player instanceof ServerPlayer p && refuse(player, null) == InteractionResult.PASS ? game.onUseOn(p, hand, hit) : null;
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
			InteractionResult result = refuse(player, entity instanceof Container && !player.isShiftKeyDown() ? Limit.OPEN : null);
			return result == InteractionResult.PASS && game != null && player instanceof ServerPlayer p && game.onMeet(p, entity) ? InteractionResult.SUCCESS : result;
		});
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			InteractionResult result = refuse(player, Limit.BUILD);
			if (result == InteractionResult.PASS && game != null && player instanceof ServerPlayer p) game.onKnock(p, pos);
			return result;
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (game != null && player instanceof ServerPlayer p && refuse(player, null) == InteractionResult.PASS && game.onMeet(p, entity)) return InteractionResult.FAIL;
			return refuse(player, Limit.FIGHT);
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> refuse(player, Limit.BUILD) == InteractionResult.PASS && (game == null || !(player instanceof ServerPlayer p) || game.onBreak(p, pos, state)));
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> game == null || !game.refuses(sender, Limit.CHAT) && !game.events.typed(sender, message.signedContent()) && !game.typed(sender, message.signedContent()) && !game.chatToTeam(sender, message.signedContent()) && !game.watcherChat(sender, message.signedContent()));
		// Someone who's named in chat hears a soft ding, so a call for them isn't lost in a busy fight.
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			if (game != null) game.mentions(sender, message.signedContent());
		});
		// /say and /me are chatting too.
		ServerMessageEvents.ALLOW_COMMAND_MESSAGE.register((message, source, params) -> game == null || !(source.getEntity() instanceof ServerPlayer player) || !game.refuses(player, Limit.CHAT));

		Typed.register();
	}

	/** Whether someone has one of the menu's own pages open, rather than a real chest. */
	public static boolean onPage(ServerPlayer player) {
		return player.containerMenu instanceof Chest;
	}

	/** Whether someone is watching a game, and so hidden from everyone. */
	public static boolean unseen(ServerPlayer player) {
		return game != null && game.unseen(player);
	}

	/** Someone clicked something in the menu for friends. */
	public static void onMenuClick(ServerPlayer player, Identifier id, net.minecraft.nbt.Tag data) {
		if (game != null && id.equals(Menus.CLICK)) game.menus.onClick(player, data);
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
