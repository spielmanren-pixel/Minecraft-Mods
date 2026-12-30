package dev.matchpoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Things that suddenly happen in a fight. Whoever is out decides what comes next, or chance does, or the owner. */
public final class Events {
	/** How long the crowd has to choose, and the moment between the announcement and the thing itself. */
	private static final int VOTING = 240, WARNING = 50;

	/**
	 * @param gentle also fits places with a drop on every side, and goals that hand out their own things
	 * @param map    only happens there, or null for anywhere
	 */
	public record Event(String key, String label, String about, boolean gentle, ArenaMap map) {
	}

	private static final Map<String, Consumer<Events>> RUNS = new HashMap<>();
	private static final Map<String, Predicate<Game>> ONLY = new HashMap<>();
	public static final List<Event> ALL = new ArrayList<>();

	private static void event(String key, String label, String about, boolean gentle, Predicate<Game> only, Consumer<Events> run) {
		ALL.add(new Event(key, label, about, gentle, null));
		RUNS.put(key, run);
		if (only != null) ONLY.put(key, only);
	}

	/** A twist for a little while. */
	private static void twist(Twist twist, int seconds, boolean gentle) {
		event(twist.name().toLowerCase(java.util.Locale.ROOT), twist.label, twist.description + " For " + seconds + " seconds.", gentle, g -> !g.twists.stays(twist) && (twist.opposite() == null || !g.twists.stays(twist.opposite())) && (twist != Twist.TNT_RAIN || g.settings.tntExplodes),
			e -> e.game.twists.borrow(twist, seconds * 20));
	}

	private static void onMap(ArenaMap map, String key, String label, String about, Consumer<Events> run) {
		ALL.add(new Event(key, label, about, false, map));
		RUNS.put(key, run);
		ONLY.put(key, g -> g.settings.map == map && g.settings.goal.arena == null);
	}

