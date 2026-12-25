package io.github.somethingsoff;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionSet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.hasPermission;
import static net.minecraft.commands.Commands.literal;

/** The host's control panel. Nobody else can use these, or see that they exist. */
public final class Commands {
	private static final String[] HELP = {
			"/1 to /5 [who]: a surprise from that level",
			"/0 [who]: stop and put everything back",
			"/auto on, /auto off: pranks by themselves",
			"/auto every <minutes>: how often, per person",
			"/level <1-5> [who]: how far auto goes, for all or one person",
			"/level climb [who]: back to climbing from 1 to 3",
			"/off [who], /on [who]: leave someone out, or bring them back",
			"/again [who]: repeat the last prank",
			"/kind <kind> <1-5> [who]: pick the sort of prank",
			"/mute <kind>, /unmute <kind>: ban a sort of prank",
			"/find <word>: search the pranks",
			"/prank <name> [who]: run an exact one",
			"/storm <1-5> <seconds> [who]: lots, quickly",
			"/later <1-5> <minutes> [who]: set one up for later",
			"/gerald [who]: a visit from Gerald",
			"/blame <name>: whose name goes on the level 5 title",
			"/history, /status, /quiet: what happened, settings, hide these messages",
	};
	private static final SuggestionProvider<CommandSourceStack> WHO = SuggestionProviders.serverOnly((server, c, b) -> SuggestionContext.suggest(
			Stream.concat(Stream.of("me", "all", "random"), Arrays.stream(server.getPlayerNames())), b));
	private static final SuggestionProvider<CommandSourceStack> KINDS = SuggestionProviders.serverOnly((server, c, b) -> SuggestionContext.suggest(
			Arrays.stream(Kind.values()).map(Kind::key), b));
	private static final SuggestionProvider<CommandSourceStack> PRANKS = SuggestionProviders.serverOnly((server, c, b) -> SuggestionContext.suggest(
			Library.all().stream().map(Prank::id), b));
	private static final Permission HOST = Permission.Atom.create(SomethingsOff.id("host"));
	/** Added to the host's own permissions. In a hosted world, operators don't get it, since friends can be operators. */
	public static final PermissionSet HOST_ONLY = HOST::equals;

	private Commands() {
	}

	@FunctionalInterface
	private interface Run {
		void run(CommandContext<CommandSourceStack> c, List<ServerPlayer> who);
	}

	/** Whoever's world it is. On a separate server, that means operators. */
	public static boolean isHost(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		return server instanceof DedicatedServer ? server.getPlayerList().isOp(p.nameAndId()) : server.isSingleplayerOwner(p.nameAndId());
	}

