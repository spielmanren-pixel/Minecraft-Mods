package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Luck picks the next game. A row of games runs past for everybody at once, with the mod or without it, slower and
 * slower, and whatever stops in the middle starts by itself.
 */
final class Wheel {
	private static final String TITLE = "What's next?";
	/** How many games go past before it stops. */
	private static final int LONG = 38;
	private static final int MIDDLE = 4;

	private final Game game;
	private final List<Mode> reel = new ArrayList<>();
	private UUID by;
	private int at, wait, done;
	/** The one before, so the same game doesn't come twice in a row. */
	private Settings.Goal last;
	private final Consumer<Chest> page = this::draw;

	Wheel(Game game) {
		this.game = game;
	}

	boolean on() {
		return !reel.isEmpty();
	}

	/** Lets it spin for everyone. Gives back what went wrong, or null. */
	String spin(ServerPlayer p) {
		if (on()) {
			Chest.open(p, TITLE, page);
			return null;
		}
		if (game.phase() != Phase.IDLE && game.phase() != Phase.ENDED || game.night != null || game.isBetweenRounds() || game.replaying() || game.poll.open()) return "You can do that after this game.";
		game.menus.begin(p);
		if (!game.menus.mayChange(p) || !game.menus.mayStart(p)) return "Only players who can start games can do that.";
		int here = (int) game.bots.people().stream().filter(game::plays).count() + game.bots.wanted(game.menus.settingsOf(p));
		List<Mode> fits = new ArrayList<>(Mode.ALL.stream().filter(m -> m.goal() != Settings.Goal.RANDOM && m.goal() != last && m.least() <= Math.max(1, here)).toList());
		if (fits.isEmpty()) return "There's no game for this many players.";
		while (reel.size() < LONG + 9) {
			java.util.Collections.shuffle(fits);
			// The same one twice next to each other would look like it got stuck.
			if (fits.size() > 1 && !reel.isEmpty() && reel.getLast() == fits.getFirst()) fits.add(fits.removeFirst());
			reel.addAll(fits);
		}
		by = p.getUUID();
		at = 0;
		wait = 6;
		done = 0;
		game.broadcast(Component.literal(p.getPlainTextName() + " lets luck decide what's next...").withStyle(ChatFormatting.LIGHT_PURPLE));
		for (ServerPlayer o : List.copyOf(game.server.getPlayerList().getPlayers())) if (!Bots.is(o) && o.isAlive()) Chest.open(o, TITLE, page);
		return null;
	}

	boolean stopped() {
		return done > 0;
	}

	Mode won() {
		return reel.get(at + MIDDLE);
	}

	void tick() {
		if (!on()) return;
		if (game.phase() != Phase.IDLE && game.phase() != Phase.ENDED) {
			close();
			return;
		}
		if (done > 0) {
			if (--done == 0) go();
			return;
		}
		if (--wait > 0) return;
		at++;
		double through = at / (double) LONG;
		wait = 1 + (int) Math.round(Math.pow(through, 4) * 11);
		if (at < LONG) game.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2f + (float) through * 0.6f);
		else {
			done = 60;
			last = won().goal();
			game.title(Component.literal(won().label() + "!").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), Component.literal(won().line()).withStyle(ChatFormatting.GRAY), 50);
			game.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1.4f);
		}
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) Chest.redraw(p, page);
	}

	private void draw(Chest page) {
		if (!on()) {
			page.put(22, Chest.picture("clock", Chest.text("It has stopped", ChatFormatting.WHITE), List.of()), (Runnable) null);
			return;
		}
		boolean over = done > 0;
		String glow = over ? "lime" : at % 2 == 0 ? "light_blue" : "cyan";
		for (int row : new int[] {1, 3}) for (int i = 0; i < 9; i++) page.pane(row * 9 + i, i == MIDDLE ? over ? "lime" : "yellow" : over ? "green" : glow);
		for (int i = 0; i < 9; i++) {
			Mode m = reel.get(at + i);
			ItemStack picture = Chest.picture(m.icon(), Component.literal(m.label()).withStyle(i == MIDDLE && over ? ChatFormatting.GREEN : ChatFormatting.AQUA, ChatFormatting.BOLD), over && i == MIDDLE ? Chest.hint(m.line()) : List.of());
			if (!over || i == MIDDLE) page.put(18 + i, over ? Chest.shining(picture) : picture, (Runnable) null);
			else page.pane(18 + i, "black");
		}
	}

	private void close() {
		reel.clear();
		for (ServerPlayer p : List.copyOf(game.server.getPlayerList().getPlayers())) if (Chest.titled(p, TITLE)) p.closeContainer();
	}

	private void go() {
		Mode won = won();
		close();
		game.poll.launch(by, p -> game.menus.replace(p, Mode.pick(game.menus.settingsOf(p), won.goal())));
	}
}
