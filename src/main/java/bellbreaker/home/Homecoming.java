package bellbreaker.home;

import bellbreaker.Bellbreaker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/**
 * After the ending: everybody is back in the ordinary block world, as an ordinary player, and the canyon's creatures have come
 * along. Three bells came too. Ringing one brings a siege, surviving it wins the bell, and with all three won any bell calls the
 * big one, wherever the players have dug in.
 */
public final class Homecoming {
	/** Crawler, burster, lobber, shellback, kite, delver, bull. */
	private static final List<EntityType<? extends Beast>> KINDS = List.of(Beasts.CRAWLER, Beasts.BURSTER, Beasts.LOBBER, Beasts.SHELLBACK, Beasts.KITE, Beasts.DELVER, Beasts.BULL);
	private static final int[][][] SIEGES = {
		{{4, 0, 0, 0, 0, 0, 0}, {4, 0, 1, 0, 1, 0, 0}, {4, 2, 2, 0, 0, 0, 0}},
		{{4, 0, 1, 0, 2, 0, 0}, {3, 2, 0, 1, 0, 1, 0}, {5, 0, 2, 1, 2, 1, 0}},
		{{5, 2, 0, 0, 0, 2, 0}, {4, 0, 2, 2, 2, 0, 0}, {3, 2, 0, 1, 2, 1, 0}, {4, 0, 1, 0, 0, 1, 1}},
	};
	/** What the Bellwether calls. */
	private static final int[][] CALLS = {{3, 0, 0, 0, 2, 0, 0}, {2, 2, 1, 0, 0, 0, 0}, {2, 0, 0, 1, 1, 1, 0}, {3, 1, 1, 0, 2, 0, 0}, {0, 2, 0, 2, 0, 1, 0}};
	/** What wanders about between fights, by bells won. */
	private static final int[][] PACKS = {{1, 0, 0, 0, 0, 0, 0}, {2, 0, 0, 0, 0, 0, 0}, {1, 1, 0, 0, 0, 0, 0}, {0, 0, 1, 0, 1, 0, 0}, {2, 0, 1, 0, 0, 0, 0}, {1, 0, 0, 0, 0, 1, 0}, {0, 0, 0, 1, 2, 0, 0}, {2, 2, 0, 0, 0, 0, 0}, {1, 0, 1, 0, 0, 1, 0}, {1, 0, 0, 2, 0, 0, 0}};
	private static final String[] NAMES = {"The First Bell", "The Second Bell", "The Third Bell"};

	private static Chapter chapter;
	private static Siege siege;
	private static final Map<UUID, Integer> nextPack = new HashMap<>();
	/** Looking for good ground takes a moment, so it happens on the side. */
	private static CompletableFuture<List<BlockPos>> places;
	private static int ticks;

	private Homecoming() {}

	/** The canyon used to be the whole Overworld. Those worlds have nowhere to go home to. */
	public static boolean possible(MinecraftServer server) {
		return !Bellbreaker.isCanyon(server.overworld()) && server.getLevel(Bellbreaker.CANYON_LEVEL) != null;
	}

	public static Chapter chapter(MinecraftServer server) {
		if (chapter == null) chapter = server.getDataStorage().computeIfAbsent(Chapter.TYPE);
		return chapter;
	}

	private static boolean on(MinecraftServer server) {
		return possible(server) && chapter(server).begun;
	}

