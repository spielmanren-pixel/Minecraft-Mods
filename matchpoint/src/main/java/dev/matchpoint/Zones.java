package dev.matchpoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Three rings to take and keep. */
final class Zones extends Play {
	/** Ticks alone in a zone before it's yours. */
	private static final int TAKES = 80;

	private static final class Zone {
		final String name;
		final BlockPos at;
		final List<BlockPos> ring = new ArrayList<>();
		Object owner;
		/** Who's taking it, and for how many ticks. */
		Object taker;
		int taken;
		boolean contested;
		Entity letter;

		Zone(String name, BlockPos at) {
			this.name = name;
			this.at = at;
		}
	}

	private final List<Zone> zones = new ArrayList<>();

	Zones(Game game) {
		super(game);
	}

	@Override
	void settle(Settings s) {
		s.pvp = true;
	}

	@Override
	net.minecraft.world.level.GameType mode() {
		return null;
	}

	@Override
	String subtitle() {
		return "Take the zones. First to " + settings().zoneTarget + " points";
	}

	@Override
	void start() {
		ServerLevel level = game.arenaLevel();
		// As far from each other as the map allows, and one of them near the middle.
		List<BlockPos> choices = new ArrayList<>();
		for (int i = 0; i < 40; i++) choices.add(game.supplySpot(level));
		// Not where somebody starts: they'd have it before anyone else has moved.
		List<Vec3> starts = new ArrayList<>();
		game.eachFighter((c, p) -> starts.add(p.position()));
		double away = settings().zoneRadius + 3;
		List<BlockPos> fair = choices.stream().filter(p -> starts.stream().noneMatch(s -> s.distanceToSqr(Vec3.atBottomCenterOf(p)) < away * away)).toList();
		if (fair.stream().distinct().count() >= 3) choices = fair;
		List<BlockPos> chosen = new ArrayList<>();
		choices.stream().min(Comparator.comparingDouble(p -> p.distSqr(game.center))).ifPresent(chosen::add);
		List<BlockPos> from = choices;
		while (chosen.size() < 3) {
			from.stream().max(Comparator.comparingDouble(p -> chosen.stream().mapToDouble(o -> o.distSqr(p)).min().orElse(0))).ifPresent(chosen::add);
		}
		for (int i = 0; i < 3; i++) {
			Zone zone = new Zone(List.of("A", "B", "C").get(i), chosen.get(i));
			double reach = settings().zoneRadius + 0.5;
			int dots = Math.max(16, settings().zoneRadius * 8);
			for (int d = 0; d < dots; d++) {
				BlockPos column = BlockPos.containing(zone.at.getX() + 0.5 + Math.cos(Math.TAU * d / dots) * reach, zone.at.getY(), zone.at.getZ() + 0.5 + Math.sin(Math.TAU * d / dots) * reach);
				BlockPos top = game.surface(level, column).below();
				if (Math.abs(top.getY() - zone.at.getY()) <= 5 && level.getBlockState(top).isSolidRender() && !zone.ring.contains(top)) zone.ring.add(top);
			}
			zones.add(zone);
			paint(zone);
		}
		game.broadcast(Component.literal("Stand in a zone for 4 seconds to take it.").withStyle(ChatFormatting.AQUA));
	}

	/** The ring and the letter over it in its owner's color. */
	private void paint(Zone zone) {
		Hue hue = zone.owner == null ? Hue.ALL.get(7) : Hue.of(game, zone.owner);
		for (BlockPos pos : zone.ring) set(pos, hue.block("concrete"));
		Displays.remove(zone.letter);
		zone.letter = Displays.text(game.arenaLevel(), Vec3.atBottomCenterOf(zone.at).add(0, 4.5, 0), Component.literal(zone.name).withStyle(hue.chat(), ChatFormatting.BOLD), 5);
	}

	private boolean in(ServerPlayer p, Zone zone) {
		double dx = p.getX() - zone.at.getX() - 0.5, dz = p.getZ() - zone.at.getZ() - 0.5, reach = settings().zoneRadius + 0.7;
		return dx * dx + dz * dz <= reach * reach && Math.abs(p.getY() - zone.at.getY()) < 6;
	}

