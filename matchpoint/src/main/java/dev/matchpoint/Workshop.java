package dev.matchpoint;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** A map somebody saved, put back up in the sky so they can go on building it. Everyone who's there can help. */
final class Workshop {
	/** How far somebody can fly away from it, and how near the edge has to be before they see it. */
	private static final int AWAY = 40, NEAR = 10;
	private static final int EDGE = 0xFFAA00;

	private final Game game;
	private final UUID by;
	private final String byName;
	/** What it was called when they began, since that stays its name. */
	final String name;
	final OwnMaps.Own plan;
	final ServerLevel level;
	int size;
	/** Null until it's built. */
	BlockPos middle;
	private List<Vec3> spots = List.of();
	/** Nobody wants what was changed. */
	boolean thrown;

	Workshop(Game game, OwnMaps.Own map, ServerLevel level) {
		this.game = game;
		this.level = level;
		name = map.name;
		by = map.by;
		byName = map.byName;
		size = map.size;
		plan = OwnMaps.open(map);
	}

	/** What the game is like while they build. */
	Settings quiet() {
		Settings s = new Settings(), chosen = game.menus.startSettings();
		s.tasteFrom(chosen);
		s.map = ArenaMap.OWN;
		s.ownMap = name;
		s.showWatchers = false;
		s.pvp = false;
		s.hunger = false;
		s.fallDamage = false;
		s.fireSpread = false;
		s.mobGriefing = false;
		s.tntExplodes = false;
		s.hostileMobs = false;
		s.passiveMobs = false;
		s.time = Settings.Time.DAY;
		s.weather = Settings.Weather.CLEAR;
		s.chaos = Settings.Chaos.OFF;
		return s;
	}

	void built(BlockPos middle, List<Vec3> spots) {
		this.middle = middle;
		// Where the players start, or anywhere on it when nobody said where that is.
		this.spots = plan.starts.length == 0 ? spots : java.util.Arrays.stream(plan.starts).map(at -> Vec3.atBottomCenterOf(middle.offset(at[0], at[1], at[2]))).toList();
	}

	void enter(ServerPlayer p, int i) {
		p.setGameMode(GameType.CREATIVE);
		back(p, i);
		p.getInventory().setItem(0, Wand.item());
		p.inventoryMenu.broadcastChanges();
	}

	private void back(ServerPlayer p, int i) {
		Vec3 at = spots.isEmpty() ? Vec3.atBottomCenterOf(middle) : spots.get(i % spots.size());
		game.moveTo(p, at, Game.yawTowards(at, Vec3.atBottomCenterOf(middle)));
		p.resetFallDistance();
	}

	private boolean mine(ServerPlayer p) {
		return game.menus.mayStop(p) || p.getUUID().equals(by);
	}

	void tick() {
		if (game.clock % 5 != 0) return;
		List<ServerPlayer> all = List.copyOf(game.server.getPlayerList().getPlayers());
		for (int i = 0; i < all.size(); i++) {
			ServerPlayer p = all.get(i);
			double x = p.getX() - middle.getX() - 0.5, z = p.getZ() - middle.getZ() - 0.5;
			// Down there is their own world, and what they built there now would be gone afterwards.
			if (p.level() != level || p.getY() < middle.getY() + plan.low - 24 || Math.max(Math.abs(x), Math.abs(z)) > size + AWAY) {
				if (p.isDeadOrDying()) continue;
				back(p, i);
				Game.soundFor(p, SoundEvents.PLAYER_TELEPORT, 1.2f);
			}
			edge(p, x, z);
		}
	}

