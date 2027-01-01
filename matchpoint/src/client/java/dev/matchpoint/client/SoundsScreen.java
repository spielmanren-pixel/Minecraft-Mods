package dev.matchpoint.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.matchpoint.Noise;
import dev.matchpoint.Settings;
import dev.matchpoint.State;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** The sounds of the game on the left, the owner's own on the right. Choose one of those, then click on what it should be heard for. */
final class SoundsScreen extends Sheet {
	private static final int GAP = 5, ROW = 24;

	private final String target;
	/** The one that's chosen, kept between openings. */
	private static String chosen;
	private static String find = "";
	private final List<AbstractWidget> changing = new ArrayList<>();
	private Scroller sounds, mine;
	private Recorder recorder;
	private Still.Words line;
	private String shown = "", says = "", called;
	private int ticks, side, split;

	SoundsScreen(PowersScreen parent, String target) {
		super(parent, target.equals(PowersScreen.ALL) ? "Swap sounds for everyone" : "Swap sounds for " + name(target));
		this.target = target;
		SoundFiles.look();
	}

	private static String name(String id) {
		return MatchpointClient.state.players.stream().filter(p -> p.id().equals(id)).map(State.PlayerInfo::name).findFirst().orElse("someone");
	}

	/** Everyone it's for. */
	private List<State.PlayerInfo> who() {
		return MatchpointClient.state.players.stream().filter(p -> target.equals(PowersScreen.ALL) ? !p.owner : p.id().equals(target)).toList();
	}

	/** What all of them hear now, by the name of the sound. */
	private Map<String, String> now() {
		List<State.PlayerInfo> who = who().stream().filter(p -> p.hears).toList();
		if (who.isEmpty()) return Map.of();
		Map<String, String> all = new HashMap<>(who.getFirst().sounds);
		for (State.PlayerInfo p : who) all.entrySet().removeIf(e -> !e.getValue().equals(p.sounds.get(e.getKey())));
		return all;
	}

	private static SoundFiles.Mine chosen() {
		return SoundFiles.all.stream().filter(m -> m.name().equals(chosen)).findFirst().orElse(null);
	}

	/** Why nobody would hear it, or nothing. */
	private String deaf() {
		List<State.PlayerInfo> who = who();
		if (who.isEmpty()) return target.equals(PowersScreen.ALL) ? "Nobody else is here" : "They left";
		if (who.stream().anyMatch(p -> p.hears)) return "";
		return who.size() == 1 ? who.getFirst().name() + " doesn't have the mod, so they can't hear it" : "Nobody else has the mod, so nobody can hear it";
	}

	private String showing() {
		StringBuilder now = new StringBuilder(chosen + "|" + find + "|" + now() + deaf() + says);
		for (SoundFiles.Mine m : SoundFiles.all) now.append(m.name()).append(m.clip().id());
		return now.toString();
	}

	@Override
	int most() {
		return 720;
	}

	@Override
	int highest() {
		return 430;
	}

	@Override
	void fill() {
		side = Math.clamp(room * 2 / 5, 190, 250);
		split = left + room - side;
		Field box = addRenderableWidget(new Field(left, top, room - side - 14, 20, "Find a sound", "Find a sound", "spyglass"));
		box.setMaxLength(30);
		box.setValue(find);
		box.setResponder(text -> {
			find = text;
			if (sounds != null) sounds.jump(0);
			make();
		});
		addRenderableWidget(new Mic(split, top, side - 29));
		addRenderableWidget(Flat.builder("Your files", b -> SoundFiles.open()).bounds(split + side - 24, top, 24, 24).icon("chest").alone().tip("Open the folder").build());
		bar("Swap all", 0, 104, null, b -> order(shown().stream().map(Enum::name).toList(), true));
		bar("Back to normal", 1, 104, null, b -> order(java.util.Arrays.stream(Noise.values()).map(Enum::name).toList(), false));
		line = addRenderableWidget(new Still.Words(left, y0 + high - BAR + 6, room - 230, 22, Component.empty(), Look.QUIET));
		changing.clear();
		sounds = mine = null;
		make();
	}

