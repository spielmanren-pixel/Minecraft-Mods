package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;
import java.util.function.Predicate;

/** Sun, moon and weather that only one person sees. */
public final class Skies {
	private Skies() {
	}

	static final Predicate<Ctx> SKY = c -> c.overworld() && c.openSky();
	static final Predicate<Ctx> DAY = SKY.and(c -> c.level.isBrightOutside());
	static final Predicate<Ctx> NIGHT = SKY.and(c -> c.level.isDarkOutside());
	/** Dry now, and somewhere rain can be seen. */
	static final Predicate<Ctx> DRY = c -> !c.level.isRaining() && c.rainShows();

	private static void sky(int level, String id, String text, Predicate<Ctx> when, Consumer<Ctx> act) {
		Library.add(level, Kind.SKY, id, text, c -> {
			if (!when.test(c)) {
				return false;
			}
			act.accept(c);
			return true;
		});
	}

	/** For things only the sun or moon does. It waits until they're looking that way. */
	private static void glance(int level, String id, String text, boolean moon, Consumer<Ctx> act) {
		sky(level, id, "next time they can see the " + (moon ? "moon" : "sun") + ", " + text, (moon ? NIGHT : DAY).and(c -> !c.level.isRaining()),
				c -> c.when(15, n -> n.sunInView(moon), act));
	}

	private static Consumer<Ctx> shift(int by, int ticks) {
		return c -> {
			Fx.sky(c.p, by);
			c.undo(ticks, n -> Fx.realSky(n.p));
		};
	}

	public static void add() {
		glance(1, "sun ahead", "it's slightly ahead for a minute", false, shift(250, 1200));
		glance(1, "sun behind", "it's slightly behind for a minute", false, shift(-250, 1200));
		glance(1, "sun jump", "it twitches", false, shift(120, 3));
		glance(1, "moon", "it's in the wrong phase", true, shift(24000, 2400));
		glance(1, "moon far", "it's in the opposite phase", true, shift(96000, 2400));
		glance(2, "hour ahead", "the day is an hour ahead for a minute", false, shift(1000, 1200));
		glance(2, "hour behind", "the day is an hour behind for a minute", false, shift(-1000, 1200));
		glance(2, "sun blink", "it jumps back and corrects itself", false, shift(-900, 8));
		sky(3, "night blink", "it's night for a blink", DAY, shift(12000, 3));
		sky(3, "night second", "it's night for a second", DAY, shift(12000, 20));
		glance(3, "afternoon", "the day skips three hours for ten seconds", false, shift(3000, 200));
		sky(4, "night ten", "it's night for ten seconds, only for them", DAY, shift(12000, 200));
		glance(2, "drift", "it moves four times too fast for 30 seconds, then snaps back", false, c -> {
			int[] by = {0};
			c.repeat(2, 600, n -> {
				Fx.sky(n.p, by[0] += 6);
				return true;
			});
			c.undo(602, n -> Fx.realSky(n.p));
		});
		glance(3, "sun back", "it goes backwards for 20 seconds", false, c -> {
			int[] by = {0};
			c.repeat(2, 400, n -> {
				Fx.sky(n.p, by[0] -= 14);
				return true;
			});
			c.undo(402, n -> Fx.realSky(n.p));
		});
		glance(4, "sun sways", "it rocks from side to side", false, c -> {
			c.repeat(2, 400, n -> {
				Fx.sky(n.p, (long) (Math.sin(n.p.tickCount / 15.0) * 700));
				return true;
			});
			c.undo(402, n -> Fx.realSky(n.p));
		});
		sky(4, "strobe", "day and night swap once a second for five seconds", SKY, c -> {
			for (int i = 0; i < 5; i++) {
				int by = i % 2 == 0 ? 12000 : 0;
				c.later(1 + i * 20, n -> Fx.sky(n.p, by));
			}
			c.undo(102, n -> Fx.realSky(n.p));
		});
		for (int seconds : new int[]{2, 8, 30, 90}) {
			sky(seconds == 30 ? 1 : seconds == 8 ? 3 : 2, "drizzle " + seconds, "it rains for " + seconds + " seconds, only on them", DRY, c -> {
				Fx.rain(c.p, seconds > 20 ? 0.35f : 0.8f, 0);
				c.undo(seconds * 20, n -> Fx.realRain(n.p));
			});
		}
		sky(1, "grey", "the sky dims a little, no rain", DRY, c -> {
			Fx.rain(c.p, 0.12f, 0);
			c.undo(800, n -> Fx.realRain(n.p));
		});
		sky(2, "dark cloud", "the sky darkens as if a storm is coming, then doesn't", DRY, c -> {
			for (int i = 1; i <= 20; i++) {
				float dark = i / 25f;
				c.later(i * 10, n -> Fx.rain(n.p, dark, dark / 2));
			}
			c.undo(260, n -> Fx.realRain(n.p));
		});
		sky(3, "stops for them", "when it's raining, it stops for them only", c -> c.level.isRaining() && c.rainShows(), c -> {
			Fx.rain(c.p, 0, 0);
			c.undo(400, n -> Fx.realRain(n.p));
		});
		sky(4, "storm", "a whole thunderstorm, only for them, for 30 seconds", DRY, c -> {
			Fx.rain(c.p, 1, 1);
			for (int i = 1; i < 5; i++) {
				c.later(i * 110, n -> Fx.play(n.p, "entity.lightning_bolt.thunder", n.offset(n.between(0, 360), 10, 10), 4, 0.8f));
			}
			c.undo(600, n -> Fx.realRain(n.p));
		});
		for (int far : new int[]{70, 30, 12}) {
			Library.add(far > 50 ? 2 : far > 20 ? 3 : 4, Kind.SKY, "lightning " + far, "silent, harmless lightning about " + far + " blocks away", c -> {
				for (int i = 0; i < 6 && SKY.test(c); i++) {
					var at = c.offset(c.between(-40, 40), far, 0);
					at = new Vec3(at.x, c.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z)), at.z);
					if (c.clear(at.add(0, 12, 0))) {
						return Fx.ghost(c, Fx.mob("lightning_bolt"), at, 20, 0, false, e -> e.setSilent(true)) != null;
					}
				}
				return false;
			});
		}
		Library.add(4, Kind.SKY, "guardian", "the elder guardian's face flashes up", c -> {
			Fx.send(c.p, new ClientboundGameEventPacket(ClientboundGameEventPacket.GUARDIAN_ELDER_EFFECT, 1));
			return true;
		});
	}
}
