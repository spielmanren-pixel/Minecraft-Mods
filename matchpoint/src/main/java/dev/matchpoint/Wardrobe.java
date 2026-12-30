package dev.matchpoint;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** How everyone looks when they win, kill or run. None of it changes a fight. New ones come with every level. */
final class Wardrobe {
	/** The pages, in this order. */
	static final List<Prefs.Pref> ALL = List.of(Prefs.Pref.KILL, Prefs.Pref.WIN, Prefs.Pref.DANCE, Prefs.Pref.TRAIL, Prefs.Pref.SOUND, Prefs.Pref.TITLE);

	private static final Map<String, String> ICONS = Map.ofEntries(Map.entry("Fireworks", "firework_rocket"), Map.entry("Confetti", "cake"), Map.entry("Hearts", "poppy"), Map.entry("Notes", "note_block"), Map.entry("Petals", "cherry_sapling"),
		Map.entry("Lightning", "lightning_rod"), Map.entry("Souls", "soul_lantern"), Map.entry("Sparks", "blaze_rod"), Map.entry("Embers", "magma_cream"), Map.entry("Magic", "enchanted_book"), Map.entry("Snow", "snowball"), Map.entry("Gold", "gold_ingot"),
		Map.entry("Bubbles", "bubble_coral"), Map.entry("Rainbow", "magenta_glazed_terracotta"), Map.entry("Ghost", "phantom_membrane"), Map.entry("Black hole", "ender_pearl"), Map.entry("Falling anvil", "anvil"), Map.entry("Thunder", "trident"),
		Map.entry("Volcano", "lava_bucket"), Map.entry("Big show", "firework_star"), Map.entry("Dancers", "music_disc_cat"), Map.entry("Crown", "golden_helmet"), Map.entry("Statue", "armor_stand"), Map.entry("Chickens", "egg"), Map.entry("Flames", "blaze_powder"),
		Map.entry("Stars", "nether_star"), Map.entry("Pling", "note_block"), Map.entry("Bell", "bell"), Map.entry("Crystal", "amethyst_shard"), Map.entry("Meow", "cod"), Map.entry("Anvil", "anvil"), Map.entry("Level up", "experience_bottle"),
		Map.entry("Goat", "goat_horn"), Map.entry("Villager", "emerald"), Map.entry("Wither", "wither_skeleton_skull"), Map.entry("Dragon", "dragon_head"), Map.entry("Off", "gray_dye"));

	private static final Map<String, String> SOUNDS = Map.of("Pling", "block.note_block.pling", "Bell", "block.note_block.bell", "Crystal", "block.amethyst_block.chime", "Meow", "entity.cat.ambient", "Anvil", "block.anvil.land", "Level up", "entity.player.levelup",
		"Goat", "entity.goat.screaming.ambient", "Villager", "entity.villager.celebrate", "Wither", "entity.wither.spawn", "Dragon", "entity.ender_dragon.growl");

	private static final int[] RAINBOW = {0xFF5555, 0xFFAA33, 0xFFEE55, 0x66DD66, 0x55BBFF, 0xAA77FF};

	/** Something that goes on for a moment. */
	private record Show(int from, int until, IntConsumer does, Runnable after) {
	}

	private final Game game;
	private final List<Show> shows = new ArrayList<>();
	/** Whoever won the last match or night wears a crown until the next one. */
	private UUID champion;

	Wardrobe(Game game) {
		this.game = game;
	}

	// What someone may wear

	int level(UUID id) {
		Stats.Line line = game.stats.of(id.toString());
		return line == null ? 1 : line.level();
	}

	boolean may(UUID id, Prefs.Pref pref, String choice) {
		return game.settings.allLooks || level(id) >= pref.level(choice);
	}

	/** What a new level brings, in words. Empty when nothing. */
	static String unlocks(int from, int to) {
		List<String> all = new ArrayList<>();
		for (Prefs.Pref pref : ALL) for (String choice : pref.choices) if (pref.level(choice) > from && pref.level(choice) <= to) all.add(pref.one + " " + choice);
		return all.size() > 3 ? String.join(", ", all.subList(0, 3)) + " and " + (all.size() - 3) + " more" : String.join(", ", all);
	}

	static String icon(String choice) {
		return ICONS.getOrDefault(choice, "name_tag");
	}

	/** Their name with the title they chose, for when they win. */
	String full(UUID id, String name) {
		String title = game.prefs.shown(id, Prefs.Pref.TITLE);
		return title.equals("Off") ? name : name + " " + title;
	}

	// The page