	static {
		event("meteors", "Meteor shower", "Burning rocks fall. Get off the marked ground!", false, null, e -> e.meteors(5));
		event("supplies", "Supply drop", "A chest full of loot lands on the map.", false, g -> g.settings.usesItems(), e -> e.game.dropSupplies());
		event("monsters", "Monsters", "A group of monsters attacks.", false, g -> !g.settings.goal.together() && g.settings.difficulty != Settings.Difficulty.PEACEFUL, e -> e.game.waveNow());
		event("creepers", "Creeper delivery", "Everyone gets a creeper.", false, g -> g.settings.difficulty != Settings.Difficulty.PEACEFUL, e -> e.game.eachFighter((c, p) -> e.spawn(EntityTypes.CREEPER, p, 5)));
		event("chickens", "Chicken rain", "It's raining chickens.", true, null, e -> e.game.eachFighter((c, p) -> {
			for (int i = 0; i < 6; i++) e.spawnAt(EntityTypes.CHICKEN, p.position().add(e.spread(3), 7 + i, e.spread(3)));
		}));
		event("swap", "Musical chairs", "Everyone swaps places.", true, g -> g.fighters().size() > 1, e -> e.game.swapNow());
		event("apples", "Golden apples", "One for everyone.", false, g -> g.settings.usesItems(), e -> e.game.eachFighter((c, p) -> Game.hand(p, new ItemStack(Items.GOLDEN_APPLE))));
		event("heal", "Second wind", "Everyone has full health again.", false, null, e -> e.game.eachFighter((c, p) -> {
			p.setHealth(p.getMaxHealth());
			p.level().sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.5, p.getZ(), 8, 0.4, 0.4, 0.4, 0);
		}));
		event("half", "Paper hearts", "Everyone drops to 3 hearts.", false, g -> g.settings.goal.kind != Settings.Goal.Kind.TOGETHER, e -> e.game.eachFighter((c, p) -> p.setHealth(Math.min(p.getHealth(), 6))));
		event("wanted", "Wanted", "Whoever is winning glows. Kill them for 3 golden apples.", false, g -> g.settings.usesItems() && g.fighters().size() > 2, Events::wanted);
		event("stop", "Everybody freeze", "Nobody can move for 3 seconds.", true, null, e -> {
			e.game.eachFighter((c, p) -> e.hold(p, 60));
		});
		event("liftoff", "Lift-off", "Everyone shoots up and floats down.", true, null, e -> e.game.eachFighter((c, p) -> {
			Play.push(p, 0, 1.5, 0);
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
		}));
		event("lights", "Everyone lights up", "Everyone glows through walls for 15 seconds.", true, null, e -> e.game.eachFighter((c, p) -> p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 300, 0, false, false))));
		event("unseen", "Nobody is here", "Everyone is invisible for 12 seconds.", true, null, e -> e.game.eachFighter((c, p) -> p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 240, 0, false, false))));
		event("butter", "Butterfingers", "Everyone drops what they're holding.", false, g -> g.settings.usesItems(), e -> e.game.eachFighter((c, p) -> {
			ItemStack held = p.getMainHandItem();
			if (held.isEmpty() || Goals.isPartOfGoal(held)) return;
			ItemStack dropped = held.copy();
			held.setCount(0);
			p.spawnAtLocation(p.level(), dropped);
		}));
		event("gifts", "Lucky dip", "Everyone gets a random item.", false, g -> g.settings.usesItems(), e -> e.game.eachFighter((c, p) -> {
			ItemStack item = e.game.itemRules.randomItem(e.game.random(), p.registryAccess());
			if (item.isEmpty()) return;
			Game.hand(p, item);
			e.game.flash(p, Component.literal("You got ").append(item.getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE));
		}));
		event("tornado", "Whirlwind", "Everyone flies to the middle.", false, null, e -> e.game.eachFighter((c, p) -> {
			Vec3 way = Play.away(p.position(), Vec3.atCenterOf(e.game.center));
			Play.push(p, way.x * 1.6, 0.8, way.z * 1.6);
		}));

		event("pinata", "Pi\u00f1ata", "Hit it, and items fall out!", false, g -> g.settings.usesItems(), Events::pinata);
		event("bat", "The golden bat", "Whoever catches it gets 3 golden apples.", false, g -> g.settings.usesItems(), Events::goldenBat);
		event("bees", "Bees!", "They're angry. Run!", false, g -> g.settings.goal.kind != Settings.Goal.Kind.TOGETHER, e -> e.game.eachFighter((c, p) -> {
			for (int i = 0; i < 2; i++) e.spawn(EntityTypes.BEE, p, 5 + i);
			e.noise("entity.bee.loop_aggressive", 1);
		}));
		event("lottery", "Size lottery", "One player gets huge, and one gets tiny.", true, g -> g.fighters().size() > 2, Events::lottery);
		event("next", "Next kill", "The next kill gives you full health and 2 golden apples.", false, g -> g.settings.usesItems(), e -> e.prize = true);
		event("trade", "Health swap", "Everyone gets someone else's health.", false, g -> g.fighters().size() > 1, e -> e.game.twists.swapHealth());
		event("nothing", "Absolutely nothing", "Nothing happens. Or does it?", true, null, e -> {
			if (e.game.random().nextInt(3) > 0) e.later(100, () -> e.game.broadcast(Component.literal("See? Nothing.").withStyle(ChatFormatting.GRAY)));
			else e.later(80, () -> {
				List<Event> all = new ArrayList<>(e.possible());
				all.removeIf(other -> other.key.equals("nothing"));
				if (!all.isEmpty()) e.launch(all.getFirst(), "");
			});
		});

		twist(Twist.MOON, 30, true);
		twist(Twist.SPEED, 25, true);
		twist(Twist.BOUNCY, 25, false);
		twist(Twist.SLIPPERY, 25, true);
		twist(Twist.DASH, 30, true);
		twist(Twist.DOUBLE_JUMP, 30, true);
		twist(Twist.TINY, 30, true);
		twist(Twist.GIANT, 30, true);
		twist(Twist.KNOCKBACK, 25, true);
		twist(Twist.VAMPIRE, 30, false);
		twist(Twist.FIRE, 30, false);
		twist(Twist.UPPERCUT, 25, true);
		twist(Twist.EXPLOSIVE, 45, false);
		twist(Twist.HEAVY, 25, false);
		twist(Twist.BLACKOUT, 20, true);
		twist(Twist.HOT_FEET, 25, false);
		twist(Twist.TNT_RAIN, 16, false);
		twist(Twist.ARROW_RAIN, 16, false);
		twist(Twist.ANVILS, 20, false);
		twist(Twist.STORM, 25, false);
		twist(Twist.PRESENTS, 32, false);
		twist(Twist.CLIMB, 30, true);
		twist(Twist.SHRINK, 30, false);
		twist(Twist.JACKPOT, 30, false);
		twist(Twist.CHAIN, 30, false);
		twist(Twist.SWITCHEROO, 30, false);
		twist(Twist.POTATO, 40, false);
		twist(Twist.WIND, 30, true);

		// Every map has something of its own up its sleeve.
		onMap(ArenaMap.VOLCANO, "eruption", "Eruption", "Lava bombs are falling everywhere!", e -> {
			e.rumble();
			e.game.arenaLevel().sendParticles(ParticleTypes.LAVA, e.game.center.getX() + 0.5, e.game.center.getY() + 10, e.game.center.getZ() + 0.5, 200, 2, 3, 2, 0);
			for (int wave = 0; wave < 5; wave++) e.later(wave * 30, () -> e.meteors(1));
		});
		onMap(ArenaMap.FROZEN_LAKE, "blizzard", "Blizzard", "Keep moving or you'll freeze.", e -> e.weather(300, ParticleTypes.SNOWFLAKE, p -> {
			p.setTicksFrozen(Math.min(200, p.getTicksFrozen() + 12));
			if (e.game.clock % 60 == 0) p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 35, 0, false, false));
		}));
		onMap(ArenaMap.SKY_ISLANDS, "gusts", "Gusts", "Strong wind! Don't get blown off.", e -> {
			for (int gust = 0; gust < 4; gust++) e.later(gust * 60, () -> {
				double angle = e.game.random().nextDouble() * Math.TAU;
				e.game.eachFighter((c, p) -> Play.push(p, p.getDeltaMovement().x + Math.cos(angle) * 0.7, 0.3, p.getDeltaMovement().z + Math.sin(angle) * 0.7));
				e.noise("entity.breeze.wind_burst", 1);
			});
		});
		onMap(ArenaMap.LAVA_BRIDGES, "geysers", "Geysers", "Stay away from the lava!", e -> {
			for (int wave = 0; wave < 6; wave++) e.later(wave * 25, () -> e.meteors(1));
		});
		onMap(ArenaMap.JUNGLE, "mist", "Poison mist", "Don't stand still, the mist hurts.", e -> e.weather(240, ParticleTypes.WITCH, p -> {
			if (e.game.clock % 40 == 0 && p.getDeltaMovement().horizontalDistanceSqr() < 0.001) p.addEffect(new MobEffectInstance(MobEffects.POISON, 45, 0, false, false));
		}));
		onMap(ArenaMap.MAZE, "walls", "The lights go out", "Something is in here with you.", e -> {
			e.game.twists.borrow(Twist.BLACKOUT, 300);
			if (e.game.settings.difficulty != Settings.Difficulty.PEACEFUL) e.game.eachFighter((c, p) -> e.spawn(EntityTypes.CAVE_SPIDER, p, 8));
		});
		onMap(ArenaMap.CANYON, "stampede", "Stampede", "Get out of the way!", e -> {
			double angle = e.game.random().nextDouble() * Math.TAU;
			e.rumble();
			for (int i = 0; i < 10; i++) {
				double side = (i - 4.5) * 2.2, back = e.game.mapRadius() * 0.6;
				Mob horse = e.spawnAt(i % 3 == 0 ? EntityTypes.GOAT : EntityTypes.HORSE, Vec3.atBottomCenterOf(e.game.surface(e.game.arenaLevel(), e.game.center.offset((int) (-Math.cos(angle) * back - Math.sin(angle) * side), 0, (int) (-Math.sin(angle) * back + Math.cos(angle) * side)))));
				if (horse == null) continue;
				for (int step = 0; step < 24; step++) e.later(step * 5, () -> {
					if (!horse.isAlive()) return;
					horse.setDeltaMovement(Math.cos(angle) * 0.75, horse.horizontalCollision ? 0.55 : horse.getDeltaMovement().y, Math.sin(angle) * 0.75);
					e.game.eachFighter((c, p) -> {
						if (p.distanceToSqr(horse) > 3.5) return;
						p.hurtServer(p.level(), p.damageSources().mobAttack(horse), 3);
						Play.push(p, Math.cos(angle) * 1.1, 0.5, Math.sin(angle) * 1.1);
					});
				});
				e.later(130, horse::discard);
			}
		});
		onMap(ArenaMap.DESERT, "sandstorm", "Sandstorm", "You can hardly see for 12 seconds.", e -> e.weather(240, ParticleTypes.POOF, p -> {
			if (e.game.clock % 40 == 0) p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0, false, false));
			if (e.game.clock % 10 == 0) Play.push(p, p.getDeltaMovement().x + 0.12, p.getDeltaMovement().y, p.getDeltaMovement().z + 0.05);
		}));
		onMap(ArenaMap.COLOSSEUM, "beasts", "Release the beasts", "Wild animals run into the arena!", e -> {
			for (int i = 0; i < Math.max(2, e.game.fighters().size()); i++) {
				double angle = Math.TAU * i / Math.max(2, e.game.fighters().size());
				Mob beast = e.spawnAt(i % 3 == 2 ? EntityTypes.RAVAGER : EntityTypes.POLAR_BEAR, Vec3.atBottomCenterOf(e.game.center).add(Math.cos(angle) * 8, 0, Math.sin(angle) * 8));
				ServerPlayer near = beast == null ? null : e.nearest(beast.position());
				if (near != null) beast.setTarget(near);
			}
			e.rumble();
		});
		onMap(ArenaMap.TOWN, "raid", "Raid", "Pillagers attack the town!", e -> {
			e.noise("block.bell.use", 0.8f);
			for (int i = 0; i < 2 + e.game.fighters().size(); i++) e.spawnAt(i % 3 == 0 ? EntityTypes.VINDICATOR : EntityTypes.PILLAGER, Vec3.atBottomCenterOf(e.game.supplySpot(e.game.arenaLevel())));
		});
		onMap(ArenaMap.MUSHROOMS, "spores", "Spores", "Everyone floats and feels dizzy.", e -> e.game.eachFighter((c, p) -> {
			p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 50, 1, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 200, 0, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0, false, false));
		}));
		onMap(ArenaMap.CHERRY_GROVE, "blossom", "Blossom storm", "The petals heal you, but it's hard to see.", e -> e.weather(240, ParticleTypes.CHERRY_LEAVES, p -> {
			if (e.game.clock % 40 == 0) p.heal(2);
		}));
		onMap(ArenaMap.HARBOR, "broadside", "Broadside", "The ships are shooting! Watch the ground.", e -> {
			for (int wave = 0; wave < 4; wave++) e.later(wave * 35, () -> {
				e.noise("entity.generic.explode", 0.7f);
				e.meteors(2);
			});
		});
		onMap(ArenaMap.CASTLE, "siege", "Under siege", "Arrows are raining down! Find a roof.", e -> e.game.twists.borrow(Twist.ARROW_RAIN, 260));
		onMap(ArenaMap.SWAMP, "witches", "The witch is back", "Witches attack!", e -> {
			for (int i = 0; i < 1 + e.game.fighters().size() / 2; i++) e.spawnAt(EntityTypes.WITCH, Vec3.atBottomCenterOf(e.game.supplySpot(e.game.arenaLevel())));
			e.weather(200, ParticleTypes.WITCH, p -> {
			});
		});
		onMap(ArenaMap.CRYSTAL_CAVERN, "resonance", "Resonance", "Everyone is faster and glows through walls.", e -> {
			e.noise("block.amethyst_block.resonate", 1.2f);
			e.game.eachFighter((c, p) -> {
				p.addEffect(new MobEffectInstance(MobEffects.SPEED, 240, 1, false, false));
				p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 240, 0, false, false));
			});
		});
		onMap(ArenaMap.SUNKEN_CITY, "maelstrom", "Maelstrom", "A whirlpool pulls everyone in the water to the middle.", e -> e.weather(160, ParticleTypes.BUBBLE, p -> {
			if (!p.isInWater() || e.game.clock % 4 != 0) return;
			Vec3 way = Play.away(p.position(), Vec3.atCenterOf(e.game.center));
			Play.push(p, way.x * 0.45 - way.z * 0.3, p.getDeltaMovement().y, way.z * 0.45 + way.x * 0.3);
		}));
		onMap(ArenaMap.ROOFTOPS, "helicopter", "Helicopter", "The wind pushes everyone around!", e -> {
			for (int gust = 0; gust < 8; gust++) e.later(gust * 20, () -> {
				e.noise("entity.phantom.flap", 0.6f);
				e.game.eachFighter((c, p) -> {
					Vec3 way = Play.away(Vec3.atCenterOf(e.game.center), p.position());
					Play.push(p, p.getDeltaMovement().x + way.x * 0.35, p.getDeltaMovement().y + 0.05, p.getDeltaMovement().z + way.z * 0.35);
				});
			});
		});
		onMap(ArenaMap.MOON, "nogravity", "Zero gravity", "Everyone floats for a few seconds.", e -> e.game.eachFighter((c, p) -> {
			Play.push(p, p.getDeltaMovement().x, 0.6, p.getDeltaMovement().z);
			p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 60, 0, false, false));
			p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 240, 0, false, false));
		}));
		onMap(ArenaMap.GIANTS_ROOM, "footsteps", "Somebody's coming", "Every giant step throws you into the air.", e -> {
			for (int step = 0; step < 6; step++) {
				float loud = 0.5f + step * 0.12f;
				e.later(step * 24, () -> {
					e.noise("entity.generic.explode", 0.5f);
					e.game.eachFighter((c, p) -> {
						if (p.onGround()) Play.push(p, p.getDeltaMovement().x, loud, p.getDeltaMovement().z);
					});
				});
			}
		});
	}

	static {
		onMap(ArenaMap.CARNIVAL, "showtime", "Showtime", "Fireworks carry everyone into the air, three times.", e -> {
			for (int i = 0; i < 3; i++) e.later(i * 50, () -> e.game.eachFighter((c, p) -> {
				e.game.fireworks(p.level(), p.position(), 1);
				Play.push(p, p.getDeltaMovement().x * 1.5, 1.15, p.getDeltaMovement().z * 1.5);
				p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, false, false));
			}));
		});
		onMap(ArenaMap.WINTER_VILLAGE, "presents", "Presents!", "Everyone unwraps something.", e -> e.game.eachFighter((c, p) -> {
			ItemStack item = e.game.itemRules.randomItem(e.game.random(), p.registryAccess());
			if (item.isEmpty()) return;
			Game.hand(p, item);
			p.heal(6);
			p.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1, p.getZ(), 14, 0.5, 0.6, 0.5, 0);
			e.game.flash(p, Component.literal("You unwrapped ").append(item.getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE));
		}));
		onMap(ArenaMap.HAUNTED_MANOR, "midnight", "Midnight", "Everyone disappears for 10 seconds.", e -> {
			for (int i = 0; i < 4; i++) e.later(i * 18, () -> e.noise("block.bell.use", 0.5f));
			e.game.eachFighter((c, p) -> {
				p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200, 0, false, false));
				p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 90, 0, false, false));
			});
		});
		onMap(ArenaMap.CANDY_ISLAND, "sugar", "Sugar rush", "Everyone runs fast and jumps high for 15 seconds.", e -> {
			e.noise("entity.player.burp", 1.4f);
			e.game.eachFighter((c, p) -> {
				p.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 2, false, false));
				p.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 300, 1, false, false));
			});
		});
		ONLY.merge("presents", g -> g.settings.usesItems(), java.util.function.Predicate::and);
	}

	static {
		// Without monsters in the world these would be over before anyone saw them.
		for (String key : List.of("raid", "witches", "beasts")) ONLY.merge(key, g -> g.settings.difficulty != Settings.Difficulty.PEACEFUL, java.util.function.Predicate::and);
	}

	public static Event named(String key) {
		return ALL.stream().filter(e -> e.key.equals(key)).findFirst().orElse(null);
	}

	/** Something that happens a little later. */
	private record Later(int when, Runnable what) {
	}

	private record Weather(int until, ParticleOptions looks, Consumer<ServerPlayer> does) {
	}

	private record Meteor(Vec3 at, int lands) {
	}

	private final Game game;
	private final List<Later> later = new ArrayList<>();
	private final List<Meteor> meteors = new ArrayList<>();
	/** Who can't move, and until when. */
	private final Map<UUID, Integer> stopped = new HashMap<>();
	private Weather weather;
	private UUID wanted;
	/** The next kill is worth something. */
	private boolean prize;
	private Mob pinata, bat;
	private float pinataHealth;
	private int batGoes;
	private static final net.minecraft.resources.Identifier LOTTERY = Matchpoint.id("lottery");
	private int wantedUntil;
	private int nextAt;
	private List<Event> ballot = List.of();
	private final Map<UUID, Integer> votes = new HashMap<>();
	private int closesAt;
	private final List<String> recent = new ArrayList<>();
	private int happened;

	Events(Game game) {
		this.game = game;
	}

	// When

	/** A new fight. */
	void start() {
		end();
		happened = 0;
		nextAt = Math.max(game.settings.graceSeconds * 20 + 200, game.settings.chaosSeconds * 20);
	}

	void end() {
		later.clear();
		meteors.clear();
		votes.clear();
		ballot = List.of();
		weather = null;
		wanted = null;
		prize = false;
		if (pinata != null) pinata.discard();
		if (bat != null) bat.discard();
		pinata = bat = null;
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) Game.setModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, LOTTERY, 0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		for (UUID id : List.copyOf(stopped.keySet())) {
			ServerPlayer p = game.server.getPlayerList().getPlayer(id);
			if (p != null) release(p);
		}
		stopped.clear();
	}

	/** Nobody moves this player for so long, themselves included. */
	void hold(ServerPlayer p, int ticks) {
		Game.freeze(p, true);
		// Held again while they still are: the longer one counts.
		stopped.merge(p.getUUID(), game.clock + ticks, Math::max);
		later(ticks, () -> {
			ServerPlayer now = game.server.getPlayerList().getPlayer(p.getUUID());
			if (now != null && game.clock >= stopped.getOrDefault(now.getUUID(), 0)) release(now);
		});
	}

	private void release(ServerPlayer p) {
		if (stopped.remove(p.getUUID()) != null && !game.owner().isFrozen(p)) Game.freeze(p, false);
	}

	/** Goals that are about something else entirely are left in peace. */
	static boolean fits(Settings.Goal goal) {
		return goal != Settings.Goal.BUILD && goal != Settings.Goal.MYSTERY && goal != Settings.Goal.DISGUISE;
	}

	boolean can(Event event) {
		return fits(game.settings.goal) && (event.gentle || game.settings.goal.arena == null && !game.settings.goal.ownGear()) && (!ONLY.containsKey(event.key) || ONLY.get(event.key).test(game));
	}

	/** Everyone here who isn't fighting. */
	private List<ServerPlayer> crowd() {
		return game.server.getPlayerList().getPlayers().stream().filter(p -> watches(p) && !Bots.is(p)).toList();
	}

	private boolean watches(ServerPlayer p) {
		Contestant c = game.contestants.get(p.getUUID());
		return c == null ? p.isSpectator() : c.lives <= 0;
	}

	/** What can happen now, never one of the last few. */
	List<Event> possible() {
		List<Event> all = new ArrayList<>(ALL.stream().filter(e -> !recent.contains(e.key) && can(e)).toList());
		Collections.shuffle(all);
		return all;
	}

	void tick() {
		for (Later l : List.copyOf(later)) if (game.clock >= l.when) {
			later.remove(l);
			l.what.run();
			if (game.phase() != Phase.FIGHT) return;
		}
		tickMeteors();
		tickPrizes();
		if (weather != null) {
			if (game.clock >= weather.until) weather = null;
			else {
				Weather now = weather;
				game.eachFighter((c, p) -> {
					now.does.accept(p);
					if (game.clock % 2 == 0) p.level().sendParticles(p, now.looks, false, false, p.getX(), p.getY() + 2, p.getZ(), 14, 6, 3, 6, 0.05);
				});
			}
		}
		if (wanted != null && game.clock % 20 == 0) {
			Contestant c = game.contestants.get(wanted);
			ServerPlayer p = c == null ? null : game.player(c);
			if (p == null || c.lives <= 0 || game.clock > wantedUntil) wanted = null;
			else p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
		}
		if (game.settings.chaos == Settings.Chaos.OFF || !fits(game.settings.goal)) return;
		if (!ballot.isEmpty()) {
			tickVote();
			return;
		}
		if (game.clock < nextAt || game.inSuddenDeath()) return;
		boolean crowd = game.settings.chaos == Settings.Chaos.CROWD;
		// With only bots watching, they decide.
		boolean robots = crowd && crowd().isEmpty() && game.server.getPlayerList().getPlayers().stream().anyMatch(p -> Bots.is(p) && watches(p));
		if (crowd && !robots && crowd().isEmpty()) {
			nextAt = game.clock + 60;
			return;
		}
		List<Event> choices = possible();
		if (choices.isEmpty()) {
			nextAt = game.clock + 200;
			return;
		}
		if (!crowd || robots) {
			launch(choices.getFirst(), robots ? "The bots chose this" : "");
			nextAt = game.clock + game.settings.chaosSeconds * 20;
			return;
		}
		// The map's own surprise is always worth a vote, once.
		List<Event> three = new ArrayList<>();
		choices.stream().filter(e -> e.map != null).findFirst().ifPresent(three::add);
		for (Event e : choices) if (three.size() < 3 && e.map == null) three.add(e);
		Collections.shuffle(three);
		ballot = three;
		votes.clear();
		closesAt = game.clock + VOTING;
		for (ServerPlayer p : crowd()) ask(p);
		game.eachFighter((c, p) -> game.flash(p, Component.literal("The spectators are choosing what happens next...").withStyle(ChatFormatting.LIGHT_PURPLE)));
		game.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 0.8f);
	}

	// The crowd

	private void ask(ServerPlayer p) {
		MutableComponent text = Component.literal("What happens next? ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD);
		p.sendSystemMessage(text.append(Component.literal("Click one or type its number").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false))));
		for (int i = 0; i < ballot.size(); i++) {
			Event e = ballot.get(i);
			int number = i + 1;
			p.sendSystemMessage(Component.literal(" " + number + "  ").withStyle(ChatFormatting.GOLD).append(Component.literal("[" + e.label + "]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp crowd " + number)))).append(Component.literal("  " + e.about).withStyle(ChatFormatting.DARK_GRAY)));
		}
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.4f);
	}

	private void tickVote() {
		if (game.clock % 10 == 0) {
			int left = Math.max(0, closesAt - game.clock + 19) / 20;
			for (ServerPlayer p : crowd()) {
				Integer mine = votes.get(p.getUUID());
				game.steady(p, Hud.Line.CROWD, mine == null ? Component.literal("Type 1, 2 or 3 to vote. " + left + "s").withStyle(ChatFormatting.LIGHT_PURPLE)
					: Component.literal("You voted for " + ballot.get(mine).label + ". " + left + "s").withStyle(ChatFormatting.GREEN));
			}
		}
		// No need to wait once everyone has spoken.
		if (closesAt - game.clock > 40 && votes.size() >= crowd().size() && !votes.isEmpty()) closesAt = game.clock + 40;
		if (game.clock < closesAt) return;
		List<Event> asked = ballot;
		ballot = List.of();
		nextAt = game.clock + game.settings.chaosSeconds * 20;
		if (votes.isEmpty()) {
			nextAt = game.clock + game.settings.chaosSeconds * 10;
			return;
		}
		int[] count = new int[asked.size()];
		votes.values().forEach(i -> count[i]++);
		int best = 0;
		for (int i = 0; i < count.length; i++) if (count[i] > count[best] || count[i] == count[best] && game.random().nextBoolean()) best = i;
		launch(asked.get(best), votes.size() == 1 ? "The spectators chose this" : count[best] + " of " + votes.size() + " spectators chose this");
	}

	/** Someone's vote, clicked or typed. Gives back what went wrong, or null. */
	String vote(ServerPlayer p, int number) {
		if (game.phase() != Phase.FIGHT || ballot.isEmpty()) return "There's no vote right now.";
		if (!watches(p)) return "Only spectators can vote.";
		if (number < 1 || number > ballot.size()) return "Pick a number from 1 to " + ballot.size() + ".";
		votes.put(p.getUUID(), number - 1);
		game.steady(p, Hud.Line.CROWD, Component.literal("You voted for " + ballot.get(number - 1).label).withStyle(ChatFormatting.GREEN));
		Game.soundFor(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1.2f);
		return null;
	}

	/** A bare number in chat is a vote while there is one, and nobody else has to read it. */
	boolean typed(ServerPlayer p, String text) {
		String number = text.strip();
		if (ballot.isEmpty() || game.phase() != Phase.FIGHT || number.length() != 1 || !Character.isDigit(number.charAt(0)) || !watches(p)) return false;
		return vote(p, number.charAt(0) - '0') == null;
	}

	/** What there is to choose from now, for the tests and the You page. */
	List<Event> ballot() {
		return ballot;
	}

	int happened() {
		return happened;
	}

	/** Someone came to watch while there's a vote. */
	void joined(ServerPlayer p) {
		if (!ballot.isEmpty() && watches(p)) ask(p);
	}

	/** For /mp event: what the owner can make happen now, a click away. */
	void list(ServerPlayer p) {
		p.sendSystemMessage(Component.literal("Make something happen").withStyle(ChatFormatting.GOLD));
		MutableComponent line = Component.literal(" ");
		int i = 0;
		for (Event e : ALL) {
			if (!can(e)) continue;
			line.append(Component.literal("[" + e.label + "]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp event " + e.key))).withStyle(s -> Hints.hover(s, Hints.power("event", e.key)))).append(" ");
			if (++i % 5 == 0) {
				p.sendSystemMessage(line);
				line = Component.literal(" ");
			}
		}
		if (i % 5 != 0) p.sendSystemMessage(line);
	}

	/** By its key, its name or the start of it. */
	static Event find(String text) {
		String wanted = text.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z]", "");
		if (wanted.isEmpty()) return null;
		Event exact = ALL.stream().filter(e -> e.key.replace("_", "").equals(wanted)).findFirst().orElse(null);
		return exact != null ? exact : ALL.stream().filter(e -> e.label.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z]", "").startsWith(wanted)).findFirst().orElse(null);
	}

	/** The owner makes something happen. Gives back what went wrong, or null. */
	String now(String text) {
		if (game.phase() != Phase.FIGHT) return "You can only do that during a fight.";
		Event event;
		if (text.equalsIgnoreCase("random")) event = possible().stream().findFirst().orElse(null);
		else event = find(text);
		if (event == null) return text.equalsIgnoreCase("random") ? "Surprises don't work with this goal." : "There's nothing called " + text + ". Type /mp event to see them all.";
		if (!can(event)) return event.label + " can't happen in this round.";
		launch(event, "");
		return null;
	}

	// What

	/** Says what's coming, and a moment later it's there. */
	void launch(Event event, String who) {
		happened++;
		recent.add(event.key);
		while (recent.size() > 6) recent.removeFirst();
		game.title(Component.literal(event.label + "!").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), Component.literal(event.about).withStyle(ChatFormatting.GRAY), 45);
		game.broadcast(Component.literal(event.label + "! ").withStyle(ChatFormatting.LIGHT_PURPLE).append(Component.literal(event.about + (who.isEmpty() ? "" : "  " + who + ".")).withStyle(ChatFormatting.GRAY)));
		game.sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f);
		later(WARNING, () -> RUNS.get(event.key).accept(this));
	}

	private void later(int ticks, Runnable what) {
		later.add(new Later(game.clock + ticks, what));
	}

	private ServerPlayer nearest(Vec3 to) {
		List<ServerPlayer> all = new ArrayList<>();
		game.eachFighter((c, p) -> all.add(p));
		return all.stream().min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(to))).orElse(null);
	}

	private double spread(double by) {
		return (game.random().nextDouble() * 2 - 1) * by;
	}

	void noise(String sound, float pitch) {
		net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(net.minecraft.resources.Identifier.withDefaultNamespace(sound)).ifPresent(s -> game.sound(s.value(), pitch));
	}

	private void rumble() {
		noise("entity.ravager.roar", 0.6f);
		game.eachFighter((c, p) -> p.connection.send(new net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket(p)));
	}

	private void weather(int ticks, ParticleOptions looks, Consumer<ServerPlayer> does) {
		weather = new Weather(game.clock + ticks, looks, does);
	}

	void meteors(int each) {
		ServerLevel level = game.arenaLevel();
		game.eachFighter((c, p) -> {
			for (int i = 0; i < each; i++) {
				BlockPos.MutableBlockPos pos = BlockPos.containing(p.getX() + spread(6), p.getY() + 4, p.getZ() + spread(6)).mutable();
				for (int down = 0; down < 14 && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty(); down++) pos.move(0, -1, 0);
				meteors.add(new Meteor(Vec3.atBottomCenterOf(pos), game.clock + 30 + i * 12 + game.random().nextInt(8)));
			}
		});
	}

	private void tickMeteors() {
		if (meteors.isEmpty()) return;
		ServerLevel level = game.arenaLevel();
		for (Meteor m : List.copyOf(meteors)) {
			int left = m.lands - game.clock;
			if (left > 0) {
				if (left <= 24) level.sendParticles(ParticleTypes.FLAME, m.at.x + left * 0.35, m.at.y + left * 0.9, m.at.z, 6, 0.25, 0.25, 0.25, 0.01);
				if (left % 5 == 0) for (int i = 0; i < 12; i++) level.sendParticles(ParticleTypes.FLAME, m.at.x + Math.cos(i * Math.TAU / 12) * 2.5, m.at.y + 0.15, m.at.z + Math.sin(i * Math.TAU / 12) * 2.5, 1, 0, 0, 0, 0);
				continue;
			}
			meteors.remove(m);
			level.explode(null, m.at.x, m.at.y + 0.5, m.at.z, 2.2f, Level.ExplosionInteraction.NONE);
			level.sendParticles(ParticleTypes.LAVA, m.at.x, m.at.y + 0.5, m.at.z, 14, 0.6, 0.3, 0.6, 0);
		}
	}

	void spawn(EntityType<? extends Mob> type, ServerPlayer near, double away) {
		double angle = game.random().nextDouble() * Math.TAU;
		Vec3 at = near.position().add(Math.cos(angle) * away, 0, Math.sin(angle) * away);
		ServerLevel level = near.level();
		BlockPos.MutableBlockPos pos = BlockPos.containing(at).above(4).mutable();
		for (int down = 0; down < 10 && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty(); down++) pos.move(0, -1, 0);
		Mob mob = spawnAt(type, Vec3.atBottomCenterOf(pos));
		if (mob != null) mob.setTarget(near);
	}

	Mob spawnAt(EntityType<? extends Mob> type, Vec3 at) {
		game.goals.summoning = true;
		try {
			Mob mob = type.spawn(game.arenaLevel(), BlockPos.containing(at), EntitySpawnReason.EVENT);
			if (mob != null) game.goals.guests.add(mob);
			return mob;
		} finally {
			game.goals.summoning = false;
		}
	}

	// Things to catch

	private Vec3 middle() {
		return Vec3.atBottomCenterOf(game.surface(game.arenaLevel(), game.center));
	}

	private static void size(LivingEntity who, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> what, double value) {
		var has = who.getAttribute(what);
		if (has != null) has.setBaseValue(value);
	}

	/** A big pink sheep in the middle. Every hit makes something fall out of it. */
	private void pinata() {
		pinata = spawnAt(EntityTypes.SHEEP, middle().add(0, 1, 0));
		if (pinata == null) return;
		size(pinata, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, 2.2);
		size(pinata, net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, 24 + game.fighters().size() * 6);
		size(pinata, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, 0.34);
		pinata.setHealth(pinata.getMaxHealth());
		pinata.setCustomName(Component.literal("jeb_"));
		pinata.setGlowingTag(true);
		pinataHealth = pinata.getHealth();
		noise("entity.sheep.ambient", 0.5f);
	}

	private void goldenBat() {
		bat = spawnAt(EntityTypes.BAT, middle().add(0, 4, 0));
		if (bat == null) return;
		size(bat, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, 1.6);
		bat.setGlowingTag(true);
		batGoes = game.clock + 900;
		noise("entity.bat.ambient", 0.8f);
	}

	private void drop(Vec3 at, ItemStack item) {
		if (item.isEmpty()) return;
		var thing = new net.minecraft.world.entity.item.ItemEntity(game.arenaLevel(), at.x, at.y, at.z, item);
		thing.setDeltaMovement(spread(0.22), 0.35, spread(0.22));
		thing.setPickUpDelay(12);
		game.arenaLevel().addFreshEntity(thing);
	}

	private void tickPrizes() {
		if (pinata != null) {
			Vec3 at = pinata.position().add(0, 1.4, 0);
			boolean gone = !pinata.isAlive();
			if (gone || pinata.getHealth() < pinataHealth - 0.1f) {
				for (int i = 0; i < (gone ? 6 : 1); i++) drop(at, game.itemRules.randomItem(game.random(), game.server.registryAccess()));
				Flair.burst(game.arenaLevel(), at, "Confetti", gone ? 60 : 12);
				if (gone) drop(at, new ItemStack(Items.GOLDEN_APPLE, 2));
				pinataHealth = pinata.getHealth();
			}
			if (gone) {
				noise("entity.player.levelup", 0.8f);
				pinata = null;
			}
		}
		if (bat == null) return;
		if (bat.isAlive() && !bat.isRemoved()) {
			if (game.clock % 3 == 0) game.arenaLevel().sendParticles(ParticleTypes.WAX_ON, bat.getX(), bat.getY() + 0.4, bat.getZ(), 3, 0.3, 0.3, 0.3, 0.5);
			if (game.clock < batGoes) return;
			bat.discard();
			game.broadcast(Component.literal("The golden bat got away").withStyle(ChatFormatting.GRAY));
		} else if (bat.getKillCredit() instanceof ServerPlayer p && game.contestants.containsKey(p.getUUID())) {
			Game.hand(p, new ItemStack(Items.GOLDEN_APPLE, 3));
			game.broadcast(Component.literal(p.getPlainTextName() + " caught the golden bat!").withStyle(ChatFormatting.GOLD));
			Flair.burst(p.level(), bat.position(), "Confetti", 30);
			noise("entity.player.levelup", 1.4f);
		}
		bat = null;
	}

	private void lottery() {
		List<ServerPlayer> all = new ArrayList<>();
		game.eachFighter((c, p) -> all.add(p));
		if (all.size() < 2) return;
		Collections.shuffle(all);
		for (int i = 0; i < 2; i++) {
			ServerPlayer p = all.get(i);
			boolean big = i == 0;
			Game.setModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, LOTTERY, big ? 1.2 : -0.6, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			game.broadcast(Component.literal(p.getPlainTextName() + (big ? " is huge!" : " is tiny!")).withStyle(ChatFormatting.LIGHT_PURPLE));
			later(500, () -> Game.setModifier(p, net.minecraft.world.entity.ai.attributes.Attributes.SCALE, LOTTERY, 0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	private void wanted() {
		Contestant best = game.fighters().stream().max(java.util.Comparator.comparingInt((Contestant c) -> c.kills).thenComparingDouble(c -> c.dealt)).orElse(null);
		if (best == null) return;
		wanted = best.id;
		wantedUntil = game.clock + 900;
		game.broadcast(Component.literal(best.name + " is wanted! Kill them for 3 golden apples.").withStyle(ChatFormatting.GOLD));
	}

	void onKill(Contestant killer, Contestant victim) {
		if (prize && game.player(killer) instanceof ServerPlayer lucky) {
			prize = false;
			lucky.setHealth(lucky.getMaxHealth());
			Game.hand(lucky, new ItemStack(Items.GOLDEN_APPLE, 2));
			game.broadcast(Component.literal(killer.name + " got the prize for the next kill").withStyle(ChatFormatting.GOLD));
		}
		if (!victim.id.equals(wanted)) return;
		wanted = null;
		ServerPlayer p = game.player(killer);
		if (p != null) Game.hand(p, new ItemStack(Items.GOLDEN_APPLE, 3));
		game.broadcast(Component.literal(killer.name + " got the reward for killing " + victim.name).withStyle(ChatFormatting.GOLD));
	}
}