	@Override
	void ground(GuiGraphicsExtractor g) {
		super.ground(g);
		Draw.round(g, split - 7, top - 7, side + 14, tall + 11, Look.ROUND, Look.SIDE);
	}

	private <T extends AbstractWidget> T put(T widget) {
		changing.add(addRenderableWidget(widget));
		return widget;
	}

	/** Those that fit what's typed. */
	private static List<Noise> shown() {
		String words = find.strip().toLowerCase(Locale.ROOT);
		return java.util.Arrays.stream(Noise.values()).filter(n -> n.label.toLowerCase(Locale.ROOT).contains(words) || Noise.GROUPS.get(n.group).toLowerCase(Locale.ROOT).contains(words)).toList();
	}

	/** Everything that depends on how things are now. */
	private void make() {
		double at = sounds == null ? 0 : sounds.getScrollAmount(), mineAt = mine == null ? 0 : mine.getScrollAmount();
		changing.forEach(this::removeWidget);
		changing.clear();
		shown = showing();
		Map<String, String> now = now(), names = new HashMap<>();
		for (SoundFiles.Mine m : SoundFiles.all) names.putIfAbsent(m.clip().id(), m.name());

		int wide = room - side - 14, columns = Math.clamp(wide / 128, 2, 4), column = (wide - Scroller.BAR - 3 - GAP * (columns - 1)) / columns;
		GridLayout page = new GridLayout().spacing(GAP);
		GridLayout.RowHelper rows = page.createRowHelper(columns);
		Map<Integer, List<Noise>> groups = new LinkedHashMap<>();
		for (Noise noise : shown()) groups.computeIfAbsent(noise.group, k -> new ArrayList<>()).add(noise);
		groups.forEach((group, all) -> {
			rows.addChild(new Still.Heading(column * columns + GAP * (columns - 1), Noise.GROUPS.get(group)), columns);
			for (Noise noise : all) rows.addChild(new Swap(column, noise, now.get(noise.name()), names));
			for (int i = all.size(); i % columns != 0; i++) rows.addChild(new Still.Gap(column, 28));
		});
		if (groups.isEmpty()) put(new Still.Words(left + 2, top + 30, wide, 20, Component.literal("Nothing found for \"" + find.strip() + "\"."), Look.QUIET));
		sounds = put(new Scroller(page, left, top + 26, wide, tall - 26));
		sounds.jump(at);

		SoundFiles.Mine one = chosen();
		int y = top + 30, bottom = top + tall - (one == null ? 0 : 27);
		if (SoundFiles.all.isEmpty()) put(new Still.Note(side - 4, Component.literal("Record something, or drop a sound file on this window."))).setPosition(split + 2, y + 2);
		else {
			GridLayout list = new GridLayout().spacing(3);
			GridLayout.RowHelper lines = list.createRowHelper(1);
			for (SoundFiles.Mine m : SoundFiles.all) lines.addChild(new Take(side - Scroller.BAR - 3, m, m == one));
			mine = put(new Scroller(list, split, y, side, bottom - y).on(Look.SIDE));
			mine.jump(mineAt);
		}
		if (one != null) {
			called = one.name();
			Field name = put(new Field(split, bottom + 5, side - 65, 20, "Name", "Name", null));
			name.setMaxLength(24);
			name.setValue(one.name());
			name.setResponder(text -> called = text);
			put(Sure.button("Delete", null, 60, () -> {
				Swaps.stop();
				SoundFiles.delete(one);
				chosen = null;
			}).place(split + side - 60, bottom + 5));
		}
		String deaf = deaf();
		line.setMessage(Component.literal(says.isEmpty() ? deaf : says));
	}

