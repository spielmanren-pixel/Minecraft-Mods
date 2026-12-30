package dev.matchpoint.test;

import static dev.matchpoint.test.TestWorld.*;

import dev.matchpoint.ArenaMap;
import dev.matchpoint.Peek;
import dev.matchpoint.Phase;
import dev.matchpoint.Settings;
import java.awt.image.BufferedImage;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Whoever watches is a head that's as solid as a block: whatever is behind it, it looks the same. */
public class HeadsTest implements FabricClientGameTest {
	private static final int UP = 220;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!wanted("heads")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				join(s, "Friend1");
				join(s, "Friend2");
			});
			context.waitTicks(60);
			Settings settings = new Settings();
			settings.map = ArenaMap.MY_WORLD;
			settings.gatherMode = Settings.GatherMode.NOTHING;
			settings.countdown = 1;
			settings.graceSeconds = 60;
			settings.borderMinutes = 0;
			settings.fightMinutes = 20;
			settings.time = Settings.Time.DAY;
			settings.hostileMobs = false;
			settings.passiveMobs = false;
			settings.scoreboard = false;
			server.runOnServer(s -> settings.spectators.add(friend(s, "Friend1").getStringUUID()));
			action(server, "start", settings);
			waitFor(server, Phase.FIGHT, 1200);
			// A small stage high up, with a wall behind it.
			server.runOnServer(s -> {
				ServerPlayer me = host(s);
				BlockPos at = stage(me);
				for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) me.level().setBlockAndUpdate(at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
				me.teleportTo(me.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0, 0, true);
				friend(s, "Friend2").teleportTo(me.level(), at.getX() + 0.5, at.getY(), at.getZ() - 40.5, Set.of(), 0, 0, true);
				wall(me, concrete("white"));
			});
			place(server, 180, 0);
			context.waitTicks(100);
			solid(context, server, false);
			// Whoever watches too sees the same: the game's own way of showing invisible things to them is see-through.
			server.runOnServer(s -> host(s).setGameMode(net.minecraft.world.level.GameType.SPECTATOR));
			context.waitTicks(10);
			solid(context, server, true);
			server.runOnServer(s -> host(s).setGameMode(net.minecraft.world.level.GameType.SURVIVAL));
			context.waitTicks(10);
			faces(context, server);
			action(server, "stop", null);
			waitFor(server, Phase.ENDED, 200);
		}
	}

	private static BlockPos stage;

	private static BlockPos stage(ServerPlayer me) {
		if (stage == null) stage = me.blockPosition().atY(UP);
		return stage;
	}

	private static Block concrete(String color) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(color + "_concrete"));
	}

	private static void wall(ServerPlayer me, Block block) {
		BlockPos at = stage(me);
		for (int x = -14; x <= 14; x++) for (int y = -9; y <= 11; y++) me.level().setBlockAndUpdate(at.offset(x, y, 7), block.defaultBlockState());
	}

	/** Friend1's eyes, three blocks in front of mine. */
	private static void place(TestServerContext server, float yaw, float pitch) {
		server.runOnServer(s -> {
			ServerPlayer me = host(s), them = friend(s, "Friend1");
			BlockPos at = stage(me);
			them.teleportTo(me.level(), at.getX() + 0.5, at.getY(), at.getZ() + 3, Set.of(), yaw, pitch, true);
			them.setYHeadRot(yaw);
		});
	}

	/** The same head in front of a white and a black wall, and the white wall without it. */
	private static void solid(ClientGameTestContext context, TestServerContext server, boolean watching) {
		String who = watching ? "for whoever watches too" : "for whoever plays";
		server.runOnServer(s -> {
			wall(host(s), concrete("white"));
			check(Peek.heads() > 0, "There's a head");
		});
		context.waitTicks(30);
		BufferedImage white = Shots.bare(context, "head-white" + (watching ? "-watching" : ""));
		server.runOnServer(s -> wall(host(s), concrete("black")));
		context.waitTicks(30);
		BufferedImage black = Shots.bare(context, "head-black" + (watching ? "-watching" : ""));
		server.runOnServer(s -> {
			wall(host(s), concrete("white"));
			friend(s, "Friend1").teleportTo(host(s).level(), stage(host(s)).getX(), UP, stage(host(s)).getZ() - 60, Set.of(), 0, 0, true);
		});
		context.waitTicks(30);
		BufferedImage empty = Shots.bare(context, "head-gone" + (watching ? "-watching" : ""));
		place(server, 180, 0);
		context.waitTicks(10);
		int head = 0, wall = 0, ghost = 0, w = white.getWidth(), h = white.getHeight(), top = h, low = 0, left = w, right = 0;
		for (int x = w / 4; x < w * 3 / 4; x++) for (int y = h / 6; y < h * 5 / 6; y++) {
			boolean same = Shots.apart(white, black, x, y) < 14, bare = Shots.apart(white, empty, x, y) < 10;
			if (same) {
				head++;
				top = Math.min(top, y);
				low = Math.max(low, y);
				left = Math.min(left, x);
				right = Math.max(right, x);
			} else if (bare) wall++;
			else ghost++;
		}
		String saw = head + " places of the head, " + wall + " of the wall, " + ghost + " in between, from " + left + ", " + top + " to " + right + ", " + low + " of " + w + ", " + h;
		check(head > h * h / 60, "The head is there, " + who + ": " + saw);
		check(ghost < head / 40, "It's solid, and nothing see-through is around it, " + who + ": " + saw);
		check(head > (right - left) * (low - top) * 0.9, "It's a whole head without holes: " + saw);
		check(Math.abs((left + right) / 2 - w / 2) < w / 40 && Math.abs((top + low) / 2 - h / 2) < h / 12, "It's right where their eyes are: " + saw);
	}

	/** It looks where they look, the same way as a head that someone wears. */
	private static void faces(ClientGameTestContext context, TestServerContext server) {
		float[][] ways = {{180, 0}, {0, 0}, {180, 50}, {180, -50}};
		double[][][] mine = new double[ways.length][][], worn = new double[ways.length][][];
		for (int i = 0; i < ways.length; i++) {
			place(server, ways[i][0], ways[i][1]);
			context.waitTicks(12);
			mine[i] = middle(Shots.bare(context, "face-" + i));
		}
		server.runOnServer(s -> friend(s, "Friend1").teleportTo(host(s).level(), stage(host(s)).getX(), UP, stage(host(s)).getZ() - 60, Set.of(), 0, 0, true));
		for (int i = 0; i < ways.length; i++) {
			float yaw = ways[i][0], pitch = ways[i][1];
			server.runOnServer(s -> {
				ServerPlayer me = host(s);
				ServerLevel level = me.level();
				level.getEntitiesOfClass(ArmorStand.class, me.getBoundingBox().inflate(20)).forEach(ArmorStand::discard);
				ArmorStand stand = new ArmorStand(EntityTypes.ARMOR_STAND, level);
				ItemStack skull = new ItemStack(Items.PLAYER_HEAD);
				skull.set(DataComponents.PROFILE, ResolvableProfile.createResolved(friend(s, "Friend1").getGameProfile()));
				stand.setItemSlot(EquipmentSlot.HEAD, skull);
				stand.setNoGravity(true);
				stand.setInvisible(true);
				stand.setHeadPose(new net.minecraft.core.Rotations(pitch, 0, 0));
				stand.snapTo(stage(me).getX() + 0.5, me.getEyeY() - 1.68, stage(me).getZ() + 3, yaw, 0);
				stand.setYHeadRot(yaw);
				level.addFreshEntity(stand);
			});
			context.waitTicks(12);
			worn[i] = middle(Shots.bare(context, "worn-" + i));
		}
		for (int i = 0; i < ways.length; i++) {
			int best = 0;
			StringBuilder all = new StringBuilder();
			for (int k = 0; k < ways.length; k++) {
				double d = far(mine[i], worn[k]);
				all.append(String.format(java.util.Locale.ROOT, " %.1f", d));
				if (d < far(mine[i], worn[best])) best = k;
			}
			check(best == i, "The face looks where they look, number " + i + ":" + all);
		}
	}

	/** The middle of the picture in 12 by 12 patches, each its average color. */
	private static double[][] middle(BufferedImage picture) {
		int size = picture.getHeight() / 5, x0 = picture.getWidth() / 2 - size / 2, y0 = picture.getHeight() / 2 - size / 2, n = 12;
		double[][] patches = new double[n * n][3];
		for (int i = 0; i < n * n; i++) {
			int count = 0;
			for (int x = x0 + i % n * size / n; x < x0 + (i % n + 1) * size / n; x++) for (int y = y0 + i / n * size / n; y < y0 + (i / n + 1) * size / n; y++) {
				int c = picture.getRGB(x, y);
				for (int k = 0; k < 3; k++) patches[i][k] += c >> k * 8 & 255;
				count++;
			}
			for (int k = 0; k < 3; k++) patches[i][k] /= Math.max(1, count);
		}
		return patches;
	}

	private static double far(double[][] a, double[][] b) {
		double sum = 0;
		for (int i = 0; i < a.length; i++) for (int k = 0; k < 3; k++) sum += Math.abs(a[i][k] - b[i][k]);
		return sum / a.length / 3;
	}
}
