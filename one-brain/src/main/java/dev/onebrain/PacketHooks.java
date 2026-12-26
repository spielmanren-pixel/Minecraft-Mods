package dev.onebrain;

import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Input;
import org.jspecify.annotations.Nullable;

/** Decides what to do with everything a player's game says while they're part of a body. */
public final class PacketHooks {
	/** Ticks a friend's game may keep its own guess about a block before it hears what really happened. */
	private static final int GUESS = 8;

	private PacketHooks() {
	}

	public static @Nullable Rider friend(ServerPlayer player) {
		return Game.rider(player);
	}

	private static boolean may(ServerPlayer player, Part part) {
		return Game.current().has(player.getUUID(), part);
	}

	/** Every key is kept. Which ones count is decided when they're used, so a held key works straight after a swap. */
	public static void move(Rider rider, Input input) {
		rider.inputs.move = input;
	}

	public static void attack(Rider rider) {
		rider.inputs.attackClick();
	}

	public static void punch(Rider rider) {
		rider.inputs.punch();
	}

	public static void use(Rider rider, int sequence, boolean mayHold) {
		rider.player.resetLastActionTime();
		if (sequence >= 0) {
			rider.ackLater(sequence, may(rider.player, Part.USE) ? GUESS : 0, true);
		}
		if (may(rider.player, Part.USE)) {
			rider.inputs.useClick(mayHold);
		}
	}

	/** True to stop here. */
	public static boolean action(Rider rider, ServerboundPlayerActionPacket packet) {
		rider.player.resetLastActionTime();
		switch (packet.getAction()) {
			case START_DESTROY_BLOCK -> {
				rider.inputs.mineStart();
				ack(rider, packet);
			}
			case CHANGE_DESTROY_DIRECTION -> {
				rider.inputs.mineOn();
				ack(rider, packet);
			}
			case STOP_DESTROY_BLOCK -> {
				// They finished a block, and are probably still holding the button.
				rider.inputs.mineOn();
				ack(rider, packet);
			}
			case ABORT_DESTROY_BLOCK -> {
				rider.inputs.mineStop();
				ack(rider, packet);
			}
			case STAB -> rider.inputs.attackClick();
			case RELEASE_USE_ITEM, CANCEL_USE_ITEM -> rider.inputs.useStop();
			case SWAP_ITEM_WITH_OFFHAND -> {
				if (may(rider.player, Part.HOTBAR)) {
					return false;
				}
				rider.resync();
			}
			case DROP_ITEM, DROP_ALL_ITEMS -> {
				if (may(rider.player, Part.INVENTORY)) {
					if (!rider.player.getInventory().getSelectedItem().isEmpty()) {
						Game.current().onDrop(rider.player);
					}
					return false;
				}
				rider.resync();
			}
		}
		return true;
	}

	private static void ack(Rider rider, ServerboundPlayerActionPacket packet) {
		rider.ackLater(packet.getSequence(), may(rider.player, Part.ATTACK) ? GUESS : 0, false);
	}

	/** True if they may not touch the inventory right now. */
	public static boolean refuseMenu(ServerPlayer player) {
		Rider rider = Game.rider(player);
		if (rider == null || may(player, Part.INVENTORY)) {
			return false;
		}
		rider.resync();
		return true;
	}

	/** @param slot where their game says it is, or -1 when they're asking for something else */
	public static boolean refuseSlot(ServerPlayer player, int slot) {
		if (!Game.isBody(player) && !Game.isRider(player) || may(player, Part.HOTBAR)) {
			return false;
		}
		int real = player.getInventory().getSelectedSlot();
		if (slot != real) {
			player.connection.send(new ClientboundSetHeldSlotPacket(real));
		}
		return true;
	}

	public static void slotMoved(ServerPlayer player) {
		if ((Game.isBody(player) || Game.isRider(player)) && may(player, Part.HOTBAR)) {
			Game.current().slot(player, player.getInventory().getSelectedSlot());
		}
	}
}
