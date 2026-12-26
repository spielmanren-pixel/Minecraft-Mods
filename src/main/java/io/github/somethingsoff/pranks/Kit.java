package io.github.somethingsoff.pranks;

import com.mojang.math.Transformation;
import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Library;
import io.github.somethingsoff.Real;
import io.github.somethingsoff.TempMobs;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** The workshop: everything the pranks are made with. */
final class Kit {
	private Kit() {
	}

	static Component t(String text) {
		return Component.literal(text);
	}

	static Component t(String text, ChatFormatting... how) {
		return Component.literal(text).withStyle(how);
	}

	static String name(Ctx c) {
		return c.p.getScoreboardName();
	}

	/** Everyone near enough to see what's going on. */
	static List<ServerPlayer> crowd(Ctx c) {
		return c.level.players().stream().filter(o -> !o.isSpectator() && o.distanceTo(c.p) < 80).toList();
	}

	static int stat(Ctx c, net.minecraft.resources.Identifier which) {
		return c.p.getStats().getValue(Stats.CUSTOM.get(which));
	}

	// ---- noises, for everyone about

	static void noise(Ctx c, String id, Vec3 at, double volume, double pitch) {
		c.level.playSound(null, at.x, at.y, at.z, Fx.sound(id), SoundSource.NEUTRAL, (float) volume, (float) pitch);
	}

	/** Several in a row, written {@code sound@tick~pitch}. */
	static void noises(Ctx c, Vec3 at, double volume, String steps) {
		for (String step : steps.split(" ")) {
			String[] a = step.split("[@~]");
			c.later(Integer.parseInt(a[1]) + 1, n -> noise(n, a[0], at, volume, Double.parseDouble(a[2])));
		}
	}

	/** Notes are {@code pitch:length}, in note block clicks and ticks. {@code -} is a rest. Returns how long it lasts. */
	static int tune(Ctx c, String instrument, String notes, Vec3 at, double volume) {
		int when = 1;
		for (String note : notes.trim().split("\\s+")) {
			String[] a = note.split(":");
			if (!a[0].equals("-")) {
				double pitch = Math.pow(2, (Integer.parseInt(a[0]) - 12) / 12.0);
				c.later(when, n -> noise(n, "block.note_block." + instrument, at, volume, pitch));
			}
			when += Integer.parseInt(a[1]);
		}
		return when;
	}

	static void dust(Ctx c, String particle, Vec3 at, double spread, int count) {
		c.level.sendParticles(Fx.particle(particle), at.x, at.y, at.z, count, spread, spread, spread, 0.02);
	}

