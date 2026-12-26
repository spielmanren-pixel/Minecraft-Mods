package dev.onebrain;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** The double agent: one player each round is told, in secret, to make something go wrong. */
final class Missions {
	private enum Mission {
		FALL("Make the body take fall damage", 1),
		SWIM("Keep the body in water for 10 seconds", 200),
		BURN("Set the body on fire", 1),
		DROP("Get 5 items thrown away", 5),
		HURT("Make the body lose 5 hearts in total", 10),
		STILL("Keep the body standing still for 15 seconds", 300),
		SPIN("Get the body to spin around 10 times", 3600),
		HUNGRY("Get the body down to 7 drumsticks or less", 1);

		final String text;
		final float needed;

		Mission(String text, float needed) {
			this.text = text;
			this.needed = needed;
		}
	}

	private final Game game;
	private @Nullable Mission mission;
	private @Nullable UUID agent;
	private float done;
	private boolean finished;
	private float yaw;
	private double x;
	private double z;

	Missions(Game game) {
		this.game = game;
	}

	void onRound(boolean on) {
		reveal();
		if (!on) {
			return;
		}
		List<UUID> players = game.players();
		agent = players.get(game.random.nextInt(players.size()));
		mission = Mission.values()[game.random.nextInt(Mission.values().length)];
		done = 0;
		finished = false;
		ServerPlayer player = game.server.getPlayerList().getPlayer(agent);
		if (player != null) {
			player.sendSystemMessage(Component.literal("SECRET MISSION: ").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
					.append(Component.literal(mission.text + ". Don't let the others find out!").withStyle(ChatFormatting.RED)));
		}
	}

	/** Everyone finds out at the end of the round. */
	void reveal() {
		if (mission != null) {
			game.tellAll(Component.literal("The double agent was " + game.name(agent) + ": \"" + mission.text + "\". " + (finished ? "Mission complete!" : "Mission failed."))
					.withStyle(finished ? ChatFormatting.DARK_RED : ChatFormatting.GRAY));
		}
		cancel();
	}

	void cancel() {
		mission = null;
		agent = null;
	}

	void tick(ServerPlayer body) {
		if (mission == null || finished) {
			return;
		}
		switch (mission) {
			case SWIM -> streak(body.isInWater());
			case BURN -> add(body.isOnFire() ? 1 : 0);
			case STILL -> streak(Math.abs(body.getX() - x) + Math.abs(body.getZ() - z) < 0.01);
			case SPIN -> add(Math.abs(net.minecraft.util.Mth.wrapDegrees(body.getYRot() - yaw)));
			case HUNGRY -> add(body.getFoodData().getFoodLevel() <= 14 ? 1 : 0);
			default -> {
			}
		}
		x = body.getX();
		z = body.getZ();
		yaw = body.getYRot();
	}

	void onHurt(DamageSource source, float taken) {
		if (mission == Mission.FALL && source.is(DamageTypeTags.IS_FALL)) {
			add(1);
		} else if (mission == Mission.HURT) {
			add(taken);
		}
	}

	void onDrop() {
		if (mission == Mission.DROP) {
			add(1);
		}
	}

	private void streak(boolean still) {
		if (still) {
			add(1);
		} else {
			done = 0;
		}
	}

	private void add(float n) {
		if (mission == null || finished) {
			return;
		}
		done += n;
		if (done >= mission.needed) {
			finished = true;
			game.marks(agent).missions++;
			ServerPlayer player = game.server.getPlayerList().getPlayer(agent);
			if (player != null) {
				player.sendSystemMessage(Component.literal("Mission complete. Act natural.").withStyle(ChatFormatting.DARK_RED));
				Game.sound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 1);
			}
		}
	}
}
