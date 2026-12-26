package dev.onebrain;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** For anyone without the menu. Only plain argument types, so games without the mod understand them. */
final class Commands {
	static final String ONLY_HOST = "Only the host can do that";

	private Commands() {
	}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(literal("onebrain")
				.then(literal("mutiny").executes(c -> say(c.getSource(), withPlayer(c.getSource()))))
				.then(literal("start")
						.executes(c -> say(c.getSource(), start(c.getSource(), 0)))
						.then(argument("players", IntegerArgument.integer(2, 4)).executes(c -> say(c.getSource(), start(c.getSource(), IntegerArgument.getInteger(c, "players"))))))
				.then(literal("stop").executes(c -> say(c.getSource(), act(c.getSource(), "stop"))))
				.then(literal("swap").executes(c -> say(c.getSource(), act(c.getSource(), "swap"))))
				.then(literal("continue").executes(c -> say(c.getSource(), act(c.getSource(), "continue")))));
	}

	private static boolean boss(CommandSourceStack source) {
		return source.getPlayer() == null || Net.boss(source.getPlayer());
	}

	private static String act(CommandSourceStack source, String what) {
		return boss(source) ? Net.act(what) : ONLY_HOST;
	}

	private static String withPlayer(CommandSourceStack source) throws CommandSyntaxException {
		Game game = Game.current();
		return game == null ? "No game is going" : game.mutiny(source.getPlayerOrException());
	}

	/** Takes whoever joined first. */
	private static String start(CommandSourceStack source, int players) throws CommandSyntaxException {
		if (!boss(source)) {
			return ONLY_HOST;
		}
		ServerPlayer body = source.getPlayerOrException();
		Settings settings = Net.kept();
		if (players > 0) {
			settings.players = players;
		}
		List<ServerPlayer> friends = source.getServer().getPlayerList().getPlayers().stream().filter(p -> p != body && !p.isSpectator()).limit(settings.players - 1).toList();
		return Game.start(body, friends, settings);
	}

	private static int say(CommandSourceStack source, String wrong) {
		if (wrong != null) {
			source.sendFailure(Net.wrong(wrong));
			return 0;
		}
		return 1;
	}
}
