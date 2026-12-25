package com.realsurvival.mask;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A line between two marked points that flies straight ahead and cuts everything it sweeps over, once each. */
public class BloodWave extends Projectile {
	private static final EntityDataAccessor<Vector3fc> HALF = SynchedEntityData.defineId(BloodWave.class, EntityDataSerializers.VECTOR3);
	private static final double SPEED = 1.1;
	private static final int LIFE = 15;
	private static final double THICKNESS = 0.3;
	private static final float DAMAGE = 6.0F;
	private static final int EFFECT_TICKS = 120;

	private final Set<UUID> alreadyHit = new HashSet<>();

	public BloodWave(EntityType<? extends BloodWave> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
	}

	BloodWave(ServerLevel level, LivingEntity owner, Vec3 first, Vec3 second) {
		this(BloodMask.WAVE, level);
		this.setOwner(owner);
		this.setPos(owner.getEyePosition().add(first.add(second).scale(0.5)));
		Vec3 half = second.subtract(first).scale(0.5);
		this.entityData.set(HALF, new Vector3f((float) half.x, (float) half.y, (float) half.z));
		this.setDeltaMovement(first.add(second).normalize().scale(SPEED));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(HALF, new Vector3f());
	}

	/** From the middle of the wave to its second point. */
	public Vec3 half() {
		Vector3fc half = this.entityData.get(HALF);
		return new Vec3(half.x(), half.y(), half.z());
	}

	@Override
	public void tick() {
		super.tick();
		Vec3 movement = this.getDeltaMovement();
		if (!(this.level() instanceof ServerLevel level)) {
			this.setPos(this.position().add(movement));
			this.spawnTrail();
			return;
		}
		if (this.tickCount > LIFE || !(this.getOwner() instanceof LivingEntity owner) || owner.level() != level) {
			this.discard();
			return;
		}
		Vec3 from = this.position();
		BlockHitResult wall = level.clipIncludingBorder(new ClipContext(from, from.add(movement), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		boolean stopped = wall.getType() != HitResult.Type.MISS;
		Vec3 step = stopped ? wall.getLocation().subtract(from) : movement;
		this.cut(level, owner, from, step);
		this.setPos(from.add(step));
		if (stopped) {
			this.burst(level);
			this.discard();
		}
	}

	private void cut(ServerLevel level, LivingEntity owner, Vec3 from, Vec3 step) {
		Vec3 half = this.half();
		AABB area = new AABB(from.subtract(half), from.add(half)).minmax(new AABB(from.subtract(half).add(step), from.add(half).add(step))).inflate(THICKNESS + 0.5);
		int samples = Math.max(2, Mth.ceil(half.length() * 2.0 / 0.25));
		for (Entity target : level.getEntities(this, area, this::canHitEntity)) {
			AABB box = target.getBoundingBox().inflate(THICKNESS);
			for (int i = 0; i <= samples; i++) {
				Vec3 point = from.add(half.scale(2.0 * i / samples - 1.0));
				if ((box.contains(point) || box.clip(point, point.add(step)).isPresent()) && this.canReach(level, from, target)) {
					this.strike(level, owner, target);
					break;
				}
			}
		}
	}

	/** The ends of a wide wave must not reach through a wall. */
	private boolean canReach(ServerLevel level, Vec3 from, Entity target) {
		return level.clip(new ClipContext(from, target.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
	}

	private void strike(ServerLevel level, LivingEntity owner, Entity target) {
		this.alreadyHit.add(target.getUUID());
		if (!target.hurtServer(level, this.damageSources().thrown(this, owner), DAMAGE) || !(target instanceof LivingEntity living)) {
			return;
		}
		living.addEffect(new MobEffectInstance(BloodMask.BLEEDING, EFFECT_TICKS), owner);
		living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, EFFECT_TICKS), owner);
		if (living instanceof Mob mob) {
			// MobMixin keeps a blind mob from picking a target; this drops the one it has.
			mob.setTarget(null);
			mob.getNavigation().stop();
		}
		Vec3 at = living.getBoundingBox().getCenter();
		level.sendParticles(new DustParticleOptions(BleedingEffect.COLOR, 1.6F), at.x, at.y, at.z, 30, 0.3, 0.4, 0.3, 0.0);
		level.playSound(null, living.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.9F, 0.6F);
	}

	private void burst(ServerLevel level) {
		Vec3 half = this.half();
		for (int i = -4; i <= 4; i++) {
			Vec3 at = this.position().add(half.scale(i / 4.0));
			level.sendParticles(new DustParticleOptions(0xC01024, 1.4F), at.x, at.y, at.z, 4, 0.1, 0.1, 0.1, 0.0);
		}
	}

	@Override
	protected boolean canHitEntity(Entity target) {
		Entity owner = this.getOwner();
		return target != owner && target.canBeHitByProjectile() && !target.isSpectator() && !this.alreadyHit.contains(target.getUUID())
			&& !(owner != null && owner.isPassengerOfSameVehicle(target))
			&& !(target instanceof OwnableEntity pet && owner != null && pet.getOwner() == owner);
	}

	private void spawnTrail() {
		Vec3 half = this.half();
		for (int i = 0; i < 2; i++) {
			// Well behind the wave, so that it stays visible itself.
			Vec3 at = this.position().add(half.scale(this.random.nextDouble() * 2.0 - 1.0)).subtract(this.getDeltaMovement().scale(1.0 + this.random.nextDouble()));
			this.level().addParticle(new DustParticleOptions(this.random.nextBoolean() ? 0x8E0614 : 0xD0142A, 0.6F), at.x, at.y, at.z, 0.0, 0.0, 0.0);
		}
	}
}
