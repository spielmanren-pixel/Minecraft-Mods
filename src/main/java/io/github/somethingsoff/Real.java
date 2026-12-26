package io.github.somethingsoff;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Pranks that really happen, and stay. Things only ever go where there was nothing, or in place of wild ground, never in place of
 * something built. Every block is written down in the world's folder, so the lot can be put back whenever the host likes.
 */
public final class Real {
	private static final String TAG = "somethingsoff_left";
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
	/** Creatures and the like left standing about at once. More than this and the game would start to feel it. */
	private static final int MOST = 60;

	private record Change(BlockState was, BlockState now) {
	}

	private static final Map<GlobalPos, Change> CHANGES = new LinkedHashMap<>();
	private static final Map<GlobalPos, String> GADGETS = new HashMap<>();
	private static final Map<String, BiConsumer<Ctx, BlockPos>> TOUCH = new HashMap<>();
	private static final Map<String, BiConsumer<Ctx, BlockPos>> STEP = new HashMap<>();
	private static final Map<GlobalPos, Integer> RESTING = new HashMap<>();
	private static final Map<UUID, BlockPos> STOOD = new HashMap<>();
	private static final Set<Entity> LEFT = new HashSet<>();
	private static final List<Entity> OLD = new ArrayList<>();
	/** Goes up with every tidy, so things in places that weren't loaded at the time go when they are. */
	private static int tidies;
	private static boolean dirty;

	private Real() {
	}

