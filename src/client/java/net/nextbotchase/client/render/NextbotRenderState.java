package net.nextbotchase.client.render;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;

public class NextbotRenderState extends EntityRenderState {
	public Identifier texture;
	/** Picture height in blocks. */
	public float size;
	/** Width / height of the picture. */
	public float aspect = 1.0f;
}
