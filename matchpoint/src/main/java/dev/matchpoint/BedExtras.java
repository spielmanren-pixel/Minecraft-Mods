package dev.matchpoint;

import dev.matchpoint.BedWars.Coin;
import dev.matchpoint.BedWars.Team;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Things the Bed Wars shop only sells some weeks. Two of them every week, and now and then an upgrade. */
final class BedExtras {
	/** @param big what it costs with three or more on a team, @param most how many someone can buy in one game, or 0 */
	enum Extra {
		KEEPER("Portable Shopkeeper", "A shop wherever you are, for 30 seconds.", "villager_spawn_egg", 1, Coin.IRON, 40, 40, 0),
		BRIDGE_ZAPPER("Bridge Zapper", "Destroys up to 16 blocks of wool in a row.", "prismarine_crystals", 1, Coin.GOLD, 3, 3, 0),
		ICE_BRIDGE("Ice Bridge", "30 blocks of ice, straight ahead.", "ice", 1, Coin.GOLD, 5, 5, 0),
		COOKIE("Sugar Cookie", "Speed III and Jump Boost IV for 15 seconds.", "cookie", 1, Coin.EMERALD, 1, 1, 0),
		MEGA_TNT("Mega TNT", "Goes through everything, glass too.", "tnt", 1, Coin.EMERALD, 1, 2, 0),
		SNOWMAN("Snowman", "Throws snowballs at your enemies for a minute.", "carved_pumpkin", 1, Coin.IRON, 40, 40, 0),
		BLOCK_ZAPPER("Block Zapper", "Destroys any block a player placed.", "prismarine_shard", 1, Coin.GOLD, 5, 5, 0),
		COBWEB("Cobweb", "", "cobweb", 4, Coin.GOLD, 3, 3, 0),
		MACE("Mace", "The higher you fall, the harder it hits.", "mace", 1, Coin.EMERALD, 3, 3, 0),
		TELEPORTER("Unstable Teleportation Device", "Takes you home, to the middle or somewhere else.", "ender_eye", 1, Coin.GOLD, 8, 8, 5),
		WIND("Wind Charge", "", "wind_charge", 3, Coin.GOLD, 3, 3, 0),
		THROWN_TNT("Throwable TNT", "", "tnt", 1, Coin.GOLD, 6, 10, 0),
		MIRROR("Magic Mirror", "The next 3 hits don't count, for 10 seconds.", "glass_pane", 1, Coin.GOLD, 6, 6, 3),
		HAY("Hay Bale", "Breaks your fall.", "hay_block", 5, Coin.GOLD, 4, 4, 0),
		MACHINE_BOW("Machine Gun Bow", "Left-click shoots right away.", "bow", 1, Coin.EMERALD, 8, 8, 0),
		MIRACLE("Miracle of the Stars", "Brings your whole team home after 5 seconds.", "nether_star", 1, Coin.GOLD, 6, 12, 1),
		BLACK_HOLE("Black Hole", "Pulls in every enemy who comes close, for 10 seconds.", "black_dye", 1, Coin.EMERALD, 2, 2, 0);

		final String label, about, icon;
		final int count, small, big, most;
		final Coin coin;

		Extra(String label, String about, String icon, int count, Coin coin, int small, int big, int most) {
			this.label = label;
			this.about = about;
			this.icon = icon;
			this.count = count;
			this.coin = coin;
			this.small = small;
			this.big = big;
			this.most = most;
		}

		String key() {
			return BedWars.lower(name());
		}

		ItemStack make() {
			ItemStack stack = new ItemStack(Play.item(icon), count);
			if (this == COBWEB || this == WIND || this == HAY) return stack;
			if (this == MACE || this == MACHINE_BOW) stack.set(net.minecraft.core.component.DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
			if (this == MACE) return stack;
			stack.set(net.minecraft.core.component.DataComponents.ITEM_NAME, Component.literal(label));
			if (this == MACHINE_BOW) stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			return Goals.mark(stack, this == MEGA_TNT ? "mega" : key());
		}
	}

	private record Hole(Vec3 at, Contestant by, int until, Entity shown) {
	}

	private record Later(int at, Runnable what) {
	}

	private final BedWars war;
	private final List<Hole> holes = new ArrayList<>();
	private final List<Later> later = new ArrayList<>();
	private final List<Entity> shops = new ArrayList<>();

	BedExtras(BedWars war) {
		this.war = war;
	}

	// What there is this week

	/** Weeks begin on a Friday, like on the big servers. */
	static long week() {
		return Math.floorDiv(LocalDate.now().toEpochDay() - 1, 7);
	}

	static List<Extra> now(Settings s) {
		List<Extra> all = List.of(Extra.values());
		return switch (s.bedExtras) {
			case NONE -> List.of();
			case ALL -> all;
			case WEEKLY -> List.of(all.get((int) Math.floorMod(week() * 2, all.size())), all.get((int) Math.floorMod(week() * 2 + 1, all.size())));
		};
	}