	/** What was typed as the name of the chosen one. */
	private void rename() {
		SoundFiles.Mine one = chosen();
		if (one == null || called == null || called.isBlank() || called.equals(one.name())) return;
		chosen = SoundFiles.rename(one, called);
		called = null;
	}

	private void choose(SoundFiles.Mine one) {
		rename();
		says = "";
		boolean again = one.name().equals(chosen) && Swaps.plays(one.clip());
		chosen = one.name();
		if (again) Swaps.stop();
		else Swaps.play(one.clip());
		make();
	}

	/** Something else for these from now on, or what they should sound like. */
	private void order(List<String> noises, boolean swap) {
		SoundFiles.Mine one = swap ? chosen() : null;
		if (swap && one == null) {
			say(SoundFiles.all.isEmpty() ? "Record something first" : "Choose one of your sounds first");
			return;
		}
		says = "";
		Map<String, Object> order = new HashMap<>();
		if (!target.equals(PowersScreen.ALL)) order.put("player", target);
		order.put("sounds", noises);
		order.put("clip", one == null ? "" : one.clip().id());
		if (one != null && !MatchpointClient.state.clips.contains(one.clip().id())) order.put("data", one.clip().packed());
		MatchpointClient.send("sounds", Settings.GSON.toJson(order));
	}

	private void say(String what) {
		says = what;
		line.setMessage(Component.literal(what));
	}

	@Override
	void step() {
		if (!MatchpointClient.state.allowed) {
			onClose();
			return;
		}
		if (++ticks % 20 == 0) MatchpointClient.send("state", "");
		if (ticks % 40 == 0) SoundFiles.look();
		if (!showing().equals(shown) && !(getFocused() instanceof EditBox e && !e.getValue().equals(find)) && !Sure.asking()) make();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_RETURN && getFocused() instanceof EditBox e && changing.contains(e)) {
			setFocused(null);
			rename();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		say("Reading");
		SoundFiles.bring(files, (names, wrong) -> minecraft.execute(() -> {
			say(wrong == 0 ? "" : wrong == 1 && names.isEmpty() ? "That file doesn't work. Use mp3, wav or ogg" : wrong + " files didn't work. Use mp3, wav or ogg");
			if (!names.isEmpty()) chosen = names.getLast();
		}));
	}

	@Override
	public void removed() {
		super.removed();
		rename();
		if (recorder != null) recorder.drop();
		recorder = null;
		Swaps.stop();
	}

	private void record() {
		if (recorder != null) {
			recorder.stop();
			return;
		}
		Swaps.stop();
		rename();
		says = "";
		recorder = new Recorder(clip -> SoundFiles.keep(clip, name -> minecraft.execute(() -> {
			recorder = null;
			if (name == null) {
				say("Couldn't save it");
				return;
			}
			chosen = name;
			// So they know how it came out.
			if (minecraft.gui.screen() == this) Swaps.play(clip);
		})), wrong -> minecraft.execute(() -> {
			recorder = null;
			say(wrong);
		}));
	}

	/** Records, and shows how loud it is. */
	private final class Mic extends Piece {
		private final Motion.Glide level = new Motion.Glide(0.06, 0);

		Mic(int x, int y, int width) {
			super(width, 24, Component.literal("Record"));
			setPosition(x, y);
		}

		@Override
		void press(int button) {
			record();
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			Recorder now = recorder;
			float middle = getY() + height / 2f;
			Draw.round(g, getX(), getY(), width, height, Look.ROUND, Look.mix(Look.mix(Look.CARD, Look.BAD, 0.22f), Look.BAD, 0.14f * over));
			float loud = level.to(now == null ? 0 : now.level);
			if (now != null) Draw.round(g, getX(), getY(), Math.max(8, width * loud), height, Look.ROUND, Look.fade(Look.BAD, 0.55f));
			if (now == null) Draw.circle(g, getX() + 13, middle, 4, Look.BAD);
			else Type.icon(g, Glyph.SQUARE, getX() + 13, middle, Look.TEXT);
			Type.STRONG.left(g, now == null ? "Record" : "Stop", getX() + 24, middle, width - 60, Look.TEXT);
			if (now != null) Type.STRONG.right(g, String.format(Locale.ROOT, "%.1f", now.seconds), getX() + width - 9, middle, 40, Look.TEXT);
		}
	}