	private static LiteralArgumentBuilder<CommandSourceStack> host(String name) {
		return literal(name).requires(hasPermission(new PermissionCheck.Require(HOST)));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Integer> level() {
		return argument("level", IntegerArgument.integer(1, 5));
	}

	/** Adds an optional "[who]" to the end of a command. {@code usual} is who it means when left off. */
	private static <T extends com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, T>> T who(T node, String usual, Run run) {
		return node.executes(c -> go(c, usual, run))
				.then(argument("who", StringArgument.word()).suggests(WHO).executes(c -> go(c, StringArgument.getString(c, "who"), run)));
	}

	private static int go(CommandContext<CommandSourceStack> c, String who, Run run) {
		List<ServerPlayer> found = find(c.getSource(), who);
		if (found.isEmpty()) {
			say(c, who.equals("random") ? "Nobody to prank. Everyone is off or dead." : "Can't find " + who + ".");
			return 0;
		}
		run.run(c, found);
		return 1;
	}

	private static List<ServerPlayer> find(CommandSourceStack source, String who) {
		var list = source.getServer().getPlayerList();
		ServerPlayer me = source.getPlayer();
		return switch (who.toLowerCase(Locale.ROOT)) {
			case "me" -> List.of(me);
			case "all" -> List.copyOf(list.getPlayers());
			case "random" -> {
				// A friend if there is one, otherwise the host.
				List<ServerPlayer> can = Director.targets(source.getServer());
				List<ServerPlayer> friends = can.stream().filter(p -> p != me).toList();
				List<ServerPlayer> from = friends.isEmpty() ? can : friends;
				yield from.isEmpty() ? List.of() : List.of(from.get(me.getRandom().nextInt(from.size())));
			}
			default -> {
				ServerPlayer p = list.getPlayer(who);
				yield p == null ? List.of() : List.of(p);
			}
		};
	}

	private static void say(CommandContext<CommandSourceStack> c, String text) {
		c.getSource().sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GRAY), false);
	}

	private static void tell(CommandContext<CommandSourceStack> c, String text) {
		if (Settings.get().tell && c.getSource().getPlayer() != null) {
			Fx.hint(c.getSource().getPlayer(), Component.literal(text).withStyle(ChatFormatting.GRAY));
		}
	}

	private static void surprise(CommandContext<CommandSourceStack> c, int level, Kind kind, List<ServerPlayer> who) {
		for (ServerPlayer p : who) {
			if (!Director.allowed(p)) {
				tell(c, p.getScoreboardName() + " is off (or dead)");
				continue;
			}
			Prank did = Director.surprise(level, kind, p);
			tell(c, did == null ? "Nothing fits " + p.getScoreboardName() + " right now" : p.getScoreboardName() + ": " + did.text());
		}
	}

	private static void clearTitle(ServerPlayer p) {
		Fx.send(p, new ClientboundClearTitlesPacket(true));
	}

	private static String names(List<ServerPlayer> who) {
		return String.join(", ", who.stream().map(ServerPlayer::getScoreboardName).toList());
	}

	private static Kind kind(CommandContext<CommandSourceStack> c) {
		String name = StringArgument.getString(c, "kind");
		for (Kind k : Kind.values()) {
			if (k.key().equals(name.toLowerCase(Locale.ROOT))) {
				return k;
			}
		}
		say(c, "No kind called " + name + ". Try: " + String.join(", ", Arrays.stream(Kind.values()).map(Kind::key).toList()));
		return null;
	}

	private static int save(CommandContext<CommandSourceStack> c, String text) {
		Settings.save();
		say(c, text);
		return 1;
	}

	static void register(CommandDispatcher<CommandSourceStack> d) {
		for (int i = 1; i <= 5; i++) {
			int level = i;
			d.register(who(host("" + i), "random", (c, who) -> surprise(c, level, null, who)));
		}
		d.register(host("0").executes(c -> {
			Sched.cleanUp(null);
			Triggers.clear(null);
			TempMobs.removeAll();
			c.getSource().getServer().getPlayerList().getPlayers().forEach(Commands::clearTitle);
			Fx.hint(c.getSource().getPlayer(), Component.literal("All stopped and put back.").withStyle(ChatFormatting.GRAY));
			return 1;
		}).then(argument("who", StringArgument.word()).suggests(WHO).executes(c -> go(c, StringArgument.getString(c, "who"), (x, who) -> {
			who.forEach(p -> {
				Sched.cleanUp(p.getUUID());
				Triggers.clear(p.getUUID());
				clearTitle(p);
			});
			tell(c, "Put back for " + names(who) + ".");
		}))));

		d.register(host("auto")
				.then(literal("on").executes(c -> {
					Settings.get().auto = true;
					Director.newGaps();
					return save(c, "Auto is on, about every " + Settings.get().minutes + " minutes each.");
				}))
				.then(literal("off").executes(c -> {
					Settings.get().auto = false;
					return save(c, "Auto is off.");
				}))
				.then(literal("every").then(argument("minutes", DoubleArgument.doubleArg(0.1, 120)).executes(c -> {
					Settings.get().minutes = DoubleArgument.getDouble(c, "minutes");
					Director.newGaps();
					return save(c, "Auto: about every " + Settings.get().minutes + " minutes each.");
				}))));

		d.register(host("level")
				.then(level().executes(c -> {
					Settings.get().level = IntegerArgument.getInteger(c, "level");
					Settings.get().levels.clear();
					return save(c, "Auto uses level " + Settings.get().level + " for everyone.");
				}).then(argument("who", StringArgument.word()).suggests(WHO).executes(c -> go(c, StringArgument.getString(c, "who"), (x, who) -> {
					int level = IntegerArgument.getInteger(c, "level");
					who.forEach(p -> Settings.get().levels.put(p.getUUID(), level));
					save(c, "Auto uses level " + level + " for " + names(who) + ".");
				}))))
				.then(literal("climb").executes(c -> {
					Settings.get().level = 0;
					Settings.get().levels.clear();
					return save(c, "Auto climbs from 1 to 3 for everyone.");
				}).then(argument("who", StringArgument.word()).suggests(WHO).executes(c -> go(c, StringArgument.getString(c, "who"), (x, who) -> {
					who.forEach(p -> Settings.get().levels.remove(p.getUUID()));
					save(c, "Back to the usual level for " + names(who) + ".");
				})))));

		d.register(who(host("off"), "all", (c, who) -> {
			who.forEach(p -> {
				Settings.get().off.add(p.getUUID());
				Sched.cleanUp(p.getUUID());
				Triggers.clear(p.getUUID());
			});
			save(c, "Off for " + names(who) + ".");
		}));
		d.register(who(host("on"), "all", (c, who) -> {
			who.forEach(p -> Settings.get().off.remove(p.getUUID()));
			save(c, "On for " + names(who) + ".");
		}));

		d.register(host("again").executes(c -> again(c, null)).then(argument("who", StringArgument.word()).suggests(WHO)
				.executes(c -> again(c, StringArgument.getString(c, "who")))));

		d.register(host("kind").then(argument("kind", StringArgument.word()).suggests(KINDS).then(who(level(), "random", (c, who) -> {
			Kind kind = kind(c);
			if (kind != null) {
				surprise(c, IntegerArgument.getInteger(c, "level"), kind, who);
			}
		}))));
		d.register(host("mute").then(argument("kind", StringArgument.word()).suggests(KINDS).executes(c -> {
			Kind kind = kind(c);
			return kind == null || !Settings.get().mutedKinds.add(kind) ? 0 : save(c, "No more " + kind.key() + " pranks.");
		})));
		d.register(host("unmute").then(argument("kind", StringArgument.word()).suggests(KINDS).executes(c -> {
			Kind kind = kind(c);
			return kind == null || !Settings.get().mutedKinds.remove(kind) ? 0 : save(c, kind.key() + " pranks are back.");
		})));

		d.register(host("find").then(argument("word", StringArgument.greedyString()).executes(c -> {
			String word = StringArgument.getString(c, "word").toLowerCase(Locale.ROOT);
			List<Prank> found = Library.all().stream().filter(p -> p.text().toLowerCase(Locale.ROOT).contains(word) || p.id().contains(word)).toList();
			found.stream().limit(12).forEach(p -> say(c, "[" + p.level() + "] " + p.id() + ": " + p.text()));
			say(c, found.size() + " found" + (found.size() > 12 ? ", showing 12." : "."));
			return found.size();
		})));
		d.register(host("prank").then(who(argument("name", StringArgument.word()).suggests(PRANKS), "random", (c, who) -> {
			Prank prank = Library.get(StringArgument.getString(c, "name"));
			if (prank == null) {
				say(c, "No prank with that name. Try /find.");
			} else {
				who.forEach(p -> tell(c, p.getScoreboardName() + ": " + (Director.run(prank, p) ? prank.text() : "can't do that one right now")));
			}
		})));

		d.register(host("storm").then(level().then(who(argument("seconds", IntegerArgument.integer(1, 120)), "random", (c, who) -> {
			int level = IntegerArgument.getInteger(c, "level");
			int ticks = IntegerArgument.getInteger(c, "seconds") * 20;
			who.forEach(p -> new Ctx(p).repeat(30, ticks, n -> {
				Director.surprise(level, null, n.p);
				return true;
			}));
			tell(c, "Storm on " + names(who));
		}))));
		d.register(host("later").then(level().then(who(argument("minutes", IntegerArgument.integer(1, 180)), "random", (c, who) -> {
			int level = IntegerArgument.getInteger(c, "level");
			int minutes = IntegerArgument.getInteger(c, "minutes");
			who.forEach(p -> new Ctx(p).later(minutes * 1200, n -> Director.surprise(level, null, n.p)));
			tell(c, "In " + minutes + " minutes: " + names(who));
		}))));
		d.register(who(host("gerald"), "random", (c, who) -> {
			for (ServerPlayer p : who) {
				List<Integer> levels = new ArrayList<>(List.of(1, 2, 3, 4));
				java.util.Collections.shuffle(levels);
				Prank did = null;
				for (int level : levels) {
					did = did == null ? Director.surprise(level, Kind.GERALD, p) : did;
				}
				tell(c, did == null ? "Gerald can't reach " + p.getScoreboardName() : p.getScoreboardName() + ": " + did.text());
			}
		}));

		d.register(host("blame").then(argument("name", StringArgument.greedyString()).executes(c -> {
			Settings.get().blameName = StringArgument.getString(c, "name");
			return save(c, "The title will say: OH MY LORD " + Settings.get().blameName.toUpperCase(Locale.ROOT));
		})));
		d.register(host("history").executes(c -> {
			List<Director.Done> log = Director.log();
			say(c, log.isEmpty() ? "Nothing yet." : "Latest first:");
			log.stream().limit(15).forEach(e -> c.getSource().sendSuccess(() -> Director.describe(e), false));
			return log.size();
		}));
		d.register(host("status").executes(c -> {
			Settings s = Settings.get();
			say(c, "Auto " + (s.auto ? "on" : "off") + ", about every " + s.minutes + " minutes. " + Library.all().size() + " pranks loaded."
					+ (s.mutedKinds.isEmpty() ? "" : " Muted: " + s.mutedKinds));
			c.getSource().getServer().getPlayerList().getPlayers().forEach(p -> say(c, p.getScoreboardName() + ": "
					+ (s.off.contains(p.getUUID()) ? "off" : "auto level " + Director.autoLevel(p))));
			return 1;
		}));
		d.register(host("quiet").executes(c -> {
			Settings.get().tell = !Settings.get().tell;
			return save(c, Settings.get().tell ? "I'll tell you what each command did." : "I'll stay quiet about what each command did.");
		}));
		d.register(host("pranks").executes(c -> {
			for (String line : HELP) {
				say(c, line);
			}
			return 1;
		}));
	}

	private static int again(CommandContext<CommandSourceStack> c, String who) {
		List<Director.Done> log = Director.log();
		if (log.isEmpty()) {
			say(c, "Nothing to repeat yet.");
			return 0;
		}
		Director.Done last = log.getFirst();
		return go(c, who == null ? last.who() : who, (x, found) -> found.forEach(p ->
				tell(c, p.getScoreboardName() + ": " + (Director.run(last.prank(), p) ? last.prank().text() : "can't do that one right now"))));
	}
}