	void open(ServerPlayer p, Prefs.Pref tab) {
		Chest.open(p, "Matchpoint: Wardrobe", page -> draw(p, tab, page));
	}

	private void draw(ServerPlayer p, Prefs.Pref tab, Chest page) {
		UUID id = p.getUUID();
		int[] tabs = {1, 2, 3, 5, 6, 7};
		for (int i = 0; i < ALL.size(); i++) {
			Prefs.Pref pref = ALL.get(i);
			var picture = Chest.picture(pref.icon, Component.literal(pref.label).withStyle(pref == tab ? ChatFormatting.GREEN : ChatFormatting.AQUA), List.of(Chest.text(game.prefs.shown(id, pref), ChatFormatting.WHITE)));
			page.put(tabs[i], pref == tab ? Chest.shining(picture) : picture, () -> open(p, pref));
		}
		page.line(1, "purple");
		String now = game.prefs.shown(id, tab);
		int slot = 18;
		for (String choice : tab.choices) {
			boolean on = choice.equals(now), may = may(id, tab, choice);
			String shown = choice.equals("Off") ? "None" : choice;
			var picture = Chest.picture(may ? icon(choice) : "gray_dye", Component.literal((on ? "\u2714 " : "") + shown).withStyle(on ? ChatFormatting.GREEN : may ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY),
				may ? List.of() : List.of(Chest.text("Level " + tab.level(choice), ChatFormatting.GOLD)));
			page.put(slot++, on ? Chest.shining(picture) : picture, () -> {
				if (may) game.prefs.set(id, tab, choice);
				// The ones that are still locked can be tried on.
				preview(p, tab, choice);
			});
		}
		page.line(4, "purple");
		page.put(45, Chest.picture("arrow", Chest.text("Back", ChatFormatting.WHITE), List.of()), () -> game.menus.you.open(p));
		Stats.Line line = game.stats.of(id.toString());
		page.put(49, Chest.picture("experience_bottle", Chest.text("Level " + level(id), ChatFormatting.YELLOW), line == null ? List.of() : List.of(StatsPage.progress(line.toNext()))), (Chest.Click) null);
	}

