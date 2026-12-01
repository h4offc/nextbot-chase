package net.nextbotchase.client.ragdoll;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.entity.RagdollEntity;

public class RagdollRenderState extends EntityRenderState {
	/** Joint positions relative to the entity's drawn position. */
	public final Vec3[] joints = new Vec3[RagdollEntity.JOINTS];
	public Identifier skin;
	public boolean slim;
}