	static void register() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity.entityTags().contains(TAG)) {
				(entity.entityTags().contains(TAG + tidies) ? LEFT : OLD).add(entity);
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> LEFT.remove(entity));
	}

	/** How to take back what the prank being tried has done so far, in case it turns out not to be possible. */
	private static final List<Runnable> TRIED = new ArrayList<>();

	static void trying() {
		TRIED.clear();
	}

	static void takeBack() {
		TRIED.reversed().forEach(Runnable::run);
		TRIED.clear();
	}

	// ---- blocks

	/** Ground nobody made. */
	public static boolean wild(BlockState s) {
		return s.is(BlockTags.DIRT) || s.is(BlockTags.GRASS_BLOCKS) || s.is(BlockTags.SAND) || s.is(BlockTags.MUD) || s.is(BlockTags.MOSS_BLOCKS)
				|| s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY)
				|| s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.END_STONE) || s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL);
	}

	/** Nothing here that anyone would miss. */
	public static boolean free(Level level, BlockPos pos) {
		BlockState s = level.getBlockState(pos);
		return s.canBeReplaced() && s.getFluidState().isEmpty();
	}

	/** Puts something where there was nothing. False if there's no room. */
	public static boolean put(Ctx c, BlockPos pos, BlockState state) {
		if (!c.level.isLoaded(pos) || !free(c.level, pos)) {
			return false;
		}
		var shape = state.getCollisionShape(c.level, pos);
		if (!shape.isEmpty() && !c.level.getEntitiesOfClass(ServerPlayer.class, new AABB(pos)).isEmpty()) {
			return false;
		}
		set(c.level, pos, state);
		return true;
	}

	/** Changes a bit of wild ground, a wild plant, or something put there by an earlier prank. */
	public static boolean swap(Ctx c, BlockPos pos, BlockState state) {
		BlockState was = c.level.getBlockState(pos);
		if (!c.level.isLoaded(pos) || !wild(was) && !was.is(BlockTags.FLOWERS) && !free(c.level, pos) && !ours(c.level, pos)) {
			return false;
		}
		set(c.level, pos, state);
		return true;
	}

	/** The same block, only open, lit, grown and so on. */
	public static boolean alter(Ctx c, BlockPos pos, BlockState state) {
		if (!c.level.isLoaded(pos) || !c.level.getBlockState(pos).is(state.getBlock())) {
			return false;
		}
		set(c.level, pos, state);
		return true;
	}

	public static boolean ours(Level level, BlockPos pos) {
		Change change = CHANGES.get(GlobalPos.of(level.dimension(), pos));
		return change != null && level.getBlockState(pos).is(change.now.getBlock());
	}

	private static void set(ServerLevel level, BlockPos pos, BlockState state) {
		GlobalPos at = GlobalPos.of(level.dimension(), pos.immutable());
		Change before = CHANGES.get(at);
		BlockState was = level.getBlockState(pos);
		// If they've changed it since, what's there now is what they want back.
		CHANGES.put(at, new Change(before != null && was.is(before.now.getBlock()) ? before.was : was, state));
		dirty = true;
		BlockPos where = pos.immutable();
		Director.note(TRIED, () -> {
			level.setBlock(where, was, FLAGS);
			if (before == null) {
				CHANGES.remove(at);
			} else {
				CHANGES.put(at, before);
			}
		});
		level.setBlock(pos, state, FLAGS);
	}

	/** Joins up fences, panes and so on, once everything is in place. */
	public static void settle(ServerLevel level, Iterable<BlockPos> spots) {
		for (BlockPos pos : spots) {
			BlockState now = level.getBlockState(pos);
			BlockState then = Block.updateFromNeighbourShapes(now, level, pos);
			if (then != now && then.is(now.getBlock())) {
				set(level, pos, then);
			}
		}
	}

	// ---- creatures

	/** Something that stays, saved with the world like any other. Null when there are plenty already. */
	public static <T extends Entity> T leave(Ctx c, EntityType<T> type, Vec3 at, Consumer<T> setup) {
		T e = LEFT.size() >= MOST ? null : type.create(c.level, EntitySpawnReason.COMMAND);
		if (e == null) {
			return null;
		}
		e.snapTo(at.x, at.y, at.z, c.rnd.nextFloat() * 360, 0);
		e.addTag(TAG);
		e.addTag(TAG + tidies);
		if (e instanceof Mob mob) {
			mob.setPersistenceRequired();
		}
		setup.accept(e);
		c.level.addFreshEntity(e);
		Director.note(TRIED, e::discard);
		return e;
	}

	public static int creatures() {
		return LEFT.size();
	}

	public static int blocks() {
		return CHANGES.size();
	}

	// ---- things that do something

	/** What happens when someone clicks one of these. It carries on working after the world has been closed and opened. */
	public static void onTouch(String name, BiConsumer<Ctx, BlockPos> run) {
		TOUCH.put(name, run);
	}

	/** What happens when someone walks onto one of these. */
	public static void onStep(String name, BiConsumer<Ctx, BlockPos> run) {
		STEP.put(name, run);
	}

	public static void gadget(Ctx c, String name, BlockPos pos) {
		GlobalPos at = GlobalPos.of(c.level.dimension(), pos.immutable());
		GADGETS.put(at, name);
		Director.note(TRIED, () -> GADGETS.remove(at));
		dirty = true;
	}

	/** The middle of what's been left near here, for the tests. */
	public static java.util.Optional<Vec3> nearest(ServerPlayer p, double range) {
		List<Vec3> all = CHANGES.keySet().stream().map(g -> Vec3.atCenterOf(g.pos())).filter(v -> v.distanceTo(p.position()) < range).toList();
		return all.stream().reduce(Vec3::add).map(v -> v.scale(1.0 / all.size()));
	}

	/** Everything here that does something, for the tests. */
	public static List<BlockPos> gadgets() {
		return GADGETS.keySet().stream().map(GlobalPos::pos).toList();
	}

	/** The nearest gadget with this name, or null. */
	public static BlockPos gadget(Ctx c, String name, double within) {
		BlockPos best = null;
		for (var e : GADGETS.entrySet()) {
			BlockPos pos = e.getKey().pos();
			if (e.getValue().equals(name) && e.getKey().dimension() == c.level.dimension() && pos.distToCenterSqr(c.p.position()) < within * within
					&& (best == null || pos.distToCenterSqr(c.p.position()) < best.distToCenterSqr(c.p.position()))) {
				best = pos;
			}
		}
		return best;
	}

	public static void touched(ServerPlayer p, BlockPos pos) {
		use(p, pos, TOUCH);
	}

	private static void use(ServerPlayer p, BlockPos pos, Map<String, BiConsumer<Ctx, BlockPos>> how) {
		GlobalPos at = GlobalPos.of(p.level().dimension(), pos);
		var run = how.get(GADGETS.getOrDefault(at, ""));
		int now = p.level().getServer().getTickCount();
		if (run != null && Director.allowed(p) && RESTING.getOrDefault(at, 0) <= now && ours(p.level(), pos)) {
			RESTING.put(at, now + 15);
			new Ctx(p).later(1, n -> run.accept(n, pos));
		}
	}

	public static void tick(MinecraftServer server) {
		OLD.forEach(Entity::discard);
		OLD.clear();
		if (!GADGETS.isEmpty()) {
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				BlockPos on = p.blockPosition();
				if (!on.equals(STOOD.put(p.getUUID(), on)) && p.onGround()) {
					use(p, on, STEP);
				}
			}
		}
		if (dirty && server.getTickCount() % 1200 == 0) {
			save(server);
		}
	}

	// ---- putting it all back

	/** Takes away everything any prank ever left in this world. Whatever people have since built or changed there stays. */
	public static String tidy(MinecraftServer server) {
		int many = CHANGES.size() + LEFT.size();
		Map<GlobalPos, Change> all = new LinkedHashMap<>(CHANGES);
		CHANGES.clear();
		GADGETS.clear();
		List.copyOf(LEFT).forEach(Entity::discard);
		LEFT.clear();
		tidies++;
		dirty = true;
		// Last in, first out, so nothing loses what it's standing on.
		List<GlobalPos> order = new ArrayList<>(all.keySet()).reversed();
		for (GlobalPos at : order) {
			ServerLevel level = server.getLevel(at.dimension());
			Change change = all.get(at);
			if (level != null && level.getBlockState(at.pos()).is(change.now.getBlock())) {
				level.setBlock(at.pos(), change.was, FLAGS);
			}
		}
		save(server);
		return many == 0 ? "There was nothing to tidy" : "Tidied up " + many + (many == 1 ? " thing" : " things");
	}

	// ---- the list

	private static Path file(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve("somethingsoff-left.txt");
	}

	public static void save(MinecraftServer server) {
		if (!dirty) {
			return;
		}
		List<String> lines = new ArrayList<>(List.of("T|" + tidies));
		CHANGES.forEach((at, change) -> lines.add("B|" + place(at) + "|" + BlockStateParser.serialize(change.was) + "|" + BlockStateParser.serialize(change.now)));
		GADGETS.forEach((at, name) -> lines.add("G|" + place(at) + "|" + name));
		try {
			Files.write(file(server), lines);
			dirty = false;
		} catch (IOException e) {
			SomethingsOff.failed("saving what's been left", e);
		}
	}

	private static String place(GlobalPos at) {
		return at.dimension().identifier() + "|" + at.pos().getX() + "|" + at.pos().getY() + "|" + at.pos().getZ();
	}

	public static void load(MinecraftServer server) {
		reset();
		if (!Files.exists(file(server))) {
			return;
		}
		try {
			for (String line : Files.readAllLines(file(server))) {
				String[] a = line.split("\\|");
				if (a[0].equals("T")) {
					tidies = Integer.parseInt(a[1]);
					continue;
				}
				GlobalPos at = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, Identifier.parse(a[1])), new BlockPos(Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4])));
				if (a[0].equals("G")) {
					GADGETS.put(at, a[5]);
				} else {
					CHANGES.put(at, new Change(parse(a[5]), parse(a[6])));
				}
			}
		} catch (IOException | RuntimeException e) {
			SomethingsOff.failed("reading what's been left", e);
		}
	}

	public static void reset() {
		CHANGES.clear();
		GADGETS.clear();
		LEFT.clear();
		OLD.clear();
		RESTING.clear();
		STOOD.clear();
		tidies = 0;
		dirty = false;
	}

	/** A block written the way commands write it: {@code oak_stairs[half=top]}. */
	public static BlockState parse(String text) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, text, false).blockState();
		} catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
			throw new IllegalArgumentException("No such block: " + text, e);
		}
	}
}