	/** One of the owner's own. */
	private final class Take extends Piece {
		private final SoundFiles.Mine one;
		private final boolean on;

		Take(int width, SoundFiles.Mine one, boolean on) {
			super(width, ROW, Component.literal(one.name()));
			this.one = one;
			this.on = on;
		}

		@Override
		void press(int button) {
			choose(one);
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			float middle = getY() + height / 2f;
			Draw.round(g, getX(), getY(), width, height, Look.ROUND, on ? Look.mix(Look.CARD, Look.accent(), 0.2f + 0.08f * over) : Look.mix(Look.CARD, Look.CARD_OVER, over));
			if (on) Draw.ring(g, getX(), getY(), width, height, Look.ROUND, Look.fade(Look.accent(), 0.8f));
			Type.icon(g, Swaps.plays(one.clip()) ? Glyph.SQUARE : Glyph.PLAY, getX() + 12, middle, on ? Look.TEXT : Look.mix(Look.QUIET, Look.TEXT, over));
			Type.STRONG.left(g, one.name(), getX() + 23, middle, width - 54, Look.TEXT);
			Type.SMALL.right(g, String.format(Locale.ROOT, "%.1f", one.clip().seconds()), getX() + width - 8, middle, 30, Look.FAINT);
		}
	}

	/** A sound of the game, with what's heard for it. */
	private final class Swap extends Piece {
		private final Noise noise;
		private final ItemStack icon;
		private final String clip, name;

		Swap(int width, Noise noise, String clip, Map<String, String> names) {
			super(width, 28, Component.literal(noise.label));
			this.noise = noise;
			this.clip = clip;
			icon = Look.picture(noise.icon);
			name = clip == null ? null : names.getOrDefault(clip, "Deleted sound");
		}

		@Override
		void press(int button) {
			SoundFiles.Mine one = chosen();
			order(List.of(noise.name()), clip == null || one != null && !one.clip().id().equals(clip));
		}

		@Override
		void paint(GuiGraphicsExtractor g, float over) {
			boolean on = clip != null;
			Draw.round(g, getX(), getY(), width, height, Look.ROUND, Look.mix(Look.mix(Look.CARD, Look.CARD_OVER, over), Look.GOOD, on ? 0.18f + 0.08f * over : 0));
			if (on || over > 0) Draw.ring(g, getX(), getY(), width, height, Look.ROUND, on ? Look.fade(Look.GOOD, 0.45f + 0.4f * over) : Look.fade(Look.EDGE_OVER, over * 0.8f));
			Draw.round(g, getX() + 4, getY() + 4, 20, 20, Look.ROUND, on ? Look.mix(Look.DEEP, Look.GOOD, 0.2f) : Look.DEEP);
			Look.item(g, icon, getX() + 6, getY() + 6, 1);
			float x = getX() + 30, room = width - 35;
			if (on) {
				Type.SMALL.at(g, Type.SMALL.cut(noise.label, room), x, getY() + 11, Look.QUIET);
				Type.STRONG.at(g, Type.STRONG.cut(name, room), x, getY() + 22, Look.GOOD);
				return;
			}
			List<FormattedCharSequence> lines = Type.STRONG.lines(noise.label, room);
			int shade = Look.mix(0xFFDDDFE1, Look.TEXT, over);
			if (lines.size() == 1) Type.STRONG.at(g, lines.getFirst(), x, getY() + height / 2f + Type.STRONG.caps() / 2, shade);
			else for (int i = 0; i < 2; i++) Type.STRONG.at(g, lines.get(i), x, getY() + 12 + i * 10, shade);
		}
	}
}
