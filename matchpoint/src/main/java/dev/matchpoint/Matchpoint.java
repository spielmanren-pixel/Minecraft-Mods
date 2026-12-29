package dev.matchpoint;

import com.mojang.brigadier.Command;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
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
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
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
		ServerPlayNetworking.registerGlobalReceiver(Net.Action.TYPE, (message, context) -> {
			if (game != null) game.onAction(context.player(), message.action(), message.data());
		});

		ServerLifecycleEvents.SERVER_STARTING.register(server -> game = new Game(server));
		// Nobody should stay stuck in spectator mode because the server stopped during a replay.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (game != null) game.replays.stop();
		});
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
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (game == null) return true;
			// Stopped from fighting means mobs too, also with arrows.
			if (source.getEntity() instanceof ServerPlayer by && by != entity && game.blocks(by, Limit.FIGHT)) return false;
			return !(entity instanceof ServerPlayer player) || game.allowDamage(player, source);
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (game != null && entity instanceof ServerPlayer player) game.beforeDeath(player);
			return true;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (game != null && entity instanceof ServerPlayer player && taken > 0) game.replays.onHurt(player);
			if (game != null && entity instanceof ServerPlayer player && source.getEntity() instanceof ServerPlayer attacker) game.onHurt(player, attacker, taken);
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
			return build != InteractionResult.PASS ? build : refuse(player, Limit.ITEMS);
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			Item held = player.getItemInHand(hand).getItem();
			// Clicking a chest opens it, unless sneaking, even with a block in hand.
			// An ender chest isn't a container in the world, but it opens like one.
			boolean opens = (level.getBlockEntity(hit.getBlockPos()) instanceof Container || level.getBlockState(hit.getBlockPos()).getBlock() instanceof EnderChestBlock) && !player.isShiftKeyDown();
			if (opens) return refuse(player, Limit.OPEN);
			return held instanceof BlockItem || held instanceof BucketItem || held instanceof FlintAndSteelItem ? refuse(player, Limit.BUILD) : refuse(player, null);
		});
		// Chest minecarts and boats with chests are containers too.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> refuse(player, entity instanceof Container && !player.isShiftKeyDown() ? Limit.OPEN : null));
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> refuse(player, Limit.BUILD));
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> refuse(player, Limit.FIGHT));
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> refuse(player, Limit.BUILD) == InteractionResult.PASS);
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> game == null || !game.refuses(sender, Limit.CHAT) && !game.chatToTeam(sender, message.signedContent()) && !game.watcherChat(sender, message.signedContent()));
		// Someone who's named in chat hears a soft ding, so a call for them isn't lost in a busy fight.
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> {
			if (game != null) game.mentions(sender, message.signedContent());
		});
		// /say and /me are chatting too.
		ServerMessageEvents.ALLOW_COMMAND_MESSAGE.register((message, source, params) -> game == null || !(source.getEntity() instanceof ServerPlayer player) || !game.refuses(player, Limit.CHAT));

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
		}).then(Commands.literal("help").executes(c -> {
			if (game != null) game.help(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("how").executes(c -> {
			if (game != null) game.tellHow(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("me").executes(c -> {
			if (game != null) game.menus.me(c.getSource().getPlayerOrException(), new String[] {"me"});
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("round").executes(c -> {
			if (game != null) game.tellRound(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("sameitems").executes(c -> {
			String problem = game == null ? null : game.sameItems(c.getSource().getPlayerOrException());
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("powers").executes(c -> {
			String problem = game == null ? null : game.openPowers(c.getSource().getPlayerOrException(), null);
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		}).then(Commands.argument("player", StringArgument.word()).executes(c -> {
			String problem = game == null ? null : game.openPowers(c.getSource().getPlayerOrException(), StringArgument.getString(c, "player"));
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		}))).then(Commands.literal("twists").executes(c -> {
			if (game != null) game.tellTwists(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("gg").executes(c -> {
			String problem = game == null ? null : game.sayGg(c.getSource().getPlayerOrException());
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("sitout").executes(c -> {
			if (game != null) game.toggleSitOut(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		}).then(Commands.argument("player", StringArgument.word()).executes(c -> {
			String problem = game == null ? null : game.sitOutOther(c.getSource().getPlayerOrException(), StringArgument.getString(c, "player"));
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		}))).then(Commands.literal("who").executes(c -> {
			if (game != null) game.tellWho(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("stats").executes(c -> {
			if (game != null) game.tellRecords(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		}).then(Commands.argument("name", StringArgument.word()).executes(c -> {
			if (game != null) game.tellStats(c.getSource().getPlayerOrException(), StringArgument.getString(c, "name"));
			return Command.SINGLE_SUCCESS;
		}))).then(Commands.literal("owner").executes(c -> {
			if (game != null) game.tellOwner(c.getSource());
			return Command.SINGLE_SUCCESS;
		}).then(Commands.argument("player", StringArgument.word()).executes(c -> {
			if (game != null) game.handOver(c.getSource(), StringArgument.getString(c, "player"));
			return Command.SINGLE_SUCCESS;
		})))));
		// A short name for the menu.
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("mp").executes(c -> {
			if (game != null) game.menus.open(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		}).then(Commands.literal("how").executes(c -> {
			if (game != null) game.tellHow(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("me").executes(c -> {
			if (game != null) game.menus.me(c.getSource().getPlayerOrException(), new String[] {"me"});
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("round").executes(c -> {
			if (game != null) game.tellRound(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("sameitems").executes(c -> {
			String problem = game == null ? null : game.sameItems(c.getSource().getPlayerOrException());
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("powers").executes(c -> {
			String problem = game == null ? null : game.openPowers(c.getSource().getPlayerOrException(), null);
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		}).then(Commands.argument("player", StringArgument.word()).executes(c -> {
			String problem = game == null ? null : game.openPowers(c.getSource().getPlayerOrException(), StringArgument.getString(c, "player"));
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		}))).then(Commands.literal("twists").executes(c -> {
			if (game != null) game.tellTwists(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("gg").executes(c -> {
			String problem = game == null ? null : game.sayGg(c.getSource().getPlayerOrException());
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("sitout").executes(c -> {
			if (game != null) game.toggleSitOut(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		}).then(Commands.argument("player", StringArgument.word()).executes(c -> {
			String problem = game == null ? null : game.sitOutOther(c.getSource().getPlayerOrException(), StringArgument.getString(c, "player"));
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		}))).then(Commands.literal("who").executes(c -> {
			if (game != null) game.tellWho(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("stats").executes(c -> {
			if (game != null) game.tellRecords(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		}).then(Commands.argument("name", StringArgument.word()).executes(c -> {
			if (game != null) game.tellStats(c.getSource().getPlayerOrException(), StringArgument.getString(c, "name"));
			return Command.SINGLE_SUCCESS;
		}))).then(Commands.literal("join").executes(c -> {
			String problem = game == null ? null : game.askToJoin(c.getSource().getPlayerOrException());
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("putin").then(Commands.argument("player", StringArgument.word()).executes(c -> {
			String problem = game == null ? null : game.ownerCommand(c.getSource().getPlayerOrException(), "putin", StringArgument.getString(c, "player"));
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		}))).then(Commands.argument("action", StringArgument.word()).executes(c -> {
			String problem = game == null ? null : game.ownerCommand(c.getSource().getPlayerOrException(), StringArgument.getString(c, "action"), "");
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		})).then(Commands.literal("help").executes(c -> {
			if (game != null) game.help(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		}))));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("bet")
			.then(Commands.argument("player", StringArgument.word()).executes(c -> {
				String problem = game == null ? null : game.bet(c.getSource().getPlayerOrException(), StringArgument.getString(c, "player"));
				if (problem != null) c.getSource().sendFailure(Component.literal(problem));
				return Command.SINGLE_SUCCESS;
			}))));
		// The replay controls, for an owner without the mod.
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("replay").executes(c -> {
			ServerPlayer player = c.getSource().getPlayerOrException();
			if (game == null) return Command.SINGLE_SUCCESS;
			if (game.mayControl(player)) game.replays.open(player, null);
			else c.getSource().sendFailure(Component.literal("Only the owner can show replays."));
			return Command.SINGLE_SUCCESS;
		})));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("quiet").executes(c -> {
			if (game != null) game.toggleQuiet(c.getSource().getPlayerOrException());
			return Command.SINGLE_SUCCESS;
		})));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("here").executes(c -> {
			String problem = game == null ? "Matchpoint isn't running." : game.shareSpot(c.getSource().getPlayerOrException());
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		})));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("watch").executes(c -> {
				String problem = game == null ? "Matchpoint isn't running." : game.watchList(c.getSource().getPlayerOrException());
				if (problem != null) c.getSource().sendFailure(Component.literal(problem));
				return Command.SINGLE_SUCCESS;
			})
			.then(Commands.literal("next").executes(c -> {
				String problem = game == null ? "Matchpoint isn't running." : game.watchNext(c.getSource().getPlayerOrException());
				if (problem != null) c.getSource().sendFailure(Component.literal(problem));
				return Command.SINGLE_SUCCESS;
			}))
			.then(Commands.literal("best").executes(c -> {
				String problem = game == null ? "Matchpoint isn't running." : game.watchBest(c.getSource().getPlayerOrException());
				if (problem != null) c.getSource().sendFailure(Component.literal(problem));
				return Command.SINGLE_SUCCESS;
			}))
			.then(Commands.literal("free").executes(c -> {
				String problem = game == null ? "Matchpoint isn't running." : game.watchFree(c.getSource().getPlayerOrException());
				if (problem != null) c.getSource().sendFailure(Component.literal(problem));
				return Command.SINGLE_SUCCESS;
			}))
			.then(Commands.argument("player", StringArgument.word()).executes(c -> {
				String problem = game == null ? "Matchpoint isn't running." : game.watch(c.getSource().getPlayerOrException(), StringArgument.getString(c, "player"));
				if (problem != null) c.getSource().sendFailure(Component.literal(problem));
				return Command.SINGLE_SUCCESS;
			}))));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("again").executes(c -> {
			String problem = game == null ? null : game.rematch(c.getSource().getPlayerOrException());
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		}).then(Commands.literal("now").executes(c -> {
			String problem = game == null ? null : game.rematchNow(c.getSource().getPlayerOrException());
			if (problem != null) c.getSource().sendFailure(Component.literal(problem));
			return Command.SINGLE_SUCCESS;
		}))));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("t").executes(c -> {
				if (game != null) game.toggleTeamChat(c.getSource().getPlayerOrException());
				return Command.SINGLE_SUCCESS;
			})
			.then(Commands.argument("message", StringArgument.greedyString()).executes(c -> {
				String problem = game == null ? null : game.teamChat(c.getSource().getPlayerOrException(), StringArgument.getString(c, "message"));
				if (problem != null) c.getSource().sendFailure(Component.literal(problem));
				return Command.SINGLE_SUCCESS;
			}))));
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