	/** Shows it for real. Not in a round, where it would tell others where they are. */
	private void preview(ServerPlayer p, Prefs.Pref pref, String choice) {
		if (choice.equals("Off")) return;
		if (pref == Prefs.Pref.SOUND) {
			sound(p, choice, 1);
			return;
		}
		if (game.phase().running()) return;
		Vec3 ahead = p.getEyePosition().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(3.5));
		switch (pref) {
			case KILL -> kill(p.level(), ahead.subtract(0, 0.5, 0), choice, p);
			case WIN -> win(p, ahead, choice);
			case TRAIL -> {
				for (int i = 0; i < 6; i++) trail(p.level(), ahead.add((i - 2.5) * 0.5, -1.4, 0), choice, i * 7);
			}
			case DANCE -> dance(p, choice);
			default -> game.flash(p, Component.literal(p.getPlainTextName() + " " + choice).withStyle(ChatFormatting.GOLD));
		}
	}

	// What they do

	private static void noise(ServerLevel level, Vec3 at, String sound, float volume, float pitch) {
		BuiltInRegistries.SOUND_EVENT.get(Identifier.withDefaultNamespace(sound)).ifPresent(s -> level.playSound(null, at.x, at.y, at.z, s.value(), SoundSource.PLAYERS, volume, pitch));
	}

	private void sound(ServerPlayer p, String choice, float pitch) {
		String sound = SOUNDS.get(choice);
		if (sound != null) BuiltInRegistries.SOUND_EVENT.get(Identifier.withDefaultNamespace(sound)).ifPresent(s -> Game.soundFor(p, s.value(), pitch));
	}

	/** The sound of a kill, higher the longer the streak. Only they hear it. */
	void killed(ServerPlayer p, int streak) {
		String choice = game.prefs.shown(p.getUUID(), Prefs.Pref.SOUND);
		sound(p, choice, choice.equals("Pling") || choice.equals("Bell") || choice.equals("Crystal") ? 1.6f + Math.min(streak, 5) * 0.08f : choice.equals("Wither") || choice.equals("Dragon") ? 1.6f : 1);
	}

	/** What everyone sees where someone fell. */
	void kill(ServerLevel level, Vec3 at, String choice, ServerPlayer who) {
		switch (choice) {
			case "Lightning" -> game.flash(level, at.subtract(0, 1, 0));
			case "Gold" -> {
				Flair.send(level, ParticleTypes.WAX_ON, at, 40, 0.5, 0.7, 2);
				noise(level, at, "block.amethyst_block.break", 1, 1.6f);
			}
			case "Bubbles" -> {
				Flair.send(level, ParticleTypes.BUBBLE_POP, at, 60, 0.6, 0.7, 0.05);
				noise(level, at, "block.bubble_column.bubble_pop", 1, 1);
			}
			case "Rainbow" -> show(24, t -> {
				double a = t * 0.5;
				for (int i = 0; i < 6; i++) level.sendParticles(new DustParticleOptions(RAINBOW[i], 1.3f), at.x + Math.cos(a + i) * (0.4 + t * 0.05), at.y - 0.8 + t * 0.09, at.z + Math.sin(a + i) * (0.4 + t * 0.05), 1, 0, 0, 0, 0);
			}, null);
			case "Ghost" -> {
				ItemStack head = new ItemStack(Items.PLAYER_HEAD);
				if (who != null) head.set(net.minecraft.core.component.DataComponents.PROFILE, net.minecraft.world.item.component.ResolvableProfile.createResolved(who.getGameProfile()));
				Entity ghost = Displays.item(level, at, head, 1.2f);
				noise(level, at, "entity.allay.death", 1, 0.7f);
				show(34, t -> {
					if (ghost == null) return;
					ghost.snapTo(at.add(Math.sin(t * 0.3) * 0.2, t * 0.1, 0));
					if (t % 2 == 0) Flair.send(level, ParticleTypes.END_ROD, at.add(0, t * 0.1 - 0.3, 0), 1, 0.15, 0.1, 0.01);
				}, () -> Displays.remove(ghost));
			}
			case "Black hole" -> {
				noise(level, at, "block.portal.travel", 0.25f, 2);
				show(20, t -> {
					Flair.send(level, ParticleTypes.PORTAL, at, 24, 0.2, 0.2, 1.4);
					Flair.send(level, ParticleTypes.SQUID_INK, at, 5, 0.12, 0.12, 0);
				}, () -> Flair.send(level, ParticleTypes.REVERSE_PORTAL, at, 60, 0.1, 0.1, 0.5));
			}
			case "Fireworks" -> game.fireworks(level, at.subtract(0, 1.5, 0), 1);
			case "Falling anvil" -> {
				Entity anvil = Displays.block(level, at.add(0, 5, 0), Blocks.ANVIL.defaultBlockState(), 1);
				show(7, t -> {
					if (anvil != null) anvil.snapTo(at.add(0, 5 - t * 0.9, 0));
				}, () -> {
					Displays.remove(anvil);
					Flair.send(level, ParticleTypes.CLOUD, at.subtract(0, 0.8, 0), 20, 0.6, 0.1, 0.06);
					noise(level, at, "block.anvil.land", 0.6f, 0.9f);
				});
			}
			default -> Flair.burst(level, at, choice, 24);
		}
	}

	/** What everyone sees around someone who won. */
	void win(ServerPlayer p, Vec3 at, String choice) {
		ServerLevel level = p.level();
		switch (choice) {
			case "Fireworks" -> game.fireworks(level, at.subtract(0, 1.5, 0), 3);
			case "Lightning" -> game.flash(level, at.subtract(0, 1.5, 0));
			case "Gold" -> show(40, t -> {
				if (t % 2 == 0) Flair.send(level, ParticleTypes.WAX_ON, at.add(0, 1.2, 0), 14, 1, 0.6, 3);
			}, null);
			case "Rainbow" -> {
				Vec3 side = p.getLookAngle().multiply(1, 0, 1).normalize().yRot((float) Math.PI / 2);
				show(50, t -> {
					double a = Math.PI * t / 25;
					if (t > 25) return;
					for (int i = 0; i < 6; i++) {
						double r = 4 - i * 0.28;
						for (int half = 0; half < 2; half++) {
							double b = a + half * Math.PI / 50;
							level.sendParticles(new DustParticleOptions(RAINBOW[i], 1.6f), at.x + side.x * Math.cos(b) * r, at.y - 1 + Math.sin(b) * r, at.z + side.z * Math.cos(b) * r, 2, 0.02, 0.02, 0.02, 0);
						}
					}
				}, null);
			}
			case "Thunder" -> show(41, t -> {
				if (t % 8 == 0) game.flash(level, at.add(Math.cos(t) * 5, -1.5, Math.sin(t) * 5));
			}, null);
			case "Volcano" -> {
				noise(level, at, "entity.generic.explode", 0.7f, 0.6f);
				show(60, t -> {
					if (t % 2 == 0) Flair.send(level, ParticleTypes.LAVA, at, 5, 0.3, 0.1, 0);
					Flair.send(level, ParticleTypes.FLAME, at.add(0, 0.5, 0), 8, 0.12, 0.6, 0.12);
					if (t % 4 == 0) Flair.send(level, ParticleTypes.LARGE_SMOKE, at.add(0, 2, 0), 3, 0.3, 0.5, 0.02);
				}, null);
			}
			case "Big show" -> show(90, t -> {
				if (t % 10 == 0) game.fireworks(level, at.add(Math.cos(t) * 4, -1.5, Math.sin(t) * 4), 2);
			}, null);
			default -> Flair.burst(level, at, choice, 60);
		}
	}

	private static void trail(ServerLevel level, Vec3 at, String choice, int now) {
		switch (choice) {
			case "Sparks" -> Flair.send(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, 0.2, 0), 2, 0.15, 0.1, 0.05);
			case "Petals" -> Flair.send(level, ParticleTypes.CHERRY_LEAVES, at.add(0, 0.9, 0), 2, 0.25, 0.2, 0);
			case "Notes" -> {
				if (now % 4 == 0) level.sendParticles(ParticleTypes.NOTE, at.x, at.y + 0.5, at.z, 0, now % 24 / 24.0, 0, 0, 1);
			}
			case "Flames" -> Flair.send(level, ParticleTypes.FLAME, at.add(0, 0.1, 0), 2, 0.12, 0.03, 0.005);
			case "Snow" -> Flair.send(level, ParticleTypes.SNOWFLAKE, at.add(0, 0.3, 0), 3, 0.2, 0.15, 0.01);
			case "Hearts" -> {
				if (now % 6 == 0) Flair.send(level, ParticleTypes.HEART, at.add(0, 0.5, 0), 1, 0.15, 0.1, 0);
			}
			case "Magic" -> Flair.send(level, ParticleTypes.ENCHANT, at.add(0, 0.9, 0), 6, 0.2, 0.3, 0.5);
			case "Gold" -> Flair.send(level, ParticleTypes.WAX_ON, at.add(0, 0.2, 0), 1, 0.15, 0.1, 0.5);
			case "Rainbow" -> level.sendParticles(new DustParticleOptions(RAINBOW[now / 2 % 6], 1.1f), at.x, at.y + 0.15, at.z, 3, 0.1, 0.05, 0.1, 0);
			case "Stars" -> Flair.send(level, ParticleTypes.END_ROD, at.add(0, 0.25, 0), 1, 0.12, 0.1, 0.01);
			default -> {
			}
		}
	}

	/** What the winner does with everyone watching. */
	void dance(ServerPlayer p, String choice) {
		ServerLevel level = p.level();
		Vec3 at = p.position();
		switch (choice) {
			case "Dancers" -> {
				List<Entity> all = new ArrayList<>();
				for (int i = 0; i < 4; i++) {
					double a = Math.toRadians(p.getYRot()) + Math.PI / 4 + Math.PI / 2 * i;
					Vec3 spot = at.add(Math.cos(a) * 2.2, 0, Math.sin(a) * 2.2);
					if (!level.getBlockState(BlockPos.containing(spot.add(0, 0.2, 0))).getCollisionShape(level, BlockPos.containing(spot.add(0, 0.2, 0))).isEmpty()) continue;
					Entity made = Displays.statue(level, spot, p.getYRot(), p, 1);
					if (made != null) all.add(made);
				}
				List<Vec3> spots = all.stream().map(Entity::position).toList();
				show(140, t -> {
					if (t % 4 == 0) noise(level, at, "block.note_block." + (t % 16 == 0 ? "basedrum" : t % 8 == 0 ? "snare" : "hat"), 0.7f, 1);
					for (int i = 0; i < all.size(); i++) {
						Entity dancer = all.get(i);
						if (dancer.isRemoved()) continue;
						float yaw = p.getYRot() + (t % 32 < 16 ? (t % 8 < 4 ? 30 : -30) : t * 22.5f);
						dancer.snapTo(spots.get(i).add(0, t % 8 < 4 ? (t % 4) * 0.1 : (4 - t % 4) * 0.1, 0), yaw, 0);
						dancer.setYHeadRot(yaw);
						if (t % 8 == i % 2 * 4 && dancer instanceof net.minecraft.world.entity.LivingEntity living) Flair.swing(living);
					}
				}, () -> all.forEach(e -> {
					if (!e.isRemoved()) Flair.send(level, ParticleTypes.POOF, e.position().add(0, 1, 0), 12, 0.2, 0.5, 0.02);
					Displays.remove(e);
				}));
			}
			case "Crown" -> {
				Entity crown = Displays.item(level, at.add(0, 2.6, 0), new ItemStack(Items.GOLDEN_HELMET), 1.1f);
				show(160, t -> {
					if (crown == null || p.isRemoved()) return;
					Vec3 now = p.position().add(0, p.getBbHeight() + 0.75 + Math.sin(t * 0.12) * 0.1, 0);
					crown.snapTo(now, t * 6, 0);
					if (t % 3 == 0) Flair.send(p.level(), ParticleTypes.WAX_ON, now, 1, 0.3, 0.2, 0.5);
				}, () -> Displays.remove(crown));
			}
			case "Statue" -> {
				Vec3 way = p.getLookAngle().multiply(1, 0, 1).normalize();
				Vec3 spot = Vec3.atBottomCenterOf(game.surface(level, BlockPos.containing(at.add(way.scale(7)))));
				Entity statue = Displays.statue(level, spot.subtract(0, 7, 0), p.getYRot() + 180, p, 3.5f);
				noise(level, at, "entity.ravager.roar", 0.6f, 0.5f);
				show(160, t -> {
					if (statue == null || t > 40) return;
					statue.snapTo(spot.subtract(0, 7 - t * 0.175, 0), p.getYRot() + 180, 0);
					if (t % 2 == 0) Flair.send(level, ParticleTypes.CLOUD, spot, 8, 1.4, 0.1, 0.03);
				}, () -> {
					if (statue != null && !statue.isRemoved()) Flair.send(level, ParticleTypes.POOF, spot.add(0, 3, 0), 60, 1, 2.5, 0.03);
					Displays.remove(statue);
				});
			}
			case "Chickens" -> {
				List<Mob> all = new ArrayList<>();
				show(170, t -> {
					if (t > 60 || t % 6 != 0) return;
					Mob one = game.events.spawnAt(EntityTypes.CHICKEN, p.position().add((game.random().nextDouble() - 0.5) * 6, 6, (game.random().nextDouble() - 0.5) * 6));
					if (one != null) all.add(one);
				}, () -> all.forEach(e -> {
					if (e.isAlive()) Flair.send(level, ParticleTypes.POOF, e.position(), 6, 0.2, 0.2, 0.02);
					e.discard();
				}));
			}
			default -> {
			}
		}
	}

	private void show(int ticks, IntConsumer does, Runnable after) {
		int now = game.server.getTickCount();
		shows.add(new Show(now, now + ticks, does, after));
	}

	/** Nothing stays behind when a round starts or the world closes. */
	void clear() {
		for (Show s : List.copyOf(shows)) if (s.after != null) s.after.run();
		shows.clear();
	}

	void crowned(UUID id) {
		if (champion != null && !champion.equals(id)) crown(game.server.getPlayerList().getPlayer(champion), false);
		champion = id;
	}

	/** The champion wears a crown while nobody fights. It's only for show, so their own things stay as they are. */
	private void crown(ServerPlayer p, boolean on) {
		if (p == null || !p.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) return;
		for (ServerPlayer o : game.server.getPlayerList().getPlayers()) if (o != p && o.level() == p.level()) o.connection.send(new ClientboundSetEquipmentPacket(p.getId(), List.of(Pair.of(EquipmentSlot.HEAD, on ? new ItemStack(Items.GOLDEN_HELMET) : ItemStack.EMPTY))));
	}

	void tick() {
		int now = game.server.getTickCount();
		for (Show s : List.copyOf(shows)) {
			if (now >= s.until) {
				shows.remove(s);
				if (s.after != null) s.after.run();
			} else s.does.accept(now - s.from);
		}
		if (champion != null && now % 40 == 0) crown(game.server.getPlayerList().getPlayer(champion), !game.phase().running());
		if (now % 2 != 0 || game.phase().running() && (game.secret() || game.settings.goal == Settings.Goal.DISGUISE)) return;
		for (ServerPlayer p : game.server.getPlayerList().getPlayers()) {
			String trail = game.prefs.shown(p.getUUID(), Prefs.Pref.TRAIL);
			if (trail.equals("Off") || !p.isSprinting() || p.isSpectator() || p.hasEffect(MobEffects.INVISIBILITY)) continue;
			trail(p.level(), p.position(), trail, now);
		}
	}

	/** For the chat line about a new level. */
	static Component news(int from, int to) {
		String what = unlocks(from, to);
		return what.isEmpty() ? Component.empty() : Component.literal("New in your wardrobe: " + what + " ").withStyle(ChatFormatting.LIGHT_PURPLE)
			.append(Component.literal("[Open]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("/mp wardrobe"))));
	}
}