	@Override
	void tick() {
		if (every(5) && game.clock >= settings().graceSeconds * 20) for (Zone zone : zones) {
			Set<Object> there = new HashSet<>();
			game.eachFighter((c, p) -> {
				if (in(p, zone)) there.add(c.side());
			});
			zone.contested = there.size() > 1;
			if (there.isEmpty()) {
				zone.taken = Math.max(0, zone.taken - 2);
				continue;
			}
			if (zone.contested) continue;
			Object side = there.iterator().next();
			if (side.equals(zone.owner)) {
				zone.taken = 0;
				continue;
			}
			if (!side.equals(zone.taker)) {
				zone.taker = side;
				zone.taken = 0;
			}
			zone.taken += 5;
			if (zone.taken % 20 == 0) game.arenaLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, zone.at.getX() + 0.5, zone.at.getY() + 1, zone.at.getZ() + 0.5, 12, settings().zoneRadius / 2.0, 0.6, settings().zoneRadius / 2.0, 0);
			if (zone.taken < TAKES) continue;
			Object before = zone.owner;
			zone.owner = side;
			zone.taken = 0;
			paint(zone);
			Component text = Component.literal(game.sideName(side) + " took " + zone.name + (before == null ? "" : " from " + game.sideName(before))).withStyle(Hue.of(game, side).chat());
			for (ServerPlayer p : game.server.getPlayerList().getPlayers()) game.flash(p, text);
			game.sound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4f);
		}
		if (every(20)) {
			for (Zone zone : zones) if (zone.owner != null && game.score(zone.owner, 1)) return;
			game.eachFighter(this::tell);
		}
	}

	/** Takes the nearest one that isn't theirs yet, and stays in the last one it took when they're all taken. */
	@Override
	boolean bot(Brain b) {
		if (b.block == null || b.now >= b.actAt) {
			b.actAt = b.now + 30 + b.random.nextInt(30);
			Vec3 at = b.me.position();
			zones.stream().min(Comparator.comparingDouble(z -> Math.sqrt(z.at.distToCenterSqr(at)) + (b.c.side().equals(z.owner) ? z.contested ? 5 : 60 : 0) + (z.at.equals(b.block) ? -8 : 0) + b.random.nextDouble() * 8)).ifPresent(z -> b.block = z.at);
		}
		if (b.block == null) return false;
		b.guard(Vec3.atBottomCenterOf(b.block), settings().zoneRadius);
		return true;
	}

	private void tell(Contestant c, ServerPlayer p) {
		int mine = (int) zones.stream().filter(z -> c.side().equals(z.owner)).count();
		Zone here = zones.stream().filter(z -> in(p, z)).findFirst().orElse(null);
		if (here != null) {
			game.steady(p, here.contested ? Component.literal(here.name + " has an enemy in it! Push them out").withStyle(ChatFormatting.RED)
				: c.side().equals(here.owner) ? Component.literal(here.name + " is yours. You own " + mine + " of 3").withStyle(ChatFormatting.GREEN)
				: Component.literal("Taking " + here.name + ": " + Math.min(99, here.taken * 100 / TAKES) + "%").withStyle(ChatFormatting.YELLOW));
			return;
		}
		Zone next = zones.stream().filter(z -> !c.side().equals(z.owner)).min(Comparator.comparingDouble(z -> p.distanceToSqr(Vec3.atCenterOf(z.at)))).orElse(null);
		game.steady(p, Component.literal("You own " + mine + " of 3").withStyle(mine > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY)
			.append(Component.literal(next == null ? "  -  keep them!" : "  -  " + next.name + " is " + Math.round(Math.sqrt(p.distanceToSqr(Vec3.atCenterOf(next.at)))) + " blocks " + Game.direction(p.position(), Vec3.atCenterOf(next.at))).withStyle(ChatFormatting.AQUA)));
	}

	@Override
	String barText() {
		StringBuilder text = new StringBuilder();
		for (Zone zone : zones) text.append(zone.name).append(": ").append(zone.owner == null ? "free" : game.sideName(zone.owner)).append("   ");
		return text + game.leaderText("first to " + settings().zoneTarget);
	}

	@Override
	String score(Contestant c) {
		int points = game.held.getOrDefault(c.side(), 0);
		return points + (points == 1 ? " point" : " points");
	}

	@Override
	void end() {
		zones.forEach(z -> Displays.remove(z.letter));
	}

	/** Where the zones are and whose, for the tests. */
	List<BlockPos> places() {
		return zones.stream().map(z -> z.at).toList();
	}

}
