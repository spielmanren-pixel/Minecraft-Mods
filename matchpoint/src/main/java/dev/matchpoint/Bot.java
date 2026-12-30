package dev.matchpoint;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A player the computer plays. To the game and to everyone in it, it's a player like any other: it walks, fights,
 * carries things and can be beaten. There's just nobody at the other end, so the server moves it itself. What it does
 * comes from its {@link Brain}.
 */
public final class Bot extends ServerPlayer {
	private final MinecraftServer home;

	Bot(MinecraftServer server, ServerLevel level, GameProfile profile) {
		super(server, level, profile, ClientInformation.createDefault());
		home = server;
	}

	/** The same one again, for when it comes back to life. */
	public Bot again(ServerLevel level) {
		return new Bot(home, level, getGameProfile());
	}

	/** Everything that's sent to it goes nowhere. */
	static Connection nobody() {
		Connection connection = new Connection(PacketFlow.SERVERBOUND) {
			@Override
			public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
			}
		};
		new EmbeddedChannel(connection);
		return connection;
	}

	@Override
	public void tick() {
		// A game would say where it is. Here the server only has to keep the world around it going.
		if (tickCount % 10 == 0) {
			connection.resetPosition();
			level().getChunkSource().move(this);
		}
		super.tick();
		doTick();
	}

	/** Nobody else says where it goes, so the server works out everything about its moves, falls included. */
	public boolean isClientAuthoritative() {
		return false;
	}

	@Override
	protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
		doCheckFallDamage(0, y, 0, onGround);
	}

	@Override
	public boolean allowsListing() {
		return false;
	}

	@Override
	public String getIpAddress() {
		return "127.0.0.1";
	}

	/** In the list of players everyone can tell. */
	@Override
	public Component getTabListDisplayName() {
		return Component.literal(getPlainTextName()).append(Component.literal(" bot").withStyle(ChatFormatting.DARK_GRAY));
	}
}