	public static void register() {
		Beasts.init();
		ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> {
			if (on(player.level().getServer())) compass(player, true);
		});
		ServerPlayerEvents.JOIN.register(player -> {
			if (on(player.level().getServer()) && !Bellbreaker.isCanyon(player.level())) welcome(player);
		});
		// A bell that has not been won cannot be carried off. Trying counts as ringing it.
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> {
			if (!(level instanceof ServerLevel l) || !on(l.getServer()) || chapter.won > 2 || chapter.bells.size() < 3 || !pos.equals(chapter.bells.get(chapter.won)) || l.dimension() != Level.OVERWORLD) return true;
			rung(l, pos, player);
			return false;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Beast && source.getEntity() instanceof ServerPlayer p) award(p, "fend");
		});
	}

	public static void reset() {
		chapter = null;
		siege = null;
		nextPack.clear();
		places = null;
		ticks = 0;
	}

	// --- the way home ---

	/** While the ending plays: decides where the bells hang and has that land made. */
	public static void prepare(MinecraftServer server) {
		if (!possible(server)) return;
		Chapter c = chapter(server);
		ServerLevel level = server.overworld();
		if (c.bells.isEmpty()) {
			if (places == null) places = CompletableFuture.supplyAsync(() -> place(level));
			if (places.isDone()) settle(level, c);
		}
		if (ticks++ % 100 == 0) {
			level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(level.getRespawnData().pos()), 5);
			for (BlockPos b : c.bells) level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(b), 2);
		}
	}

	/** Dry, level ground, each further out than the last and in another direction. */
	private static List<BlockPos> place(ServerLevel level) {
		List<BlockPos> bells = new ArrayList<>();
		BlockPos spawn = level.getRespawnData().pos();
		RandomSource random = RandomSource.create(level.getSeed() ^ 0xBE11);
		var source = level.getChunkSource();
		double turn = random.nextDouble() * Math.PI * 2;
		for (int i = 0; i < 3; i++) {
			BlockPos best = null;
			double least = 1e9;
			for (int k = 0; k < 90 && (k < 28 || least > 14); k++) { // when the chosen side is all sea or cliffs, any side will do
				double a = turn + i * Math.PI * 2 / 3 + (random.nextDouble() - 0.5) * (k < 28 ? 1.8 : 6.28), d = 100 + 75 * i + random.nextInt(k < 14 ? 50 : 100);
				int x = spawn.getX() + (int) (Math.cos(a) * d), z = spawn.getZ() + (int) (Math.sin(a) * d), low = 999, high = -999;
				int[] ys = new int[17];
				for (int n = 0; n < 17; n++) { // the middle, a ring close by and one where the fight will reach
					double b = n * Math.PI / 4, r = n == 0 ? 0 : n < 9 ? 9 : 22;
					int y = ys[n] = source.getGenerator().getFirstOccupiedHeight(x + (int) (r * Math.cos(b)), z + (int) (r * Math.sin(b)), Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState());
					low = Math.min(low, y);
					high = Math.max(high, y);
				}
				java.util.Arrays.sort(ys);
				double bad = high - low + Math.max(0, level.getSeaLevel() + 1 - low) * 6 + k * 0.05;
				if (bad < least) {
					least = bad;
					best = new BlockPos(x, Math.max(ys[8], level.getSeaLevel()), z);
				}
			}
			bells.add(best);
		}
		return bells;
	}

	private static void settle(ServerLevel level, Chapter c) {
		if (!c.bells.isEmpty()) return;
		c.bells.addAll(places == null ? place(level) : places.join());
		c.setDirty();
	}

	/** The ending is over. Everybody in the canyon wakes up at home. */
	public static void begin(MinecraftServer server) {
		Chapter c = chapter(server);
		ServerLevel level = server.overworld();
		settle(level, c);
		if (!c.begun) {
			c.begun = true;
			for (int i = 0; i < 3; i++) c.bells.set(i, Shrine.build(level, c.bells.get(i), i));
			c.setDirty();
			command(server, "time set day");
			command(server, "weather clear");
		}
	}

	private static void command(MinecraftServer server, String line) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), line);
	}

	/** Out of the canyon, into the ordinary world. */
	public static void send(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		ServerLevel level = server.overworld();
		RandomSource random = level.getRandom();
		BlockPos spawn = level.getRespawnData().pos();
		Vec3 at = null;
		for (int i = 0; i < 160 && at == null; i++) {
			int r = 2 + i / 5, x = spawn.getX() + random.nextInt(2 * r + 1) - r, z = spawn.getZ() + random.nextInt(2 * r + 1) - r;
			level.getChunk(x >> 4, z >> 4);
			at = floor(level, x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1, z, 3, Beasts.DELVER);
			// Under the open sky if there is any nearby.
			if (at != null && i < 130 && !level.canSeeSky(BlockPos.containing(at).above())) at = null;
		}
		if (at == null) at = Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, spawn));
		player.teleport(new TeleportTransition(level, at, Vec3.ZERO, facing(at, chapter(server)), 0, TeleportTransition.DO_NOTHING));
		welcome(player);
	}

	/** Toward the first bell. */
	private static float facing(Vec3 at, Chapter c) {
		BlockPos b = c.bells.get(Math.min(c.won, 2));
		return (float) Math.toDegrees(Math.atan2(at.x - b.getX(), b.getZ() - at.z));
	}

	/** The first time somebody stands in the block world. */
	private static void welcome(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		Chapter c = chapter(server);
		String id = player.getUUID().toString();
		if (c.home.contains(id)) return;
		c.home.add(id);
		c.setDirty();
		player.setGameMode(server.getDefaultGameType());
		player.setHealth(player.getMaxHealth());
		player.getFoodData().setFoodLevel(20);
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 4, false, false));
		nextPack.put(player.getUUID(), 20 * 40);
		award(player, "root");
		compass(player, true);
		title(player, Component.literal("Home"), Component.literal("Nothing followed you. Probably."), 80);
	}

	// --- signs ---

	private static final String MARK = "bellbreaker_compass";

	private static boolean ours(ItemStack s) {
		return s.is(Items.COMPASS) && s.has(DataComponents.CUSTOM_DATA) && s.get(DataComponents.CUSTOM_DATA).copyTag().contains(MARK);
	}

	/** Every player has a compass that points to the next bell. Lost ones come back with the next life. */
	private static void compass(ServerPlayer player, boolean give) {
		Chapter c = chapter(player.level().getServer());
		ItemStack found = null;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (ours(player.getInventory().getItem(i))) found = player.getInventory().getItem(i);
		if (c.won > 2 || c.bells.size() < 3) {
			if (found != null) found.shrink(1);
			return;
		}
		if (found == null) {
			if (!give) return;
			found = new ItemStack(Items.COMPASS);
			CompoundTag tag = new CompoundTag();
			tag.putBoolean(MARK, true);
			found.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
			found.set(DataComponents.CUSTOM_NAME, Component.literal("Bell Compass").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GOLD)));
			point(found, c);
			player.getInventory().add(found);
		} else point(found, c);
	}

	private static void point(ItemStack compass, Chapter c) {
		var to = new LodestoneTracker(Optional.of(GlobalPos.of(Level.OVERWORLD, c.bells.get(c.won))), false);
		if (!to.equals(compass.get(DataComponents.LODESTONE_TRACKER))) compass.set(DataComponents.LODESTONE_TRACKER, to);
	}

	private static void title(ServerPlayer p, Component big, Component small, int stay) {
		p.connection.send(new ClientboundSetTitlesAnimationPacket(10, stay, 25));
		p.connection.send(new ClientboundSetSubtitleTextPacket(small));
		p.connection.send(new ClientboundSetTitleTextPacket(big));
	}

	private static void award(ServerPlayer player, String name) {
		var a = player.level().getServer().getAdvancements().get(Bellbreaker.id("home/" + name));
		if (a != null) player.getAdvancements().award(a, "done");
	}

	private static void everyone(ServerLevel level, java.util.function.Consumer<ServerPlayer> what) {
		for (ServerPlayer p : List.copyOf(level.players())) what.accept(p);
	}

	// --- every tick ---

	public static void tick(MinecraftServer server) {
		if (!on(server)) return;
		ServerLevel level = server.overworld();
		Chapter c = chapter;
		ticks++;
		if (level.players().isEmpty()) {
			if (siege != null) siege.end(level);
			return;
		}
		if (siege != null) siege.tick(level);
		if (ticks % 20 != 0) return;
		for (ServerPlayer p : level.players()) {
			compass(p, false);
			if (siege == null || !siege.near(p)) wander(level, c, p);
			if (siege == null && c.won < 3 && c.bells.size() == 3 && ticks % 280 == 0) {
				// The next bell can be heard from far off, from where it hangs.
				BlockPos b = c.bells.get(c.won);
				Vec3 d = Vec3.atCenterOf(b).subtract(p.position());
				if (d.length() < 170 && d.length() > 24) {
					Vec3 at = p.position().add(d.normalize().scale(14));
					p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.BELL_BLOCK), SoundSource.AMBIENT, at.x, at.y, at.z, (float) (0.9 - d.length() / 280), 0.7f, level.getRandom().nextLong()));
				}
			}
		}
		// Whatever happened to a bell nobody has won yet, it hangs there again.
		if (siege == null && c.won < 3 && c.bells.size() == 3) {
			BlockPos b = c.bells.get(c.won);
			if (level.isLoaded(b) && !level.getBlockState(b).is(Blocks.BELL)) Shrine.hang(level, b);
		}
	}

	/** Small packs that come out of nowhere, more of them the further things have got, and few once it is all over. */
	private static void wander(ServerLevel level, Chapter c, ServerPlayer p) {
		if (p.isSpectator() || p.isCreative() || !p.isAlive()) return;
		RandomSource random = level.getRandom();
		int left = nextPack.getOrDefault(p.getUUID(), 400) - 20;
		boolean first = left <= 0 && !p.entityTags().contains("bellbreaker_met");
		if (left <= 0) {
			left = c.over ? 20 * (300 + random.nextInt(300)) : 20 * (75 + random.nextInt(60) - 8 * c.won);
			int near = level.getEntitiesOfClass(Beast.class, p.getBoundingBox().inflate(48)).size();
			if (first) {
				p.addTag("bellbreaker_met");
				spawn(level, new int[] {2, 0, 0, 0, 0, 0, 0}, p.blockPosition(), 9, 14, false);
				title(p, Component.empty(), Component.literal("They came through with you").withStyle(ChatFormatting.GOLD), 60);
				level.playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 2, 0.6f);
			} else if (near < 6) spawn(level, PACKS[random.nextInt(Math.min(PACKS.length, 3 + 3 * c.won))], p.blockPosition(), 18, 32, false);
		}
		nextPack.put(p.getUUID(), left);
	}

	/** Puts a group down around a place, each out of its own burst of earth. */
	static List<Beast> spawn(ServerLevel level, int[] group, BlockPos about, int near, int far, boolean summoned) {
		List<Beast> out = new ArrayList<>();
		RandomSource random = level.getRandom();
		double side = random.nextDouble() * Math.PI * 2;
		for (int k = 0; k < KINDS.size(); k++)
			for (int n = 0; n < group[k]; n++) {
				Vec3 at = null;
				for (int i = 0; i < 24 && at == null; i++) {
					double a = summoned ? random.nextDouble() * Math.PI * 2 : side + (random.nextDouble() - 0.5) * 1.2, d = near + random.nextDouble() * (far - near);
					at = floor(level, about.getX() + (int) (Math.cos(a) * d), about.getY() + 10, about.getZ() + (int) (Math.sin(a) * d), 24, KINDS.get(k));
				}
				for (int i = 0; i < 30 && at == null && summoned; i++) { // water all round: up onto the bell's own ground
					double a = random.nextDouble() * Math.PI * 2, d = 3 + 5 * random.nextDouble();
					at = floor(level, about.getX() + (int) (Math.cos(a) * d), about.getY() + 3, about.getZ() + (int) (Math.sin(a) * d), 12, KINDS.get(k));
				}
				if (at == null) continue;
				Beast b = KINDS.get(k).create(level, EntitySpawnReason.EVENT);
				if (b == null) continue;
				if (b instanceof Beast.Kite) at = at.add(0, 5, 0);
				b.snapTo(at.x, at.y, at.z, random.nextFloat() * 360, 0);
				b.summoned = summoned;
				b.finalizeSpawn(level, level.getCurrentDifficultyAt(b.blockPosition()), EntitySpawnReason.EVENT, null);
				if (!level.addFreshEntity(b)) continue;
				Player target = level.getNearestPlayer(b, 48);
				if (target != null && !target.isCreative() && !target.isSpectator()) b.setTarget(target);
				BlockState ground = level.getBlockState(BlockPos.containing(at.x, at.y - 0.5, at.z));
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground.isAir() ? Blocks.RED_SAND.defaultBlockState() : ground), at.x, at.y + 0.3, at.z, 40, 0.5, 0.3, 0.5, 0.2);
				level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 0.6, at.z, 30, 0.4, 0.5, 0.4, 0.05);
				level.playSound(null, b.blockPosition(), Beasts.DIRT, SoundSource.HOSTILE, 1.5f, 0.6f);
				out.add(b);
			}
		return out;
	}

	/** Solid ground with room above it for something of this size, looking down from a height. */
	private static Vec3 floor(ServerLevel level, int x, int top, int z, int depth, EntityType<?> kind) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top, z);
		if (!level.isLoaded(p)) return null;
		for (int y = top; y > top - depth; y--) {
			p.setY(y - 1);
			BlockState below = level.getBlockState(p);
			if (!below.isFaceSturdy(level, p, net.minecraft.core.Direction.UP) || below.is(net.minecraft.tags.BlockTags.LEAVES)) continue;
			p.setY(y);
			if (!level.getFluidState(p).isEmpty()) continue;
			Vec3 at = new Vec3(x + 0.5, y, z + 0.5);
			if (level.noCollision(kind.getDimensions().makeBoundingBox(at).inflate(-0.05))) return at;
		}
		return null;
	}

	// --- bells ---

	/** Any bell in the block world was rung. */
	public static void rung(Level world, BlockPos pos, Entity by) {
		if (!(world instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || !on(level.getServer()) || siege != null || chapter.over) return;
		if (chapter.won < 3) {
			if (chapter.bells.size() == 3 && pos.equals(chapter.bells.get(chapter.won))) siege = new Siege(level, pos, chapter.won);
		} else if (by instanceof Player || by instanceof net.minecraft.world.entity.projectile.Projectile p && p.getOwner() instanceof Player) siege = new Siege(level, pos, 3);
	}

	/** For tests: what is going on at a bell, as its number, or -1. */
	public static int fighting() {
		return siege == null ? -1 : siege.bell;
	}

	/** One fight at a bell, for everybody nearby. Number three is the Bellwether, at whichever bell was rung. */
	private static final class Siege {
		private static final int REACH = 72;
		final int bell;
		private final BlockPos at;
		private final ServerBossEvent bar;
		private final List<Beast> foes = new ArrayList<>();
		private Bellwether boss;
		private int wave = -1, pause = 70, most = 1, alone, age, toll, misses;

		Siege(ServerLevel level, BlockPos at, int bell) {
			this.bell = bell;
			this.at = at;
			bar = new ServerBossEvent(UUID.randomUUID(), Component.literal(bell < 3 ? NAMES[bell] : "The Bellwether"), BossEvent.BossBarColor.YELLOW, bell < 3 ? BossEvent.BossBarOverlay.NOTCHED_6 : BossEvent.BossBarOverlay.PROGRESS);
			bar.setProgress(bell < 3 ? 1 : 0);
			sound(level, SoundEvents.BELL_RESONATE, 4, 0.7f);
			everyone(level, p -> {
				if (near(p)) title(p, bell < 3 ? Component.empty() : Component.literal("The Bellwether"), Component.literal(bell < 3 ? "They heard it" : "It heard all three").withStyle(ChatFormatting.GOLD), 50);
			});
		}

		boolean near(Player p) {
			return p.isAlive() && !p.isSpectator() && p.distanceToSqr(Vec3.atCenterOf(at)) < REACH * REACH;
		}

		private void sound(ServerLevel level, SoundEvent s, float volume, float pitch) {
			level.playSound(null, at, s, SoundSource.HOSTILE, volume, pitch);
		}

		private int[] scaled(ServerLevel level, int[] group) {
			long here = Math.max(1, level.players().stream().filter(this::near).count());
			int[] g = group.clone();
			for (int i = 0; i < g.length; i++) g[i] = (int) Math.round(g[i] * (1 + 0.5 * (here - 1)));
			return g;
		}

		void tick(ServerLevel level) {
			age++;
			if (age % 10 == 0) {
				everyone(level, p -> {
					if (near(p)) bar.addPlayer(p);
					else bar.removePlayer(p);
				});
				if (level.players().stream().noneMatch(this::near)) {
					if (++alone > 30) { // nobody left standing here: it can be rung again
						end(level);
						return;
					}
				} else alone = 0;
			}
			foes.removeIf(f -> f.isRemoved() || f.isDeadOrDying());
			if (age % 20 == 0) gather(level);
			if (pause > 0) {
				if (pause % 20 == 10 && toll++ < 3) sound(level, SoundEvents.BELL_BLOCK, 4, 0.6f);
				if (--pause == 0) next(level);
				return;
			}
			if (bell == 3) {
				if (boss == null || boss.isRemoved() || boss.isDeadOrDying()) win(level);
				else bar.setProgress(boss.getHealth() / boss.getMaxHealth());
				return;
			}
			int[][] waves = SIEGES[bell];
			bar.setProgress(Math.clamp((waves.length - 1 - wave + foes.size() / (float) most) / waves.length, 0f, 1f));
			if (foes.size() <= 2) foes.forEach(f -> { // the last ones cannot hide
				if (!f.hasEffect(MobEffects.GLOWING)) f.addEffect(new MobEffectInstance(MobEffects.GLOWING, 12000, 0, false, false));
			});
			if (foes.isEmpty()) {
				if (wave + 1 < waves.length) {
					pause = 60;
					toll = 2;
				} else win(level);
			}
		}

		/** Nothing gets lost: whatever strays or sinks is brought back. */
		private void gather(ServerLevel level) {
			for (Beast f : foes) {
				if (f.distanceToSqr(Vec3.atCenterOf(at)) < 44 * 44 && !f.isInWater() || f.act() != Beast.CALM) continue;
				double a = level.getRandom().nextDouble() * 6.28;
				Vec3 to = floor(level, at.getX() + (int) (Math.cos(a) * 16), at.getY() + 10, at.getZ() + (int) (Math.sin(a) * 16), 24, f.getType());
				if (to != null) f.teleportTo(to.x, to.y + (f instanceof Beast.Kite ? 5 : 0), to.z);
			}
		}

		private void next(ServerLevel level) {
			wave++;
			if (bell < 3) {
				foes.addAll(spawn(level, scaled(level, SIEGES[bell][wave]), at, 13, 24, true));
				if (foes.isEmpty() && level.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL && misses++ < 20) { // no room for anything just now
					wave--;
					pause = 20;
					return;
				}
				most = Math.max(1, foes.size());
				bar.setName(Component.literal(NAMES[bell] + " - wave " + (wave + 1) + " of " + SIEGES[bell].length));
				return;
			}
			Vec3 to = null;
			RandomSource random = level.getRandom();
			for (int i = 0; i < 160 && to == null; i++) { // where all of it fits, if there is such a place
				double a = random.nextDouble() * 6.28, d = 14 + random.nextInt(20);
				to = floor(level, at.getX() + (int) (Math.cos(a) * d), at.getY() + 16, at.getZ() + (int) (Math.sin(a) * d), 34, i < 110 ? Beasts.BELLWETHER : Beasts.SHELLBACK);
			}
			if (to == null) to = Vec3.atBottomCenterOf(at.above(2));
			boss = Beasts.BELLWETHER.create(level, EntitySpawnReason.EVENT);
			boss.snapTo(to.x, to.y, to.z, 0, 0);
			boss.summoned = true;
			long here = Math.max(1, level.players().stream().filter(this::near).count());
			var health = boss.getAttribute(Attributes.MAX_HEALTH);
			health.setBaseValue(health.getBaseValue() * (1 + 0.6 * (here - 1)));
			boss.setHealth(boss.getMaxHealth());
			boss.call = () -> {
				if (foes.size() < 8) foes.addAll(spawn(level, scaled(level, CALLS[random.nextInt(CALLS.length)]), boss.blockPosition(), 8, 18, true));
			};
			level.addFreshEntity(boss);
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, to.x, to.y + 2, to.z, 4, 2, 1, 2, 0);
			sound(level, SoundEvents.RAVAGER_ROAR, 8, 0.4f);
			bar.setColor(BossEvent.BossBarColor.RED);
		}

		private void win(ServerLevel level) {
			Chapter c = chapter;
			end(level);
			if (bell < 3) {
				c.won = Math.max(c.won, bell + 1);
				Shrine.reward(level, at, bell);
			} else {
				c.over = true;
				for (int i = 0; i < 5; i++) Shrine.firework(level, at.offset(level.getRandom().nextInt(15) - 7, 2, level.getRandom().nextInt(15) - 7));
			}
			c.setDirty();
			sound(level, SoundEvents.RAID_HORN.value(), 30, 1.3f);
			everyone(level, p -> {
				if (!near(p) && bell < 3) return;
				award(p, bell < 3 ? "bell" + (bell + 1) : "over");
				p.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
				if (bell == 3) title(p, Component.literal("Quiet at last"), Component.literal("The world is yours again"), 120);
				else title(p, Component.literal("The bell is yours"), Component.literal(bell == 2 ? "Hang it where you'll fight, and ring it" : "Take it, then follow the compass"), 90);
				if (bell == 2) p.sendSystemMessage(Component.literal("With all three bells won, any bell you hang and ring will call the Bellwether. Pick your ground, dig in and gear up first.").withStyle(ChatFormatting.GOLD));
				compass(p, false);
			});
		}

		void end(ServerLevel level) {
			bar.removeAllPlayers();
			for (Beast f : foes) {
				level.sendParticles(ParticleTypes.POOF, f.getX(), f.getY() + 0.5, f.getZ(), 12, 0.3, 0.3, 0.3, 0.03);
				f.discard();
			}
			if (boss != null && !boss.isRemoved() && !boss.isDeadOrDying()) boss.discard();
			foes.clear();
			siege = null;
		}
	}
}
