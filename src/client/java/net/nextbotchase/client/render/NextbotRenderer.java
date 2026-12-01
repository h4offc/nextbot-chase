package net.nextbotchase.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.nextbotchase.client.bots.BotTextures;
import net.nextbotchase.client.bots.ClientBots;
import net.nextbotchase.entity.NextbotEntity;

/**
 * Draws a nextbot as a flat, upright picture that turns to face the camera (only around the vertical axis,
 * so it never tilts or sways).
 */
public class NextbotRenderer extends EntityRenderer<NextbotEntity, NextbotRenderState> {
	public NextbotRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.6f;
	}

	@Override
	public NextbotRenderState createRenderState() {
		return new NextbotRenderState();
	}

	@Override
	public void extractRenderState(NextbotEntity entity, NextbotRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.size = entity.getBotSize();
		ClientBots.Bot bot = ClientBots.get(entity.getBotId());
		BotTextures textures = bot != null ? bot.textures : null;
		if (textures != null) {
			state.texture = textures.current();
			state.aspect = textures.aspect();
		} else {
			state.texture = builtInTexture(entity.getBotId());
			state.aspect = 1.0f;
		}
	}

	/** Shown until a nextbot's picture has arrived from the server. */
	public static Identifier builtInTexture(String id) {
		return BotTextures.PLACEHOLDER;
	}

	@Override
	public void submit(NextbotRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float height = state.size;
		float width = height * Mth.clamp(state.aspect, 0.25f, 4.0f);

		// Face the camera position, turning only around the vertical axis.
		double dx = camera.pos.x - state.x;
		double dz = camera.pos.z - state.z;
		float yaw = (float) Math.toDegrees(Math.atan2(dx, dz));

		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
		int light = state.lightCoords;
		collector.submitCustomGeometry(poseStack, RenderTypes.entityCutoutNoCull(state.texture), (pose, consumer) -> {
			float hw = width / 2f;
			vertex(consumer, pose, light, -hw, 0, 0, 1);
			vertex(consumer, pose, light, hw, 0, 1, 1);
			vertex(consumer, pose, light, hw, height, 1, 0);
			vertex(consumer, pose, light, -hw, height, 0, 0);
		});
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, int light, float x, float y, float u, float v) {
		consumer.addVertex(pose, x, y, 0.0f)
				.setColor(-1)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light)
				.setNormal(pose, 0.0f, 1.0f, 0.0f);
	}
}
