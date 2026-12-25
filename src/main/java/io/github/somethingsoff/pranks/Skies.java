package io.github.somethingsoff.pranks;

import io.github.somethingsoff.Ctx;
import io.github.somethingsoff.Fx;
import io.github.somethingsoff.Kind;
import io.github.somethingsoff.Library;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.world.level.Level;

/** Sun, moon and weather that only one person sees. */
public final class Skies {
	private Skies() {
	}

	private static void sky(int level, String id, String text, java.util.function.Consumer<Ctx> act) {
		Library.add(level, Kind.SKY, id, text, c -> {
			if (c.level.dimension() != Level.OVERWORLD) {
				return false;
			}
			act.accept(c);
			return true;
		});
	}

	private static void shift(int level, String id, String text, int by, int ticks) {
		sky(level, id, text, c -> {
			Fx.sky(c.p, by);
			c.undo(ticks, n -> Fx.realSky(n.p));
		});
	}

	public static void add() {
		shift(1, "sun ahead", "the sun is slightly ahead for a minute", 250, 1200);
		shift(1, "sun behind", "the sun is slightly behind for a minute", -250, 1200);
		shift(1, "sun jump", "the sun twitches", 120, 3);
		shift(1, "moon", "the moon is in the wrong phase", 24000, 2400);
		shift(1, "moon far", "the moon is in the opposite phase", 96000, 2400);
		shift(2, "hour ahead", "the day is an hour ahead for a minute", 1000, 1200);
		shift(2, "hour behind", "the day is an hour behind for a minute", -1000, 1200);
		shift(2, "sun blink", "the sun jumps back and corrects itself", -900, 8);
		shift(3, "night blink", "it's night for a blink", 12000, 3);
		shift(3, "night second", "it's night for a second", 12000, 20);
		shift(3, "afternoon", "the day skips three hours for ten seconds", 3000, 200);
		shift(4, "night ten", "it's night for ten seconds, only for them", 12000, 200);
		sky(2, "drift", "the sun moves four times too fast for 30 seconds, then snaps back", c -> {
			int[] by = {0};
			c.repeat(2, 600, n -> {
				Fx.sky(n.p, by[0] += 6);
				return true;
			});
			c.undo(602, n -> Fx.realSky(n.p));
		});
		sky(3, "sun back", "the sun goes backwards for 20 seconds", c -> {
			int[] by = {0};
			c.repeat(2, 400, n -> {
				Fx.sky(n.p, by[0] -= 14);
				return true;
			});
			c.undo(402, n -> Fx.realSky(n.p));
		});
		sky(4, "sun sways", "the sun rocks from side to side", c -> {
			c.repeat(2, 400, n -> {
				Fx.sky(n.p, (long) (Math.sin(n.p.tickCount / 15.0) * 700));
				return true;
			});
			c.undo(402, n -> Fx.realSky(n.p));
		});
		sky(4, "strobe", "day and night swap once a second for five seconds", c -> {
			for (int i = 0; i < 5; i++) {
				int by = i % 2 == 0 ? 12000 : 0;
				c.later(1 + i * 20, n -> Fx.sky(n.p, by));
			}
			c.undo(102, n -> Fx.realSky(n.p));
		});
		for (int seconds : new int[]{2, 8, 30, 90}) {
			sky(seconds == 30 ? 1 : seconds == 8 ? 3 : 2, "drizzle " + seconds, "it rains for " + seconds + " seconds, only on them", c -> {
				Fx.rain(c.p, seconds > 20 ? 0.35f : 0.8f, 0);
				c.undo(seconds * 20, n -> Fx.realRain(n.p));
			});
		}
		sky(1, "grey", "the sky dims a little, no rain", c -> {
			Fx.rain(c.p, 0.12f, 0);
			c.undo(800, n -> Fx.realRain(n.p));
		});
		sky(2, "dark cloud", "the sky darkens as if a storm is coming, then doesn't", c -> {
			for (int i = 1; i <= 20; i++) {
				float dark = i / 25f;
				c.later(i * 10, n -> Fx.rain(n.p, dark, dark / 2));
			}
			c.undo(260, n -> Fx.realRain(n.p));
		});
		sky(3, "stops for them", "when it's raining, it stops for them only", c -> {
			Fx.rain(c.p, 0, 0);
			c.undo(400, n -> Fx.realRain(n.p));
		});
		sky(4, "storm", "a whole thunderstorm, only for them, for 30 seconds", c -> {
			Fx.rain(c.p, 1, 1);
			for (int i = 1; i < 5; i++) {
				c.later(i * 110, n -> Fx.play(n.p, "entity.lightning_bolt.thunder", n.offset(n.between(0, 360), 10, 10), 4, 0.8f));
			}
			c.undo(600, n -> Fx.realRain(n.p));
		});
		for (int far : new int[]{70, 30, 12}) {
			sky(far > 50 ? 2 : far > 20 ? 3 : 4, "lightning " + far, "silent, harmless lightning about " + far + " blocks away", c -> {
				var at = c.offset(c.between(-50, 50), far, 0);
				Fx.ghost(c, Fx.mob("lightning_bolt"), at, 20, 0, false, e -> e.setSilent(true));
			});
		}
		Library.add(4, Kind.SKY, "guardian", "the elder guardian's face flashes up", c -> {
			Fx.send(c.p, new ClientboundGameEventPacket(ClientboundGameEventPacket.GUARDIAN_ELDER_EFFECT, 1));
			return true;
		});
	}
}
