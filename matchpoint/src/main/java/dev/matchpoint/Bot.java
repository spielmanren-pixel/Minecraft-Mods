package dev.matchpoint;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A player the computer plays. To the game and to everyone in it, it's a player like any other: it walks, fights,
 * carries things and can be beaten. There's just nobody at the other end, so the server moves it itself. What it does
 * comes from its {@link Brain}.
 */
public final class Bot extends ServerPlayer {
	private final MinecraftServer home;
	/** Blocks fallen since it last stood on something. */
	private double dropped;

	Bot(MinecraftServer server, ServerLevel level, GameProfile profile) {
		super(server, level, profile, ClientInformation.createDefault());
		home = server;
	}

	/** The same one again, for when it comes back to life. */
	public Bot again(ServerLevel level) {
		return new Bot(home, level, getGameProfile());
	}

	/** Everything that's sent to it goes nowhere. */
	static net.minecraft.network.Connection nobody() {
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(PacketFlow.SERVERBOUND) {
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
		double from = getY();
		super.tick();
		doTick();
		falls(from - getY());
	}

	/** Falls hurt. A game that's played by someone tells the server about its falls, so here that's done by hand. */
	private void falls(double down) {
		if (isInWater() || onClimbable() || isSpectator() || isPassenger() || hasEffect(MobEffects.SLOW_FALLING) || hasEffect(MobEffects.LEVITATION) || Math.abs(down) > 12) {
			dropped = 0;
			return;
		}
		if (down > 0) dropped += down;
		if (!onGround()) return;
		if (dropped > 1) {
			BlockPos at = BlockPos.containing(getX(), getY() - 0.3, getZ());
			BlockState on = level().getBlockState(at);
			on.getBlock().fallOn(level(), on, at, this, dropped);
		}
		dropped = 0;
	}

	/** Nobody else says where it goes, so the server works out all of its moves. */
	public boolean isClientAuthoritative() {
		return false;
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