	/** The better swords and the trap that sends someone home take turns too. */
	static boolean sharper(Settings s) {
		return s.bedExtras == Settings.Rotating.ALL || s.bedExtras == Settings.Rotating.WEEKLY && Math.floorMod(week(), 4) == 0;
	}

	static boolean illusion(Settings s) {
		return s.bedExtras == Settings.Rotating.ALL || s.bedExtras == Settings.Rotating.WEEKLY && Math.floorMod(week(), 4) == 2;
	}

	// What they do

	private static Extra of(ItemStack held) {
		for (Extra e : Extra.values()) if (Goals.marked(held, e.key())) return e;
		return null;
	}

	/** Something from here clicked on a block. Null when it isn't, or when it goes there like any block. */
	Boolean usesOn(Contestant c, ServerPlayer p, ItemStack held, BlockHitResult hit) {
		Extra e = of(held);
		if (e == null || e == Extra.MACHINE_BOW) return null;
		if (e != Extra.BLOCK_ZAPPER) return use(e, c, p, held, hit.getBlockPos());
		BlockPos pos = hit.getBlockPos();
		BlockState state = p.level().getBlockState(pos);
		if (war.ours.contains(pos.asLong()) || state.getBlock() instanceof BedBlock) {
			war.game.flash(p, Component.literal("You can only break blocks placed by a player!").withStyle(ChatFormatting.RED));
			return true;
		}
		zap(pos);
		return done(p, held);
	}

	/** Something from here used in the air. Null when it isn't. */
	Boolean uses(Contestant c, ServerPlayer p, ItemStack held) {
		Extra e = of(held);
		return e == null || e == Extra.MACHINE_BOW || e == Extra.BLOCK_ZAPPER ? null : use(e, c, p, held, null);
	}

	private Boolean done(ServerPlayer p, ItemStack held) {
		held.shrink(1);
		p.containerMenu.sendAllDataToRemote();
		return true;
	}

	private Boolean no(ServerPlayer p, String why) {
		war.game.flash(p, Component.literal(why).withStyle(ChatFormatting.RED));
		p.containerMenu.sendAllDataToRemote();
		return true;
	}

	private void zap(BlockPos pos) {
		ServerLevel level = war.game.arenaLevel();
		level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(level.getBlockState(pos)));
		war.set(pos, Blocks.AIR);
	}