	static void crumbs(Ctx c, BlockState of, Vec3 at, double spread, int count) {
		c.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, of), at.x, at.y, at.z, count, spread, spread, spread, 0.1);
	}

	// ---- not being caught at it

	static boolean offscreen(Ctx c, Vec3 at) {
		return c.p.getLookAngle().dot(at.subtract(c.p.getEyePosition()).normalize()) < 0.25 || !c.clear(at);
	}

	/** As soon as they aren't looking at this spot. */
	static void away(Ctx c, Vec3 at, Consumer<Ctx> run) {
		var level = c.level;
		c.when(4, n -> n.level == level && offscreen(n, at) && n.p.position().distanceTo(at) < 90, run);
	}

	/** As above, then a small noise from there, so they turn round and find it. */
	static void away(Ctx c, Vec3 at, String cue, Consumer<Ctx> run) {
		away(c, at, n -> {
			run.accept(n);
			n.later(25, m -> noise(m, cue, at, 0.9, 1));
		});
	}

	/** When they come within {@code near} blocks. */
	static void close(Ctx c, Vec3 at, double near, int minutes, Consumer<Ctx> run) {
		var level = c.level;
		c.when(minutes, n -> n.level == level && n.p.position().distanceTo(at) < near, run);
	}

	// ---- finding a place

	static boolean sky(Ctx c, BlockPos pos) {
		return c.level.canSeeSky(pos);
	}

	/** An empty spot on wild ground that they could see, at least {@code min} away. */
	static BlockPos spot(Ctx c, double min, Predicate<BlockPos> also) {
		List<BlockPos> all = new ArrayList<>();
		for (BlockPos pos : c.seen(Real::wild)) {
			BlockPos up = pos.above();
			if (Real.free(c.level, up) && Real.free(c.level, up.above()) && Vec3.atCenterOf(up).distanceTo(c.p.position()) >= min && also.test(up)) {
				all.add(up);
			}
		}
		return c.any(all);
	}

	static BlockPos outdoors(Ctx c, double min) {
		return spot(c, min, up -> sky(c, up));
	}

	/** Which side of a block they'd see first. */
	static Direction towards(Ctx c, BlockPos pos) {
		Vec3 d = c.p.position().subtract(Vec3.atCenterOf(pos));
		return Math.abs(d.x) > Math.abs(d.z) ? d.x > 0 ? Direction.EAST : Direction.WEST : d.z > 0 ? Direction.SOUTH : Direction.NORTH;
	}

	/** A trunk they could see, at about head height, with nothing in front of it. */
	static BlockPos trunk(Ctx c) {
		return c.any(c.seen(s -> s.is(net.minecraft.tags.BlockTags.LOGS)).stream().filter(pos -> Math.abs(pos.getY() - c.p.getBlockY()) < 4
				&& Real.free(c.level, pos.relative(towards(c, pos))) && c.level.getBlockState(pos.above(3)).getBlock() != Blocks.AIR
				&& leafy(c, pos)).toList());
	}

	/** Part of a tree and not part of a house. */
	private static boolean leafy(Ctx c, BlockPos pos) {
		BlockPos.MutableBlockPos up = pos.mutable();
		for (int i = 0; i < 24 && c.level.getBlockState(up).is(net.minecraft.tags.BlockTags.LOGS); i++) {
			up.move(0, 1, 0);
		}
		BlockState top = c.level.getBlockState(up);
		return top.is(net.minecraft.tags.BlockTags.LEAVES) && !top.getValueOrElse(BlockStateProperties.PERSISTENT, false);
	}

	/** The bottom half of a door nearby, or null. */
	static BlockPos door(Ctx c) {
		return c.any(c.seen(s -> s.is(net.minecraft.tags.BlockTags.WOODEN_DOORS)).stream()
				.filter(pos -> c.level.getBlockState(pos).getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER).toList());
	}

	/** Turns their head towards something they'd otherwise miss, and anyone's who's with them. Their mouse still works. */
	static void gaze(Ctx c, Vec3 at) {
		for (ServerPlayer o : by(c, c.p.position(), 20)) {
			Vec3 way = at.subtract(o.getEyePosition());
			float yaw = net.minecraft.util.Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-way.x, way.z)) - o.getYRot());
			float pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())) - o.getXRot();
			if (Math.abs(yaw) < 18 && Math.abs(pitch) < 12) {
				continue;
			}
			Ctx n = new Ctx(o);
			for (int i = 0; i < 8; i++) {
				n.later(i + 1, m -> Fx.nudge(m.p, yaw / 8, pitch / 8));
			}
		}
	}

	/** Opens or shuts a door, the whole of it. */
	static void swing(Ctx c, BlockPos lower, boolean open) {
		for (BlockPos pos : List.of(lower, lower.above())) {
			BlockState s = c.level.getBlockState(pos);
			if (s.hasProperty(DoorBlock.OPEN)) {
				Real.alter(c, pos, s.setValue(DoorBlock.OPEN, open));
			}
		}
		noise(c, open ? "block.wooden_door.open" : "block.wooden_door.close", Vec3.atCenterOf(lower), 0.6, 1);
	}

	/** They're somewhere someone lives. */
	static boolean home(Ctx c) {
		return !c.seen(s -> s.is(net.minecraft.tags.BlockTags.BEDS) || s.is(Blocks.CHEST) || s.is(Blocks.CRAFTING_TABLE) || s.is(Blocks.FURNACE) || s.is(net.minecraft.tags.BlockTags.WOODEN_DOORS)).isEmpty();
	}

	/** An empty bit of floor indoors, or null. */
	static BlockPos indoors(Ctx c, double min) {
		if (!home(c)) {
			return null;
		}
		List<BlockPos> all = new ArrayList<>();
		for (BlockPos pos : c.seen(s -> s.isSolidRender())) {
			BlockPos up = pos.above();
			if (c.level.getBlockState(up).isAir() && c.level.getBlockState(up.above()).isAir() && !sky(c, up)
					&& Math.abs(up.getY() - c.p.getBlockY()) < 3 && Vec3.atCenterOf(up).distanceTo(c.p.position()) >= min
					&& Direction.Plane.HORIZONTAL.stream().noneMatch(d -> c.level.getBlockState(up.relative(d)).is(net.minecraft.tags.BlockTags.DOORS))) {
				all.add(up);
			}
		}
		return c.any(all);
	}

	record Box(BlockPos pos, Container in) {
		int things() {
			int many = 0;
			for (int i = 0; i < in.getContainerSize(); i++) {
				many += in.getItem(i).isEmpty() ? 0 : 1;
			}
			return many;
		}

		/** Adds something to an empty slot. Never on top of what's there. */
		boolean add(Ctx c, ItemStack what) {
			List<Integer> free = new ArrayList<>();
			for (int i = 0; i < in.getContainerSize(); i++) {
				if (in.getItem(i).isEmpty()) {
					free.add(i);
				}
			}
			if (free.isEmpty()) {
				return false;
			}
			in.setItem(c.any(free), what);
			in.setChanged();
			return true;
		}
	}

	/** A chest or barrel nearby with at least this many things in it, that nobody has open. */
	static Box box(Ctx c, int things) {
		if (c.level.players().stream().anyMatch(o -> o.containerMenu != o.inventoryMenu && o.distanceTo(c.p) < 24)) {
			return null;
		}
		return c.any(c.findAll(s -> s.is(Blocks.CHEST) || s.is(Blocks.BARREL)).stream()
				.filter(pos -> !Real.ours(c.level, pos) && c.level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity be && be.getLootTable() == null)
				.map(pos -> new Box(pos, (Container) c.level.getBlockEntity(pos))).filter(b -> b.things() >= things).toList());
	}

	// ---- building

	/** Somewhere to build. {@code x} goes right, {@code y} up and {@code z} towards whoever is looking, all from the middle of the front edge. */
	record Site(BlockPos base, Direction front, BlockState ground) {
		Rotation turn() {
			return switch (front) {
				case WEST -> Rotation.CLOCKWISE_90;
				case NORTH -> Rotation.CLOCKWISE_180;
				case EAST -> Rotation.COUNTERCLOCKWISE_90;
				default -> Rotation.NONE;
			};
		}

		BlockPos at(int x, int y, int z) {
			return base.offset(new BlockPos(x, y, z).rotate(turn()));
		}

		Vec3 mid(double x, double y, double z) {
			Vec3 right = front.getCounterClockWise().getUnitVec3(), out = front.getUnitVec3();
			return Vec3.atBottomCenterOf(base).add(right.scale(x)).add(0, y, 0).add(out.scale(z));
		}

		float yaw() {
			return front.toYRot();
		}

		private boolean fits(Ctx c, int wide, int deep, int high) {
			int uneven = 0;
			for (int x = -(wide / 2); x < wide - wide / 2; x++) {
				for (int z = 1 - deep; z <= 0; z++) {
					BlockPos pos = at(x, 0, z);
					if (!c.level.isLoaded(pos)) {
						return false;
					}
					BlockState here = c.level.getBlockState(pos), under = c.level.getBlockState(pos.below());
					if (Real.wild(here) && !under.isAir()) {
						uneven++;
					} else if (!Real.free(c.level, pos)) {
						return false;
					} else if (!Real.wild(under)) {
						if (!Real.free(c.level, pos.below()) || !Real.wild(c.level.getBlockState(pos.below(2)))) {
							return false;
						}
						uneven++;
					}
					for (int y = 1; y < high; y++) {
						if (!Real.free(c.level, at(x, y, z))) {
							return false;
						}
					}
				}
			}
			return uneven * 2 <= wide * deep;
		}

		/** Evens out the ground. */
		void level(Ctx c, int wide, int deep) {
			for (int x = -(wide / 2); x < wide - wide / 2; x++) {
				for (int z = 1 - deep; z <= 0; z++) {
					BlockPos pos = at(x, 0, z);
					boolean bump = Real.wild(c.level.getBlockState(pos));
					if (bump) {
						Real.swap(c, pos, Blocks.AIR.defaultBlockState());
					}
					if (bump || !Real.wild(c.level.getBlockState(pos.below()))) {
						Real.swap(c, pos.below(), ground);
					}
				}
			}
		}
	}

	/** Flattish wild ground with room for something this size, or null. It faces them. */
	static Site site(Ctx c, int wide, int deep, int high, double angle, double spread, int min, int max) {
		for (int tries = 0; tries < 40; tries++) {
			Vec3 at = c.offset(angle + (c.rnd.nextDouble() * 2 - 1) * spread, c.between(min, max), 0);
			BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable().move(0, 5, 0);
			if (!c.level.isLoaded(pos)) {
				continue;
			}
			for (int i = 0; i < 12; i++, pos.move(0, -1, 0)) {
				BlockState ground = c.level.getBlockState(pos.below());
				if (Real.wild(ground) && Real.free(c.level, pos)) {
					Site site = new Site(pos.immutable(), towards(c, pos), ground);
					if (site.fits(c, wide, deep, high) && c.clear(Vec3.atCenterOf(site.at(0, high > 1 ? 1 : 0, 0)))) {
						return site;
					}
					break;
				}
			}
		}
		return null;
	}

	static Map<Character, BlockState> key(String key) {
		Map<Character, BlockState> out = new HashMap<>();
		for (String part : key.split(" ")) {
			out.put(part.charAt(0), Real.parse(part.substring(2)));
		}
		return out;
	}

	/**
	 * Builds from the bottom up. The key goes {@code p=oak_planks s=oak_stairs[facing=south]}, where south is towards whoever is looking.
	 * Each layer is rows split by slashes, back row first, as seen from above with them at the bottom. Dots are gaps.
	 */
	static List<BlockPos> build(Ctx c, Site s, String key, String... layers) {
		Map<Character, BlockState> of = key(key);
		String[] first = layers[0].split("/");
		s.level(c, first[0].length(), first.length);
		List<BlockPos> done = new ArrayList<>();
		for (int y = 0; y < layers.length; y++) {
			String[] rows = layers[y].split("/");
			for (int row = 0; row < rows.length; row++) {
				for (int col = 0; col < rows[row].length(); col++) {
					BlockState state = of.get(rows[row].charAt(col));
					BlockPos pos = s.at(col - rows[row].length() / 2, y, row - rows.length + 1);
					if (state != null && Real.put(c, pos, state.rotate(s.turn()))) {
						done.add(pos);
					}
				}
			}
		}
		Real.settle(c.level, done);
		return done;
	}

	/** One block of a build, turned to face the right way. */
	static boolean put(Ctx c, Site s, int x, int y, int z, String state) {
		return Real.put(c, s.at(x, y, z), Real.parse(state).rotate(s.turn()));
	}

	/** Swaps the ground, back row first. */
	static void ground(Ctx c, Site s, String key, String rows) {
		Map<Character, BlockState> of = key(key);
		String[] all = rows.split("/");
		for (int row = 0; row < all.length; row++) {
			for (int col = 0; col < all[row].length(); col++) {
				BlockState state = of.get(all[row].charAt(col));
				if (state != null) {
					Real.swap(c, s.at(col - all[row].length() / 2, -1, row - all.length + 1), state.rotate(s.turn()));
				}
			}
		}
	}

	/** Words on a sign, lines split by bars. Nobody can edit it afterwards. */
	static void write(Ctx c, BlockPos pos, String text) {
		if (c.level.getBlockEntity(pos) instanceof SignBlockEntity sign && Real.ours(c.level, pos)) {
			String[] lines = text.split("\\|");
			var made = sign.getText(SignTextSlot.FRONT).asMutable();
			for (int i = 0; i < 4; i++) {
				made.setLine(i, t(i < lines.length ? lines[i] : ""));
			}
			sign.setText(made.asImmutable(), SignTextSlot.FRONT);
			sign.setWaxed(true);
			sign.setChanged();
			c.level.sendBlockUpdated(pos, sign.getBlockState(), sign.getBlockState(), 2);
		}
	}

	/** A standing sign facing them. */
	static boolean sign(Ctx c, BlockPos pos, String wood, String text) {
		if (!c.level.getBlockState(pos.below()).isFaceSturdy(c.level, pos.below(), Direction.UP)) {
			return false;
		}
		int turn = Math.round((towards(c, pos).toYRot()) / 22.5f) & 15;
		if (!Real.put(c, pos, Real.parse(wood + "_sign[rotation=" + turn + "]"))) {
			return false;
		}
		write(c, pos, text);
		return true;
	}

	static void sign(Ctx c, Site s, int x, int y, int z, String wood, String text) {
		if (put(c, s, x, y, z, wood + "_sign[rotation=0]")) {
			write(c, s.at(x, y, z), text);
		}
	}

	static void wallSign(Ctx c, Site s, int x, int y, int z, String wood, String text) {
		if (put(c, s, x, y, z, wood + "_wall_sign[facing=south]")) {
			write(c, s.at(x, y, z), text);
		}
	}

	static void fill(Ctx c, BlockPos pos, ItemStack... what) {
		if (c.level.getBlockEntity(pos) instanceof Container in && Real.ours(c.level, pos)) {
			Box box = new Box(pos, in);
			for (ItemStack stack : what) {
				box.add(c, stack);
			}
		}
	}

	// ---- items

	static ItemStack item(String id, int count) {
		return new ItemStack(Fx.item(id), count);
	}

	static ItemStack item(String id, String name, String... about) {
		ItemStack made = Fx.named(item(id, 1), name);
		if (about.length > 0) {
			made.set(DataComponents.LORE, new ItemLore(Arrays.stream(about).map(l -> t(l, ChatFormatting.GRAY)).toList()));
		}
		return made;
	}

	static ItemStack book(String title, String author, String... pages) {
		ItemStack made = new ItemStack(Items.WRITTEN_BOOK);
		made.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title), author, 0,
				Arrays.stream(pages).map(p -> Filterable.passThrough(t(p))).toList(), true));
		return made;
	}

	/** Really drops something, for anyone to pick up. */
	static ItemEntity drop(Ctx c, Vec3 at, ItemStack what, Vec3 push) {
		ItemEntity e = new ItemEntity(c.level, at.x, at.y, at.z, what, push.x, push.y, push.z);
		e.setDefaultPickUpDelay();
		c.level.addFreshEntity(e);
		return e;
	}

	/** Throws something to them. */
	static ItemEntity toss(Ctx c, Vec3 from, ItemStack what) {
		Vec3 way = c.p.position().add(0, 1, 0).subtract(from);
		double far = Math.max(1, way.horizontalDistance());
		return drop(c, from, what, new Vec3(way.x * 0.085, 0.2 + way.y * 0.03 + far * 0.012, way.z * 0.085));
	}

	// ---- creatures

	/** A real one that stays. Null if there are enough about already. */
	static <T extends Entity> T stay(Ctx c, String type, Vec3 at, Consumer<T> setup) {
		return Real.leave(c, Fx.<T>mob(type), at, setup);
	}

	/** A real one that's only there for the show. */
	static <T extends Entity> T actor(Ctx c, String type, Vec3 at, Consumer<T> setup) {
		return TempMobs.spawn(c.level, Fx.<T>mob(type), at, e -> {
			if (e instanceof Mob mob) {
				mob.removeFreeWill();
			}
			if (e instanceof Chicken hen) {
				hen.eggTime = 1000000;
			}
			setup.accept(e);
		});
	}

	/** An actor who does as they're told and stays put. */
	static <T extends Entity> T extra(Ctx c, String type, Vec3 at, Vec3 looking, String name) {
		return actor(c, type, at, e -> {
			if (e instanceof Mob mob) {
				mob.setNoAi(true);
			}
			call(e, name);
			Fx.face(e, looking.add(0, 1.5, 0));
			e.setYBodyRot(e.getYRot());
		});
	}

	static void call(Entity e, String name) {
		if (name != null) {
			e.setCustomName(t(name));
			e.setCustomNameVisible(true);
		}
	}

	static void size(Entity e, double scale) {
		if (e instanceof LivingEntity living && living.getAttribute(Attributes.SCALE) != null) {
			living.getAttribute(Attributes.SCALE).setBaseValue(scale);
		}
	}

	static void wear(Entity e, EquipmentSlot slot, String item) {
		if (e instanceof LivingEntity living) {
			living.setItemSlot(slot, item(item, 1));
			if (e instanceof Mob mob) {
				mob.setDropChance(slot, 0);
			}
		}
	}

	static void turn(Entity e, Vec3 at) {
		Fx.face(e, at);
		e.setYBodyRot(e.getYRot());
	}

	static void go(Entity e, Vec3 to, double speed) {
		if (e instanceof Mob mob && !mob.isRemoved()) {
			mob.setNoAi(false);
			mob.getNavigation().moveTo(to.x, to.y, to.z, speed);
		}
	}

	/** Puts words over something's head for a while, then its own name back. */
	static void say(Ctx c, Entity e, String words, int ticks) {
		if (e == null || e.isRemoved()) {
			return;
		}
		Component was = e.getCustomName();
		boolean shown = e.isCustomNameVisible();
		call(e, words);
		c.undo(ticks, n -> {
			if (e.getCustomName() != null && e.getCustomName().getString().equals(words)) {
				e.setCustomName(was);
				e.setCustomNameVisible(shown);
			}
		});
	}

	/** Several lines one after another, split by bars, with a noise to go with each. */
	static int lines(Ctx c, Entity e, String voice, int start, int each, String words) {
		int when = start;
		for (String line : words.split("\\|")) {
			c.later(Math.max(1, when), n -> {
				if (e != null && !e.isRemoved()) {
					say(n, e, line, each - 2);
					noise(n, voice, e.position(), 0.9, 0.9 + n.rnd.nextDouble() * 0.2);
				}
			});
			when += each;
		}
		return when;
	}

	/** Someone who looks just like them. */
	static Mannequin twin(Ctx c, ServerPlayer who, Vec3 at) {
		return actor(c, "mannequin", at, (Mannequin m) -> Fx.lookLike(m, who));
	}

	// ---- things made of nothing

	/** Something built out of floating blocks that can fly about in one piece. */
	record Prop(List<Display> parts) {
		void glide(Vec3 to, float yaw, int ticks) {
			// Anything that goes over 64 blocks in one move just appears at the other end, so long trips go in stages.
			Vec3 from = at();
			int legs = Math.max(1, (int) Math.ceil(from.distanceTo(to) / 40));
			for (int i = 1; i <= legs; i++) {
				Vec3 stop = from.lerp(to, (double) i / legs);
				int took = ticks * i / legs - ticks * (i - 1) / legs;
				if (i == 1) {
					move(stop, yaw, took);
				} else {
					io.github.somethingsoff.Sched.later(null, ticks * (i - 1) / legs, () -> move(stop, yaw, took));
				}
			}
		}

		private void move(Vec3 to, float yaw, int ticks) {
			for (Display d : parts) {
				if (!d.isRemoved()) {
					d.setPosRotInterpolationDuration(Math.min(59, ticks));
					d.snapTo(to.x, to.y, to.z, yaw, 0);
				}
			}
		}

		Vec3 at() {
			return parts.isEmpty() ? Vec3.ZERO : parts.getFirst().position();
		}

		void gone() {
			parts.forEach(Entity::discard);
		}
	}

	/** Same notation as {@link #build}, at any size. The front row faces the way it's turned. Runs of one block become one piece, to go easy on everyone's computer. */
	static Prop prop(Ctx c, Vec3 at, float yaw, float scale, String key, String... layers) {
		Map<Character, BlockState> of = key(key);
		List<Display> parts = new ArrayList<>();
		for (int y = 0; y < layers.length; y++) {
			String[] rows = layers[y].split("/");
			for (int row = 0; row < rows.length; row++) {
				String line = rows[row];
				for (int col = 0; col < line.length(); ) {
					int end = col + 1;
					while (end < line.length() && line.charAt(end) == line.charAt(col)) {
						end++;
					}
					BlockState state = of.get(line.charAt(col));
					if (state != null) {
						Vector3f move = new Vector3f((col - line.length() / 2f) * scale, y * scale, (row - rows.length / 2f) * scale);
						Vector3f size = new Vector3f((end - col) * scale, scale, scale);
						Display.BlockDisplay d = actor(c, "block_display", at, (Display.BlockDisplay e) -> {
							e.setYRot(yaw);
							e.setBlockState(state);
							e.setTransformation(new Transformation(move, new Quaternionf(), size, new Quaternionf()));
						});
						if (d != null) {
							parts.add(d);
						}
					}
					col = end;
				}
			}
		}
		return new Prop(parts);
	}

	/** Floating words that always face whoever is reading. */
	static Display.TextDisplay words(Ctx c, Vec3 at, Component text, float scale) {
		return actor(c, "text_display", at, (Display.TextDisplay e) -> {
			e.setText(text);
			e.setBillboardConstraints(Display.BillboardConstraints.CENTER);
			e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
		});
	}

	/** One floating item. */
	static Display.ItemDisplay floating(Ctx c, Vec3 at, float yaw, ItemStack what, float scale) {
		return actor(c, "item_display", at, (Display.ItemDisplay e) -> {
			e.setYRot(yaw);
			e.setItemStack(what);
			e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
		});
	}

	static void gone(Ctx c, int ticks, Entity... all) {
		c.undo(ticks, n -> {
			for (Entity e : all) {
				if (e != null) {
					e.discard();
				}
			}
		});
	}

	static void gone(Ctx c, int ticks, Prop prop) {
		c.undo(ticks, n -> prop.gone());
	}

	// ---- everyone's screen

	/** A bar along the top for everyone near. */
	static ServerBossEvent bar(Ctx c, String name, double full, BossEvent.BossBarColor colour, int ticks) {
		var bar = new ServerBossEvent(java.util.UUID.randomUUID(), t(name), colour, BossEvent.BossBarOverlay.PROGRESS);
		bar.setProgress((float) full);
		crowd(c).forEach(bar::addPlayer);
		c.undo(ticks, n -> bar.removeAllPlayers());
		return bar;
	}

	static void title(Ctx c, String big, String small, int stay, ChatFormatting... how) {
		crowd(c).forEach(o -> Fx.title(o, t(big, how), t(small), stay));
	}

	static void hint(Ctx c, String text) {
		crowd(c).forEach(o -> Fx.hint(o, t(text)));
	}

	static void chat(Ctx c, String text) {
		crowd(c).forEach(o -> Fx.chat(o, t(text)));
	}

	/** Fireworks that hurt nobody. */
	static void firework(Ctx c, Vec3 at, int colour) {
		// The biggest kind, or trails, would put thousands of sparks on screen and slow the game down.
		ItemStack rocket = item("firework_rocket", 1);
		var burst = new net.minecraft.world.item.component.FireworkExplosion(c.any(List.of(net.minecraft.world.item.component.FireworkExplosion.Shape.SMALL_BALL, net.minecraft.world.item.component.FireworkExplosion.Shape.STAR, net.minecraft.world.item.component.FireworkExplosion.Shape.CREEPER, net.minecraft.world.item.component.FireworkExplosion.Shape.BURST)),
				it.unimi.dsi.fastutil.ints.IntList.of(colour), it.unimi.dsi.fastutil.ints.IntList.of(0xFFFFFF), false, true);
		rocket.set(DataComponents.FIREWORKS, new net.minecraft.world.item.component.Fireworks(1, List.of(burst)));
		TempMobs.spawn(c.level, Fx.<net.minecraft.world.entity.projectile.FireworkRocketEntity>mob("firework_rocket"), at, e -> e.getEntityData().set(net.minecraft.world.entity.projectile.FireworkRocketEntity.DATA_ID_FIREWORKS_ITEM, rocket));
	}

	/** Lightning that's all show. */
	static void lightning(Ctx c, Vec3 at) {
		TempMobs.spawn(c.level, Fx.<net.minecraft.world.entity.LightningBolt>mob("lightning_bolt"), at, e -> e.setVisualOnly(true));
	}

	static void boom(Ctx c, Vec3 at) {
		dust(c, "explosion_emitter", at, 0, 1);
		noise(c, "entity.generic.explode", at, 3, 0.8);
	}

	static final int[] BRIGHT = {0xFF4040, 0xFFB030, 0xFFFF40, 0x40FF60, 0x40C0FF, 0xC060FF};

	static void party(Ctx c, Vec3 at, int many) {
		for (int i = 0; i < many; i++) {
			c.later(1 + i * 8, n -> firework(n, at.add(n.rnd.nextDouble() * 10 - 5, 0, n.rnd.nextDouble() * 10 - 5), BRIGHT[n.rnd.nextInt(BRIGHT.length)]));
		}
	}

	/** Throws them up in the air. They land softly. */
	static void launch(ServerPlayer p, double up) {
		Fx.shove(p, 0, up, 0);
	}

	/** Someone nearby who could be blamed, or a stranger. */
	static String someone(Ctx c) {
		ServerPlayer f = c.friend();
		return f == null ? "Brian" : f.getScoreboardName();
	}

	static BlockState state(String s) {
		return Real.parse(s);
	}


	// ---- things that hurt

	/** Really hurts, in half hearts. It always leaves them at least two hearts, so nobody ever dies of a joke. */
	static boolean hurt(ServerPlayer p, double much, String how) {
		float most = Math.min((float) much, p.getHealth() + p.getAbsorptionAmount() - 4);
		if (most < 1 || p.hasInfiniteMaterials() || !p.isAlive()) {
			return false;
		}
		var types = p.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE);
		var type = Library.find(types.get(net.minecraft.resources.Identifier.parse(how)), types.getOrThrow(net.minecraft.world.damagesource.DamageTypes.GENERIC), "damage " + how);
		return p.hurtServer(p.level(), new net.minecraft.world.damagesource.DamageSource(type), most);
	}

	static boolean hurt(Ctx c, double much, String how) {
		return hurt(c.p, much, how);
	}

	/** A real potion effect, a strength of 0 being the weakest. It stops when everything else does. */
	static void effect(Ctx c, String id, int ticks, int strength) {
		var what = Library.find(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse(id)), net.minecraft.world.effect.MobEffects.LUCK, "effect " + id);
		if (c.p.hasEffect(what)) {
			return;
		}
		c.p.addEffect(new net.minecraft.world.effect.MobEffectInstance(what, ticks, strength, false, false, false));
		c.undo(ticks, n -> n.p.removeEffect(what));
	}

	/** Everyone close to this spot. */
	static List<ServerPlayer> by(Ctx c, Vec3 at, double range) {
		return c.level.players().stream().filter(o -> !o.isSpectator() && o.position().distanceTo(at) < range && io.github.somethingsoff.Director.allowed(o)).toList();
	}
}
