package com.realsurvival.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.Mth;

/** A snowflake that sinks slowly, sways, turns, and fades out. */
class DriftingSnowParticle extends SingleQuadParticle {
	private final float phase = this.random.nextFloat() * Mth.TWO_PI;
	private final float turn = (this.random.nextFloat() - 0.5F) * 0.12F;

	DriftingSnowParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
		super(level, x, y, z, sprites.get(level.getRandom()));
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		this.gravity = 0.0F;
		this.friction = 0.96F;
		this.bbWidth = 0.05F;
		this.bbHeight = 0.05F;
		this.lifetime = 35 + this.random.nextInt(25);
		this.quadSize = 0.025F + this.random.nextFloat() * 0.03F;
	}

	@Override
	public void tick() {
		this.oRoll = this.roll;
		super.tick();
		if (!this.onGround) {
			this.roll += this.turn;
			this.xd += Mth.sin(this.age * 0.18F + this.phase) * 0.0009;
			this.zd += Mth.cos(this.age * 0.15F + this.phase) * 0.0009;
			this.yd = Math.max(this.yd - 0.0016, -0.03);
		}
		this.alpha = Math.min(1.0F, (this.lifetime - this.age) / 12.0F);
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}

	@Override
	protected int getLightCoords(float partialTicks) {
		return 15728880;
	}
}
