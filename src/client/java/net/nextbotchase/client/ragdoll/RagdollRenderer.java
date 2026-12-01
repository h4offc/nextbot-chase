package net.nextbotchase.client.ragdoll;

import static net.nextbotchase.entity.RagdollEntity.*;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.entity.RagdollEntity;

/**
 * Draws a ragdoll with the vanilla player model and the caught player's skin: each body part (with its outer
 * skin layer) is placed at its joint and turned to point at the next one.
 */
public class RagdollRenderer extends EntityRenderer<RagdollEntity, RagdollRenderState> {
	private final PlayerModel wide;
	private final PlayerModel slim;

	public RagdollRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
		this.wide = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false);
		this.slim = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
		for (PlayerModel model : new PlayerModel[] {this.wide, this.slim}) {
			for (ModelPart part : parts(model)) {
				// Our pose stack places each part; the part itself adds nothing.
				part.x = part.y = part.z = 0;
				part.xRot = part.yRot = part.zRot = 0;
				part.visible = true;
			}
		}
	}

	private static ModelPart[] parts(PlayerModel m) {
		return new ModelPart[] {m.head, m.body, m.leftArm, m.rightArm, m.leftLeg, m.rightLeg};
	}

	@Override
	public RagdollRenderState createRenderState() {
		return new RagdollRenderState();
	}

	@Override
	public void extractRenderState(RagdollEntity entity, RagdollRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		Vec3 origin = new Vec3(state.x, state.y, state.z);
		for (int i = 0; i < JOINTS; i++) {
			state.joints[i] = entity.joint(i, partialTick).subtract(origin);
		}
		PlayerSkin skin = skinOf(entity);
		state.skin = skin.body().texturePath();
		state.slim = skin.model() == PlayerModelType.SLIM;
	}

	private static PlayerSkin skinOf(RagdollEntity entity) {
		var connection = Minecraft.getInstance().getConnection();
		PlayerInfo info = connection == null ? null : connection.getPlayerInfo(entity.playerId());
		return info != null ? info.getSkin() : DefaultPlayerSkin.get(entity.playerId());
	}

	@Override
	public void submit(RagdollRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Vec3[] j = state.joints;
		if (j[PELVIS] == null) {
			return;
		}
		PlayerModel model = state.slim ? this.slim : this.wide;
		var renderType = RenderTypes.entityTranslucent(state.skin);
		int light = state.lightCoords;

		// The way the chest faces: across the shoulders, then square to the spine.
		Vec3 left = j[L_SHOULDER].subtract(j[R_SHOULDER]);
		Vec3 spineDown = j[PELVIS].subtract(j[NECK]);
		Vec3 forward = left.cross(spineDown.scale(-1));

		part(collector, poseStack, model.body, j[NECK], spineDown, forward, renderType, light);
		part(collector, poseStack, model.head, j[NECK], j[NECK].subtract(j[HEAD]), forward, renderType, light);
		part(collector, poseStack, model.leftArm, j[L_SHOULDER], j[L_HAND].subtract(j[L_SHOULDER]), forward, renderType, light);
		part(collector, poseStack, model.rightArm, j[R_SHOULDER], j[R_HAND].subtract(j[R_SHOULDER]), forward, renderType, light);
		part(collector, poseStack, model.leftLeg, j[L_HIP], j[L_FOOT].subtract(j[L_HIP]), forward, renderType, light);
		part(collector, poseStack, model.rightLeg, j[R_HIP], j[R_FOOT].subtract(j[R_HIP]), forward, renderType, light);
		super.submit(state, poseStack, collector, camera);
	}

	/**
	 * Draws one model part with its pivot at {@code pivot}, its "down" (model +y) along {@code down} and its front
	 * (model -z) as close to {@code forward} as possible.
	 */
	private static void part(SubmitNodeCollector collector, PoseStack poseStack, ModelPart part, Vec3 pivot, Vec3 down,
			Vec3 forward, net.minecraft.client.renderer.rendertype.RenderType renderType, int light) {
		Vector3f my = new Vector3f((float) down.x, (float) down.y, (float) down.z);
		if (my.lengthSquared() < 1.0E-8f) {
			return;
		}
		my.normalize();
		Vector3f mz = new Vector3f((float) -forward.x, (float) -forward.y, (float) -forward.z);
		mz.sub(new Vector3f(my).mul(mz.dot(my)));            // square it to the part
		if (mz.lengthSquared() < 1.0E-6f) {
			mz = Math.abs(my.y) < 0.9f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
			mz.sub(new Vector3f(my).mul(mz.dot(my)));
		}
		mz.normalize();
		Vector3f mx = new Vector3f(my).cross(mz);
		Quaternionf rotation = new Matrix3f(mx, my, mz).getNormalizedRotation(new Quaternionf());

		poseStack.pushPose();
		poseStack.translate(pivot.x, pivot.y, pivot.z);
		poseStack.mulPose(rotation);
		collector.submitModelPart(part, poseStack, renderType, light, OverlayTexture.NO_OVERLAY, null);
		poseStack.popPose();
	}
}