	private Boolean use(Extra e, Contestant c, ServerPlayer p, ItemStack held, BlockPos on) {
		BedWars.Kit k = war.kitOf(c);
		if (war.game.clock - k.lastThrow < 4) {
			p.containerMenu.sendAllDataToRemote();
			return true;
		}
		k.lastThrow = war.game.clock;
		ServerLevel level = war.game.arenaLevel();
		Vec3 look = p.getLookAngle(), eye = p.getEyePosition(), ahead = p.position().add(new Vec3(look.x, 0, look.z).normalize().scale(1.6));
		switch (e) {
			case KEEPER -> {
				List<Entity> made = war.stand(ahead, p.getYRot() + 180, true);
				shops.addAll(made);
				in(600, () -> made.forEach(Entity::discard));
			}
			case BRIDGE_ZAPPER -> {
				BlockPos from = on != null && wool(on) ? on : null;
				if (from == null) for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-3, -2, -3), p.blockPosition().offset(3, 2, 3)))
					if (wool(pos) && (from == null || pos.distToCenterSqr(p.position()) < from.distToCenterSqr(p.position()))) from = pos.immutable();
				if (from == null) return no(p, "There's no wool near you!");
				Set<BlockPos> seen = new HashSet<>(Set.of(from));
				ArrayDeque<BlockPos> next = new ArrayDeque<>(seen);
				for (int n = 0; n < 16 && !next.isEmpty(); n++) {
					BlockPos pos = next.removeFirst();
					zap(pos);
					for (Direction way : Direction.values()) if (wool(pos.relative(way)) && seen.add(pos.relative(way))) next.add(pos.relative(way));
				}
			}
			case ICE_BRIDGE -> {
				Direction way = p.getDirection(), side = way.getClockWise();
				BlockPos start = p.blockPosition().below();
				for (int i = 1; i <= 30; i++) {
					BlockPos mid = start.relative(way, i);
					in(i / 2, () -> {
						for (int a = -1; a <= 1; a++) {
							BlockPos pos = mid.relative(side, a);
							if (!war.lay(pos, Blocks.PACKED_ICE, false)) continue;
							in(680, () -> {
								if (level.getBlockState(pos).is(Blocks.PACKED_ICE) && !war.ours.contains(pos.asLong())) zap(pos);
							});
						}
					});
				}
				war.noise(p.position(), "block.glass.place", 1, 1.2f);
			}
			case COOKIE -> {
				p.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 2, false, false, true));
				p.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 300, 3, false, false, true));
				war.noise(eye, "entity.player.burp", 0.6f, 1.2f);
			}
			case SNOWMAN -> war.helper(c, EntityTypes.SNOW_GOLEM, ahead, 60, "Snowman");
			case TELEPORTER -> {
				if (p.getY() < war.game.center.getY() - 6) return no(p, "You can't use this in the void!");
				List<BlockPos> spots = new ArrayList<>(war.plan.diamonds.stream().map(d -> war.game.center.offset(d[0], 0, d[1])).toList());
				Vec3 to = switch (war.game.random().nextInt(3)) {
					case 0 -> war.spot(war.team(c), BedPlan.SPAWN);
					case 1 -> Vec3.atBottomCenterOf(war.game.middle(level));
					default -> Vec3.atBottomCenterOf(spots.get(war.game.random().nextInt(spots.size())));
				};
				war.noise(p.position(), "entity.enderman.teleport", 1, 1);
				war.game.moveTo(p, to, p.getYRot());
				p.resetFallDistance();
				war.noise(to, "entity.enderman.teleport", 1, 1);
			}
			case THROWN_TNT -> {
				PrimedTnt tnt = war.light(c, p, eye.add(look.scale(0.5)).subtract(0, 0.5, 0), false);
				tnt.setDeltaMovement(look.scale(1.1).add(0, 0.2, 0));
			}
			case MIRROR -> {
				k.mirror = 3;
				k.mirrorUntil = war.game.clock + 200;
				war.noise(eye, "block.amethyst_block.chime", 1, 1.4f);
			}
			case MIRACLE -> {
				Team t = war.team(c);
				war.tellTeam(t, Component.literal(c.name).withStyle(t.color()).append(Component.literal(" used Miracle of the Stars! Your team goes home in 5 seconds.").withStyle(ChatFormatting.YELLOW)));
				in(100, () -> war.game.eachFighter((o, q) -> {
					if (o.team != t.index || !q.isAlive() || q.getY() < war.game.center.getY() - 6) return;
					Vec3 home = war.spot(t, BedPlan.SPAWN);
					war.game.moveTo(q, home, q.getYRot());
					q.resetFallDistance();
					war.noise(home, "entity.enderman.teleport", 1, 1.2f);
				}));
			}
			case BLACK_HOLE -> holes.add(new Hole(ahead.add(0, 1, 0), c, war.game.clock + 200, Displays.block(level, ahead.add(0, 1, 0), Play.block("black_concrete").defaultBlockState(), 0.7f)));
			default -> {
				return null;
			}
		}
		return done(p, held);
	}

	private boolean wool(BlockPos pos) {
		return war.game.arenaLevel().getBlockState(pos).is(net.minecraft.tags.BlockTags.WOOL) && !war.ours.contains(pos.asLong());
	}

	/** Left-click: one arrow, right away. */
	void swings(Contestant c, ServerPlayer p) {
		ItemStack held = p.getMainHandItem();
		if (!Goals.marked(held, Extra.MACHINE_BOW.key()) || !p.isAlive() || war.game.phase() != Phase.FIGHT) return;
		ItemStack arrows = ItemStack.EMPTY;
		for (int i = 0; i < 36 && arrows.isEmpty(); i++) if (p.getInventory().getItem(i).is(Items.ARROW)) arrows = p.getInventory().getItem(i);
		if (arrows.isEmpty()) return;
		Arrow arrow = new Arrow(p.level(), p, arrows.copyWithCount(1), held);
		arrow.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, 3, 1);
		arrow.setCritArrow(true);
		p.level().addFreshEntity(arrow);
		arrows.shrink(1);
		war.noise(p.getEyePosition(), "entity.arrow.shoot", 1, 1.2f);
	}

	private void in(int ticks, Runnable what) {
		later.add(new Later(war.game.clock + ticks, what));
	}

	void tick() {
		if (!later.isEmpty()) for (Later l : List.copyOf(later)) if (war.game.clock >= l.at) {
			later.remove(l);
			l.what.run();
		}
		for (Hole h : List.copyOf(holes)) {
			if (war.game.clock > h.until) {
				holes.remove(h);
				Displays.remove(h.shown);
				continue;
			}
			if (h.shown != null) h.shown.snapTo(h.at.x, h.at.y, h.at.z, war.game.clock * 14, 0);
			if (war.game.clock % 2 == 0) war.game.arenaLevel().sendParticles(ParticleTypes.PORTAL, h.at.x, h.at.y, h.at.z, 6, 0.8, 0.8, 0.8, 0.4);
			war.game.eachFighter((c, p) -> {
				Vec3 way = h.at.subtract(p.position().add(0, 0.9, 0));
				if (c.team == h.by.team || !p.isAlive() || way.length() > 3) return;
				Vec3 round = new Vec3(-way.z, 0, way.x).normalize().scale(0.18);
				Play.push(p, way.x * 0.22 + round.x, Math.clamp(way.y * 0.2, -0.2, 0.25), way.z * 0.22 + round.z);
			});
		}
	}

	void end() {
		for (Hole h : holes) Displays.remove(h.shown);
		holes.clear();
		later.clear();
		shops.forEach(Entity::discard);
		shops.clear();
	}
}