	/** What's out there isn't saved, so whoever comes near it sees where that begins. */
	private void edge(ServerPlayer p, double x, double z) {
		if (Bots.is(p)) return;
		double out = size + 0.5, y = p.getY() + 0.3;
		for (int side = -1; side <= 1; side += 2) {
			if (Math.abs(x - side * out) < NEAR) for (double d = Math.max(-out, z - NEAR); d <= Math.min(out, z + NEAR); d += 1) for (int up = 0; up < 3; up++) Wand.dot(p, middle.getX() + 0.5 + side * out, y + up * 1.5, middle.getZ() + 0.5 + d, EDGE);
			if (Math.abs(z - side * out) < NEAR) for (double d = Math.max(-out, x - NEAR); d <= Math.min(out, x + NEAR); d += 1) for (int up = 0; up < 3; up++) Wand.dot(p, middle.getX() + 0.5 + d, y + up * 1.5, middle.getZ() + 0.5 + side * out, EDGE);
		}
	}

	/** Gives back what went wrong, or null. */
	String save() {
		if (thrown || middle == null) return null;
		OwnMaps.Own now = game.ownMaps.find(name);
		// Somebody deleted it while it was being changed. Then it's a new map with that name.
		return game.ownMaps.save(level, middle, size, name, now == null ? by : now.by, now == null ? byName : now.byName);
	}

	/** Enough to save it when the game stops without closing the world. */
	CompoundTag write() {
		CompoundTag tag = new CompoundTag();
		tag.putString("name", name);
		tag.putString("by", by.toString());
		tag.putString("byName", byName);
		tag.putString("level", level.dimension().identifier().toString());
		tag.putLong("middle", middle.asLong());
		tag.putInt("size", size);
		return tag;
	}

	/** What was built is still in the world then, until it's put back. */
	static void rescue(Game game, CompoundTag tag) {
		for (ServerLevel level : game.server.getAllLevels()) {
			if (!level.dimension().identifier().toString().equals(tag.getStringOr("level", ""))) continue;
			game.ownMaps.save(level, BlockPos.of(tag.getLongOr("middle", 0)), tag.getIntOr("size", OwnMaps.USUAL), tag.getStringOr("name", ""), UUID.fromString(tag.getStringOr("by", "")), tag.getStringOr("byName", ""));
		}
	}

	/** At the bottom of the page of the building tools. */
	void buttons(ServerPlayer p, Chest page) {
		if (!mine(p)) return;
		String wide = size * 2 + 1 + " x " + (size * 2 + 1);
		page.put(45, Chest.picture("filled_map", Chest.text("Size: " + wide, ChatFormatting.AQUA), List.of(Chest.text("Left-click: bigger", ChatFormatting.GRAY), Chest.text("Right-click: smaller", ChatFormatting.GRAY))), (right, shift) -> {
			size = Math.clamp(size + (right ? -1 : 1) * (shift ? 8 : 1), OwnMaps.SMALLEST, OwnMaps.LARGEST);
			game.wand.open(p);
		});
		page.put(51, Chest.picture("red_concrete", Chest.text("Close without saving", ChatFormatting.RED), List.of()), () -> sure(p));
		page.put(53, Chest.picture("lime_concrete", Component.literal("Save and close").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), List.of()), () -> {
			p.closeContainer();
			close(p, true);
		});
	}

	private void sure(ServerPlayer p) {
		Chest.open(p, "Throw away what you changed?", page -> {
			page.put(20, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> game.wand.open(p));
			page.put(24, Chest.picture("red_concrete", Chest.text("Close without saving", ChatFormatting.RED), List.of()), () -> {
				p.closeContainer();
				close(p, false);
			});
		});
	}

	/** Takes it down again. With something wrong it stays open, so nothing is lost. */
	void close(ServerPlayer p, boolean keep) {
		if (game.workshop != this || !mine(p)) return;
		thrown = !keep;
		String problem = save();
		if (problem != null) {
			p.sendSystemMessage(Component.literal(problem).withStyle(ChatFormatting.YELLOW));
			return;
		}
		if (keep) p.sendSystemMessage(Component.literal("Saved " + name).withStyle(ChatFormatting.GREEN));
		// It's saved already.
		thrown = true;
		game.closeWorkshop();
	}
}
