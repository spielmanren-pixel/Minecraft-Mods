package dev.matchpoint;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundChunksBiomesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * What the air of a map is like: how green the grass is, what color the water and the sky have, and what floats around
 * in it. All of it is only told to the players' games. The world itself never changes, so there's nothing to put back.
 */
public final class Air {
	private final Game game;
	private ArenaMap map;
	/** Its air, when it isn't the one of the map. */
	private String other;
	private ServerLevel level;
	private BlockPos middle = BlockPos.ZERO;
	private int radius, x, z, reach, age;
	/** One uniform piece of biome for every layer of a chunk, ready to be sent. */
	private byte[] painted;

	Air(Game game) {
		this.game = game;
	}

	/** The place in the game that has the colors and the air this map should have. */
	private static String biome(ArenaMap map) {
		return switch (map) {
			case SNOW_TOWER -> "ice_spikes";
			case STADIUM -> "flower_forest";
			case HAUNTED_MANOR -> "pale_garden";
			case SKY_ISLANDS, SKY_RING, BRIDGE_ISLES, LOBBY, BED_ISLANDS, RING, STAGE -> "cherry_grove";
			case JUNGLE -> "dark_forest";
			case COLOSSEUM, TOWN, CASTLE, PLOTS -> "flower_forest";
			case CANYON -> "plains";
			case VOLCANO -> "warm_ocean";
			default -> null;
		};
	}

	/** What floats around in it. */
	private static ParticleOptions dust(ArenaMap map) {
		return switch (map) {
			case SNOW_TOWER -> ParticleTypes.SNOWFLAKE;
			case HAUNTED_MANOR -> ParticleTypes.ASH;
			case ANVIL_YARD, VOLCANO -> ParticleTypes.WHITE_ASH;
			case JUNGLE -> ParticleTypes.FIREFLY;
			case RING, SKY_RING -> ParticleTypes.CHERRY_LEAVES;
			default -> null;
		};
	}

	boolean on() {
		return map != null;
	}

	/** From now on, everyone near this place sees it with its own colors. */
	void begin(ServerLevel level, BlockPos middle, int radius, ArenaMap map, String other) {
		end();
		String name = other != null ? other : biome(map);
		if (name == null) return;
		Holder<Biome> biome = level.registryAccess().lookupOrThrow(Registries.BIOME).get(ResourceKey.create(Registries.BIOME, Identifier.withDefaultNamespace(name))).orElse(null);
		if (biome == null) return;
		LevelChunk any = level.getChunkAt(middle);
		this.level = level;
		this.map = map;
		this.other = other;
		this.middle = middle;
		this.radius = radius;
		x = middle.getX() >> 4;
		z = middle.getZ() >> 4;
		// A little further than the map, or the colors would blend with the world around it.
		reach = (radius + 14 >> 4) + 3;
		PalettedContainer<Holder<Biome>> piece = any.getSection(0).getBiomes().recreate();
		for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) for (int c = 0; c < 4; c++) piece.set(a, b, c, biome);
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		for (int i = 0; i < any.getSectionsCount(); i++) piece.write(buffer);
		painted = new byte[buffer.readableBytes()];
		buffer.readBytes(painted);
		for (ServerPlayer p : level.players()) greet(p);
	}

	/** A match keeps what its map looked like, for its replay. */
	void keep(Recording.Round round) {
		if (map == null) return;
		round.air = map.name() + (other == null ? "" : ":" + other);
		round.airAt = middle;
		round.airSize = radius;
	}

	/** What colors there are now, to have them again later. */
	record Look(ServerLevel level, BlockPos middle, int radius, ArenaMap map, String other) {
	}

	Look now() {
		return map == null ? null : new Look(level, middle, radius, map, other);
	}

	void again(Look look) {
		if (look == null) end();
		else begin(look.level, look.middle, look.radius, look.map, look.other);
	}

	/** The colors a round was played in. A map from an older version may be one that's gone, and then it has none. */
	void again(ServerLevel level, Recording.Round round) {
		String[] was = round.air.split(":", 2);
		for (ArenaMap m : ArenaMap.values()) if (m.name().equals(was[0])) begin(level, round.airAt, round.airSize, m, was.length > 1 ? was[1] : null);
	}

	/** The real colors again. */
	void end() {
		if (map == null) return;
		map = null;
		List<LevelChunk> real = new ArrayList<>();
		for (ChunkPos at : area()) {
			LevelChunk chunk = level.getChunkSource().getChunkNow(at.x(), at.z());
			if (chunk != null) real.add(chunk);
		}
		for (ServerPlayer p : level.players()) {
			List<LevelChunk> mine = real.stream().filter(c -> Game.hasChunk(p, c.getPos().x(), c.getPos().z())).toList();
			if (!mine.isEmpty()) p.connection.send(ClientboundChunksBiomesPacket.forChunks(mine));
		}
		level = null;
	}

	private List<ChunkPos> area() {
		List<ChunkPos> all = new ArrayList<>();
		for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) all.add(new ChunkPos(x + dx, z + dz));
		return all;
	}

	private void greet(ServerPlayer p) {
		List<ClientboundChunksBiomesPacket.ChunkBiomeData> data = area().stream().filter(at -> Game.hasChunk(p, at.x(), at.z())).map(at -> new ClientboundChunksBiomesPacket.ChunkBiomeData(at, painted)).toList();
		if (!data.isEmpty()) p.connection.send(new ClientboundChunksBiomesPacket(data));
	}

	/** Someone just got this piece of the world, with its real colors. */
	public void sent(ServerPlayer p, ServerLevel in, int cx, int cz) {
		if (map == null || in != level || Math.abs(cx - x) > reach || Math.abs(cz - z) > reach) return;
		p.connection.send(new ClientboundChunksBiomesPacket(List.of(new ClientboundChunksBiomesPacket.ChunkBiomeData(new ChunkPos(cx, cz), painted))));
	}

	/** A few flakes, petals or sparks around everyone who's on the map. */
	void tick() {
		if (map == null || ++age % 5 != 0) return;
		ParticleOptions dust = dust(map);
		if (dust == null) return;
		boolean few = dust == ParticleTypes.FIREFLY || dust == ParticleTypes.END_ROD || dust == ParticleTypes.CHERRY_LEAVES;
		for (ServerPlayer p : level.players()) {
			if (Math.abs((p.getBlockX() >> 4) - x) > reach || Math.abs((p.getBlockZ() >> 4) - z) > reach) continue;
			if (few && age % 10 != 0) continue;
			level.sendParticles(p, dust, false, false, p.getX(), p.getY() + 4, p.getZ(), few ? 2 : 9, 9, 3.5, 9, 0.01);
		}
	}
}
