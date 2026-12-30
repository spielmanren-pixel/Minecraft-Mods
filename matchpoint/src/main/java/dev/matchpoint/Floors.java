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
			return "Dig the snow away under them";
		}

		@Override
		void equip(Contestant c, ServerPlayer p) {
			empty(p);
			put(p, 0, enchanted(p, tool(Items.DIAMOND_SHOVEL, "Snow shovel", ChatFormatting.AQUA), Enchantments.EFFICIENCY, 5));
		}

		/** Gets close to someone on its floor and digs away what they stand on, or are about to. */
		@Override
		boolean bot(Brain b) {
			ServerPlayer near = game.fighters().stream().filter(o -> !o.id.equals(b.id) && b.c.against(o)).map(game::player).filter(p -> floor(p) == floor(b.me)).min(java.util.Comparator.comparingDouble(b::far)).orElse(null);
			if (near == null) {
				b.roam(Vec3.atBottomCenterOf(game.center), reach() - 3);
				return true;
			}
			double far = b.far(near);
			if (far > 3.4) b.go(near.position(), 2.8);
			else b.move(new Vec3(near.getZ() - b.me.getZ(), 0, b.me.getX() - near.getX()).scale(b.now / 40 % 2 == 0 ? 1 : -1), true);
			if (far > 5 || b.now < b.actAt) return true;
			Vec3 at = near.position().add(game.speed(near).scale(b.level * 2));
			BlockPos under = BlockPos.containing(at.x, near.getY() - 0.5, at.z);
			if (!game.arenaLevel().getBlockState(under).is(Blocks.SNOW_BLOCK) || under.closerToCenterThan(b.me.position(), 1.2)) return true;
			b.look(Vec3.atCenterOf(under));
			if (!b.aims(30)) return true;
			b.mine(under);
			b.actAt = b.now + 2 + (3 - b.level) * 4 + b.random.nextInt(4);
			return true;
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
			if (every(20)) game.eachFighter((c, p) -> game.steady(p, Component.literal("Floor " + floor(p) + " of " + settings().floors).withStyle(ChatFormatting.AQUA).append(Component.literal(", " + dug.getOrDefault(c.id, 0) + " dug").withStyle(ChatFormatting.GRAY))));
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

}
