package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Games where the floor is what gets you. Nobody is hurt by anything but the drop. */
abstract class Floors extends Play {
	/** Blocks from one floor to the next. */
	static final int GAP = 8;

	Floors(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.hunger = false;
		s.fallDamage = false;
		s.borderMinutes = 0;
		s.supplyMinutes = 0;
		s.waveMinutes = 0;
		s.pointTheWay = false;
		s.heartbeat = false;
		s.dropLoot = false;
		s.graceSeconds = 0;
	}

	@Override
	Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
		return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
	}

	@Override
	int radius(int players) {
		return Math.min(26, 12 + players);
	}

	@Override
	String barText() {
		long left = game.contestants.values().stream().filter(c -> c.lives > 0).count();
		return left + (left == 1 ? " player left" : " players left");
	}

	/** Which floor someone is on, counted from the top, starting at 1. */
	int floor(ServerPlayer p) {
		return Math.clamp((int) Math.floor((game.center.getY() + 1.5 - p.getY()) / GAP) + 1, 1, settings().floors);
	}

	/** Every block of one kind on every floor, top floor first, in a random order on each. */
	List<BlockPos> all(Block kind) {
		List<BlockPos> all = new ArrayList<>();
		ServerLevel level = game.arenaLevel();
		int reach = reach();
		for (int f = 0; f < settings().floors; f++) {
			List<BlockPos> floor = new ArrayList<>();
			for (BlockPos pos : BlockPos.betweenClosed(game.center.offset(-reach, -1 - f * GAP, -reach), game.center.offset(reach, -1 - f * GAP, reach))) if (level.getBlockState(pos).is(kind)) floor.add(pos.immutable());
			Collections.shuffle(floor);
			all.addAll(floor);
		}
		return all;
	}

	/** Dig the floor away. */
	static final class Spleef extends Floors {
		private final Map<UUID, Integer> dug = new HashMap<>();
		private List<BlockPos> melting;
		private int melted;

		Spleef(Game game) {
			super(game);
		}

		@Override
		GameType mode() {
			return GameType.SURVIVAL;
		}

		@Override
		String subtitle() {
			return "Dig the snow out from under them";
		}

		@Override
		void equip(Contestant c, ServerPlayer p) {
			empty(p);
			put(p, 0, enchanted(p, tool(Items.DIAMOND_SHOVEL, "Snow shovel", ChatFormatting.AQUA), Enchantments.EFFICIENCY, 5));
		}

		@Override
		boolean breaks(Contestant c, ServerPlayer p, BlockPos pos, BlockState state) {
			if (!state.is(Blocks.SNOW_BLOCK)) return false;
			game.arenaLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			game.arenaLevel().sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 4, 0.2, 0.1, 0.2, 0.02);
			dug.merge(c.id, 1, Integer::sum);
			return false;
		}

		@Override
		void tick() {
			if (every(20)) game.eachFighter((c, p) -> game.steady(p, Component.literal("Floor " + floor(p) + " of " + settings().floors).withStyle(ChatFormatting.AQUA).append(Component.literal("  -  " + dug.getOrDefault(c.id, 0) + " dug").withStyle(ChatFormatting.GRAY))));
			// Nobody can sit in a corner forever: after a minute and a half the snow starts to melt.
			if (game.clock < 1800) return;
			if (melting == null) {
				melting = all(Blocks.SNOW_BLOCK);
				game.headsUp("The snow is melting!");
			}
			int faster = 1 + (game.clock - 1800) / 400;
			if (every(4)) for (int i = 0; i < faster && melted < melting.size(); melted++) {
				if (!game.arenaLevel().getBlockState(melting.get(melted)).is(Blocks.SNOW_BLOCK)) continue;
				set(melting.get(melted), Blocks.AIR);
				i++;
			}
		}

		@Override
		String score(Contestant c) {
			int blocks = dug.getOrDefault(c.id, 0);
			return blocks + (blocks == 1 ? " block dug" : " blocks dug");
		}
	}

	/** The floor falls away behind whoever runs over it. */
	static final class Crumble extends Floors {
		/** Blocks someone stepped on, and when they go. */
		private final Map<BlockPos, Integer> going = new LinkedHashMap<>();
		private final Map<UUID, Integer> leaps = new HashMap<>();
		private final Map<UUID, Integer> steps = new HashMap<>();

		Crumble(Game game) {
			super(game);
		}

		@Override
		String subtitle() {
			return "Don't stop running";
		}

		@Override
		void equip(Contestant c, ServerPlayer p) {
			empty(p);
			ItemStack feather = tool(Items.FEATHER, "Leap", ChatFormatting.AQUA);
			feather.setCount(3);
			put(p, 0, feather);
		}

		@Override
		boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
			if (!held.is(Items.FEATHER) || game.clock - leaps.getOrDefault(c.id, -100) < 10) return false;
			leaps.put(c.id, game.clock);
			held.shrink(1);
			Vec3 look = p.getLookAngle();
			push(p, look.x * 1.1, 0.75, look.z * 1.1);
			p.level().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY(), p.getZ(), 10, 0.3, 0.1, 0.3, 0.02);
			Game.soundFor(p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.5f);
			return true;
		}

		@Override
		void tick() {
			ServerLevel level = game.arenaLevel();
			// Three seconds to get going.
			if (game.clock < 60) {
				if (every(20)) for (ServerPlayer p : game.server.getPlayerList().getPlayers()) game.flash(p, Component.literal("The floor starts falling in " + (60 - game.clock) / 20).withStyle(ChatFormatting.YELLOW));
				return;
			}
			game.eachFighter((c, p) -> {
				if (!p.onGround()) return;
				for (BlockPos pos : under(p)) {
					BlockState state = level.getBlockState(pos);
					if (state.isAir() || state.is(Blocks.BARRIER) || going.containsKey(pos)) continue;
					going.put(pos, game.clock + 9);
					set(pos, block("orange_concrete"));
					steps.merge(c.id, 1, Integer::sum);
				}
			});
			for (Iterator<Map.Entry<BlockPos, Integer>> it = going.entrySet().iterator(); it.hasNext();) {
				Map.Entry<BlockPos, Integer> e = it.next();
				if (game.clock < e.getValue()) break;
				set(e.getKey(), Blocks.AIR);
				if (e.getValue() % 3 == 0) level.sendParticles(ParticleTypes.SMOKE, e.getKey().getX() + 0.5, e.getKey().getY() + 0.5, e.getKey().getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0);
				it.remove();
			}
			if (every(20)) game.eachFighter((c, p) -> {
				int left = count(p, s -> s.is(Items.FEATHER));
				game.steady(p, Component.literal("Floor " + floor(p) + " of " + settings().floors).withStyle(ChatFormatting.GOLD).append(Component.literal("  -  " + left + (left == 1 ? " leap" : " leaps") + " left").withStyle(ChatFormatting.GRAY)));
			});
		}

		@Override
		String score(Contestant c) {
			return steps.getOrDefault(c.id, 0) + " steps";
		}
	}

	/** Be on the right color when the rest of the floor goes. */
	static final class Colors extends Floors {
		/** Every tile is this wide, and there are this many in a row. */
		static final int TILE = 4, ACROSS = 8;
		private final Hue[][] tiles = new Hue[ACROSS][ACROSS];
		private Hue called;
		private int round;
		private int goesAt;
		private int backAt;

		Colors(Game game) {
			super(game);
		}

		@Override
		void settle(Settings s) {
			super.settle(s);
			s.pvp = true;
			s.hitInfo = false;
		}

		@Override
		int radius(int players) {
			return TILE * ACROSS / 2 + 3;
		}

		@Override
		String subtitle() {
			return "Run to the color that's called";
		}

		@Override
		String barText() {
			return called == null ? "Get ready" : goesAt > 0 ? called.name() + "!" : "Round " + round + " survived";
		}

		@Override
		float progress() {
			return goesAt == 0 ? 1 : Math.clamp((float) (goesAt - game.clock) / ticks(), 0f, 1f);
		}

		/** From the fifth color on you may push. Nobody is hurt by it. */
		@Override
		Boolean hurts(Contestant c, ServerPlayer victim, Contestant by, DamageSource source) {
			return super.hurts(c, victim, by, source) || round >= 5 && by != null && c != null && by.against(c);
		}

		@Override
		void onHurt(Contestant by, Contestant c, ServerPlayer attacker, ServerPlayer victim, float amount) {
			victim.setHealth(victim.getMaxHealth());
		}

		@Override
		void start() {
			lay();
			backAt = game.clock + 40;
		}

		/** How long there is to get there this time. */
		private int ticks() {
			return Math.max(24, (int) (settings().colorSeconds * 20 * Math.pow(0.9, Math.max(0, round - 1))));
		}

		private BlockPos corner(int x, int z) {
			return game.center.offset((x - ACROSS / 2) * TILE, -1, (z - ACROSS / 2) * TILE);
		}

		private void tile(int x, int z, Block block) {
			for (int dx = 0; dx < TILE; dx++) for (int dz = 0; dz < TILE; dz++) set(corner(x, z).offset(dx, 0, dz), block);
		}

		/** A new floor with every color a few times. */
		private void lay() {
			List<Hue> bag = new ArrayList<>();
			int kinds = Math.min(Hue.ALL.size(), 6 + round);
			while (bag.size() < ACROSS * ACROSS) for (int i = 0; i < kinds && bag.size() < ACROSS * ACROSS; i++) bag.add(Hue.ALL.get(i));
			Collections.shuffle(bag);
			for (int x = 0; x < ACROSS; x++) for (int z = 0; z < ACROSS; z++) {
				tiles[x][z] = bag.get(x * ACROSS + z);
				tile(x, z, tiles[x][z].block("concrete"));
			}
		}

		private void call() {
			round++;
			Set<Hue> there = new HashSet<>();
			for (Hue[] row : tiles) Collections.addAll(there, row);
			List<Hue> choices = new ArrayList<>(there);
			if (choices.size() > 1) choices.remove(called);
			called = choices.get(game.random().nextInt(choices.size()));
			goesAt = game.clock + ticks();
			Component name = Component.literal(called.name() + "!").withStyle(called.chat(), ChatFormatting.BOLD);
			game.title(name, Component.literal(round == 5 ? "From now on you can push" : "").withStyle(ChatFormatting.GRAY), Math.min(40, ticks()));
			game.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1 + Math.min(round, 10) * 0.08f);
			game.eachFighter((c, p) -> {
				for (int i = 0; i < 9; i++) {
					ItemStack stack = Goals.mark(new ItemStack(called.block("wool")), "tool");
					stack.set(net.minecraft.core.component.DataComponents.ITEM_NAME, name);
					put(p, i, stack);
				}
			});
		}

		@Override
		void tick() {
			if (goesAt > 0) {
				int left = goesAt - game.clock;
				if (left > 0) {
					if (left % 20 == 0 && left <= 60) game.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2f);
					if (every(4)) game.eachFighter((c, p) -> {
						int x = Math.floorDiv(p.getBlockX() - game.center.getX(), TILE) + ACROSS / 2, z = Math.floorDiv(p.getBlockZ() - game.center.getZ(), TILE) + ACROSS / 2;
						boolean on = x >= 0 && z >= 0 && x < ACROSS && z < ACROSS && tiles[x][z] == called;
						game.steady(p, Component.literal(on ? "You're on " + called.name().toLowerCase(java.util.Locale.ROOT) + ". Stay!" : "Get to " + called.name().toLowerCase(java.util.Locale.ROOT)).withStyle(on ? ChatFormatting.GREEN : called.chat()));
					});
					return;
				}
				for (int x = 0; x < ACROSS; x++) for (int z = 0; z < ACROSS; z++) if (tiles[x][z] != called) tile(x, z, Blocks.AIR);
				game.sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.5f);
				goesAt = 0;
				backAt = game.clock + 55;
				return;
			}
			if (game.clock < backAt) return;
			if (round > 0) lay();
			call();
		}

		@Override
		String score(Contestant c) {
			return "";
		}
	}
}
