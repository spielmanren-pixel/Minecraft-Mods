package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.gravity.GauntletItem;
import dev.gravity.GravityBlock;
import dev.gravity.Moves;
import dev.gravity.Telekinesis;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;

/** Full body poses, so that everyone else gets to see how cool you look. Each one fades in and out by itself. */
public record BodyPose(float hold, float zip, float dive, float land, float surf, float bank, boolean rightHand, float time) {
	public static final RenderStateDataKey<BodyPose> KEY = RenderStateDataKey.create(() -> "gravitygauntlet pose");
	private static final float LANDING_SECONDS = 0.75F;
	private static final Map<Avatar, Memory> MEMORY = new WeakHashMap<>();

	private static final class Memory {
		private float hold;
		private float zip;
		private float dive;
		private float surf;
		private boolean diving;
		private long landed;
		private long last = System.nanoTime();
	}

	public static BodyPose of(final Avatar entity) {
		Memory memory = MEMORY.get(entity);
		boolean ready = GauntletItem.isHolding(entity);
		if (memory == null) {
			if (!ready) {
				return null;
			}

			MEMORY.put(entity, memory = new Memory());
		}

		long now = System.nanoTime();
		double seconds = Math.clamp((now - memory.last) / 1.0E9, 0.0, 0.1);
		memory.last = now;
		boolean surfing = entity.getVehicle() instanceof GravityBlock;
		boolean zipping = entity.hasAttached(Moves.ZIP_TO) || entity.getAttachedOrElse(Moves.LAUNCHED, false);
		boolean diving = entity.getAttachedOrElse(Moves.DIVING, false);
		boolean holding = ready && !zipping && !diving && (entity.getAttachedOrElse(Moves.CHARGING, false) || !entity.getAttachedOrElse(Telekinesis.HELD_IDS, List.of()).isEmpty());
		if (memory.diving && !diving && entity.onGround()) {
			memory.landed = now;
		}

		memory.diving = diving;
		memory.hold += ((holding ? 1.0F : 0.0F) - memory.hold) * (float)BlockVisual.ease(12.0, seconds);
		memory.zip += ((zipping ? 1.0F : 0.0F) - memory.zip) * (float)BlockVisual.ease(14.0, seconds);
		memory.dive += ((diving ? 1.0F : 0.0F) - memory.dive) * (float)BlockVisual.ease(diving ? 14.0 : 30.0, seconds);
		memory.surf += ((surfing ? 1.0F : 0.0F) - memory.surf) * (float)BlockVisual.ease(9.0, seconds);
		float sinceLanding = memory.landed == 0L ? LANDING_SECONDS : (now - memory.landed) / 1.0E9F;
		// Drop to one knee in an instant, hold it, then rise.
		float land = sinceLanding >= LANDING_SECONDS ? 0.0F : Mth.smoothstep(Math.min(1.0F, (LANDING_SECONDS - sinceLanding) / 0.35F));
		boolean mainHand = entity.getMainHandItem().getItem() instanceof GauntletItem;
		boolean right = (entity.getMainArm() == HumanoidArm.RIGHT) == mainHand;
		return new BodyPose(memory.hold, memory.zip, memory.dive, land, memory.surf, entity.getVehicle() instanceof GravityBlock board ? BlockVisual.of(board).bank : 0.0F, right, (float)(now / 1.0E9 % 3600.0));
	}

	public void rotate(final PoseStack pose) {
		float lean = -68.0F * this.zip - 28.0F * this.dive;
		if (Math.abs(lean) > 0.1F) {
			pose.translate(0.0F, 0.9F, 0.0F);
			pose.rotateDegrees(Axis.XP, lean);
			pose.translate(0.0F, -0.9F, 0.0F);
		}

		if (this.land > 0.0F) {
			pose.translate(0.0F, -0.42F * this.land, 0.0F);
		}

		if (this.surf > 0.01F) {
			// Leans with the board, crouched low.
			pose.rotateDegrees(Axis.ZP, -this.bank * 0.8F * this.surf);
			// Side on, like on a real board.
			pose.rotateDegrees(Axis.YP, (this.rightHand ? -50.0F : 50.0F) * this.surf);
		}
	}

	private static void blend(final ModelPart part, final float amount, final float xRot, final float yRot, final float zRot) {
		if (amount > 0.001F) {
			part.xRot = Mth.lerp(amount, part.xRot, xRot);
			part.yRot = Mth.lerp(amount, part.yRot, yRot);
			part.zRot = Mth.lerp(amount, part.zRot, zRot);
		}
	}

	public void apply(final HumanoidModel<?> model, final float swing) {
		ModelPart glove = this.rightHand ? model.rightArm : model.leftArm;
		ModelPart other = this.rightHand ? model.leftArm : model.rightArm;
		float side = this.rightHand ? 1.0F : -1.0F;
		float sway = Mth.sin(this.time * 3.8F);
		// The arm points where you look, and gets out of the way for a punch.
		float hold = this.hold * (1.0F - Mth.sin(Math.min(1.0F, swing) * Mth.PI));
		blend(glove, hold, model.head.xRot - 1.5F + sway * 0.05F, model.head.yRot - side * 0.1F, Mth.cos(this.time * 3.8F) * 0.05F);
		blend(other, hold * 0.6F, 0.35F, 0.0F, -side * (0.35F + sway * 0.03F));

		blend(glove, this.zip, -2.95F, 0.0F, side * 0.08F);
		blend(other, this.zip, 0.45F, 0.0F, -side * 0.3F);
		blend(model.rightLeg, this.zip, 0.25F + Mth.sin(this.time * 9.0F) * 0.12F, 0.0F, 0.06F);
		blend(model.leftLeg, this.zip, 0.25F - Mth.sin(this.time * 9.0F) * 0.12F, 0.0F, -0.06F);
		model.head.xRot -= 0.85F * this.zip;

		// One knee up, fist drawn back overhead.
		ModelPart front = this.rightHand ? model.leftLeg : model.rightLeg;
		ModelPart rear = this.rightHand ? model.rightLeg : model.leftLeg;
		blend(glove, this.dive, -2.75F + Mth.sin(this.time * 40.0F) * 0.03F, 0.0F, side * 0.35F);
		blend(other, this.dive, -0.9F, 0.0F, -side * 0.7F);
		blend(front, this.dive, -1.15F, 0.0F, 0.0F);
		blend(rear, this.dive, 0.65F, 0.0F, 0.0F);

		// Hero landing: knee and fist on the ground, other arm flung out behind.
		blend(glove, this.land, -0.75F, 0.0F, -side * 0.15F);
		blend(other, this.land, 0.9F, 0.0F, -side * 1.1F);
		blend(front, this.land, -1.45F, 0.0F, 0.0F);
		blend(rear, this.land, 1.25F, 0.0F, 0.0F);

		blend(glove, this.surf, -0.25F, 0.0F, side * (1.25F + Mth.sin(this.time * 2.6F) * 0.12F));
		blend(other, this.surf, -0.15F, 0.0F, -side * (1.15F - Mth.sin(this.time * 2.6F + 0.6F) * 0.12F));
		blend(model.rightLeg, this.surf, -0.12F, 0.0F, 0.3F);
		blend(model.leftLeg, this.surf, 0.12F, 0.0F, -0.3F);
		// Turned sideways, but still looking ahead.
		model.head.yRot += side * 0.87F * this.surf;
	}
}
