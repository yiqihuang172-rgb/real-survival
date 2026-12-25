package com.realsurvival.disc;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One flying disc. It circles along an ellipse whose far end is the target under the crosshair and ends in its owner's
 * hand. A wall throws it off that course: it ricochets, faster each time, and then flies straight home.
 */
public class FrostDisc extends Projectile {
	/** A disc is home after this many ticks at the latest. */
	public static final int MAX_LIFE = 140;
	private static final EntityDataAccessor<Boolean> LEFT = SynchedEntityData.defineId(FrostDisc.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> ENCHANTED = SynchedEntityData.defineId(FrostDisc.class, EntityDataSerializers.BOOLEAN);
	private static final double RANGE = 14.0;
	private static final double MAX_HALF_WIDTH = 1.2;
	/** How far beside the crosshair a creature may be and still be aimed at. */
	private static final float AIM_MARGIN = 0.5F;
	/** How fast the far end follows a walking target, in blocks per tick. */
	private static final double TRACKING_SPEED = 0.6;
	private static final double SPEED = 1.25;
	/** Each level of loyalty makes the disc this much faster. */
	private static final double LOYALTY_SPEED = 0.25;
	private static final double BOUNCE_ACCELERATION = 1.3;
	private static final double MAX_SPEED = 3.2;
	private static final int MAX_BOUNCES = 4;
	private static final int MAX_RICOCHET_TICKS = 25;
	private static final double HIT_MARGIN = 0.6;
	private static final float OUTBOUND_DAMAGE = 5.0F;
	private static final float RETURN_DAMAGE = 3.0F;

	private enum Course { ELLIPSE, RICOCHET, HOME }

	private final Set<UUID> alreadyHit = new HashSet<>();
	private @Nullable UUID pair;
	/** The item as it was thrown, for its enchantments. */
	private ItemStack weapon = ItemStack.EMPTY;
	private int loyalty;
	private Course course = Course.ELLIPSE;
	private boolean fromRightArm;
	// The ellipse: it starts at start, and its far end is start + forward * length.
	private Vec3 start = Vec3.ZERO;
	private Vec3 forward = Vec3.ZERO;
	private Vec3 sideways = Vec3.ZERO;
	private Vec3 farEnd = Vec3.ZERO;
	private @Nullable Entity target;
	private double length;
	private double halfWidth;
	private int lapTicks;
	private int lapTime;
	private double speed = SPEED;
	private int bounces;
	private int ricochetTicks;

	public FrostDisc(EntityType<? extends FrostDisc> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
	}

	FrostDisc(ServerLevel level, Player owner, ItemStack stack, boolean fromRightArm) {
		this(FrostDiscs.ENTITY, level);
		this.setOwner(owner);
		this.pair = stack.get(FrostDiscs.PAIR_ID);
		this.weapon = stack.copy();
		this.loyalty = EnchantmentHelper.getTridentReturnToOwnerAcceleration(level, stack, this);
		this.speed = SPEED * (1.0 + LOYALTY_SPEED * this.loyalty);
		this.entityData.set(LEFT, FrostDiscItem.isLeft(stack));
		this.entityData.set(ENCHANTED, stack.isEnchanted());
		this.fromRightArm = fromRightArm;
		this.start = hand(owner, fromRightArm);
		this.setPos(this.start);
		this.planEllipse(owner);
		this.setDeltaMovement(this.ellipse(1, this.start).subtract(this.start));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(LEFT, false);
		builder.define(ENCHANTED, false);
	}

	public boolean isLeft() {
		return this.entityData.get(LEFT);
	}

	public boolean isEnchanted() {
		return this.entityData.get(ENCHANTED);
	}

	public int bounces() {
		return this.bounces;
	}

	public double speed() {
		return this.speed;
	}

	private static Vec3 hand(Player player, boolean rightArm) {
		return player.getEyePosition().add(0.0, -0.35, 0.0).add(Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F).scale(rightArm ? 0.35 : -0.35));
	}

	private void planEllipse(Player owner) {
		Vec3 eye = owner.getEyePosition();
		Vec3 look = owner.getLookAngle();
		Vec3 farthest = eye.add(look.scale(RANGE));
		HitResult wall = this.level().clip(new ClipContext(eye, farthest, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
		EntityHitResult aimed = ProjectileUtil.getEntityHitResult(this.level(), this, eye, wall.getLocation(),
			new AABB(eye, wall.getLocation()).inflate(1.0), this::canHitEntity, AIM_MARGIN);

		// Without a creature in the crosshair the lap has its full size, and walls in the way make the disc bounce.
		this.target = aimed != null ? aimed.getEntity() : null;
		this.setFarEnd(aimed != null ? aimed.getEntity().getBoundingBox().getCenter() : farthest);
		this.sideways = Vec3.directionFromRotation(0.0F, owner.getYRot() + (this.fromRightArm ? 90.0F : -90.0F));
		this.halfWidth = Math.min(MAX_HALF_WIDTH, this.length * 0.15);
		if (aimed != null) {
			// In a narrow place a slimmer ellipse still reaches the creature.
			while (this.halfWidth > 0.2 && !this.wayOutIsClear()) {
				this.halfWidth *= 0.5;
			}
		}
		double a = this.length / 2.0;
		double lap = 2.0 * Math.PI * Math.sqrt((a * a + this.halfWidth * this.halfWidth) / 2.0);
		this.lapTicks = Math.max(10, Mth.ceil(lap / this.speed));
	}

	private void setFarEnd(Vec3 farEnd) {
		Vec3 axis = farEnd.subtract(this.start);
		this.farEnd = farEnd;
		this.length = Math.max(axis.length(), 2.0);
		this.forward = axis.normalize();
	}

	/** On the way out the far end follows the target, so walking away from the disc does not make it miss. */
	private void followTarget() {
		if (this.target == null || !this.target.isAlive() || this.target.level() != this.level()) {
			return;
		}
		Vec3 now = this.target.getBoundingBox().getCenter();
		Vec3 change = now.subtract(this.farEnd);
		if (now.distanceTo(this.start) <= RANGE + 4.0) {
			this.setFarEnd(change.length() <= TRACKING_SPEED ? now : this.farEnd.add(change.normalize().scale(TRACKING_SPEED)));
		}
	}

	private boolean wayOutIsClear() {
		Vec3 from = this.start;
		for (int i = 1; i <= 6; i++) {
			Vec3 to = this.ellipse(Math.PI * i / 6.0);
			if (this.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) {
				return false;
			}
			from = to;
		}
		return true;
	}

	private Vec3 ellipse(double angle) {
		return this.start.add(this.forward.scale(this.length / 2.0 * (1.0 - Math.cos(angle)))).add(this.sideways.scale(this.halfWidth * Math.sin(angle)));
	}

	/** The way back bends towards wherever the owner's hand is now. */
	private Vec3 ellipse(int time, Vec3 handNow) {
		double progress = Math.min(1.0, time / (double) Math.max(1, this.lapTicks));
		double homeward = Math.clamp(progress * 2.0 - 1.0, 0.0, 1.0);
		return this.ellipse(progress * 2.0 * Math.PI).add(handNow.subtract(this.start).scale(homeward * homeward * (3.0 - 2.0 * homeward)));
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level() instanceof ServerLevel level) {
			this.tickServer(level);
		} else {
			this.setPos(this.position().add(this.getDeltaMovement()));
			this.spawnTrail();
		}
	}

	private void tickServer(ServerLevel level) {
		if (!(this.getOwner() instanceof Player owner) || !owner.isAlive() || owner.level() != level) {
			// The item restores the disc by itself.
			this.discard();
			return;
		}
		if (this.tickCount >= MAX_LIFE) {
			this.arrive(level, owner);
			return;
		}
		if (this.tickCount % 5 == 1) {
			level.playSound(null, this, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.25F, 1.8F);
		}

		Vec3 hand = hand(owner, this.fromRightArm);
		switch (this.course) {
			case ELLIPSE -> {
				this.lapTime++;
				if (this.lapTime <= this.lapTicks / 2) {
					this.followTarget();
				}
				if (this.lapTime == this.lapTicks / 2 + 1) {
					// Whoever was hit on the way out can be hit once more on the way back.
					this.alreadyHit.clear();
				}
				if (this.lapTime >= this.lapTicks) {
					this.arrive(level, owner);
				} else {
					this.fly(level, owner, this.ellipse(this.lapTime, hand).subtract(this.position()),
						this.lapTime <= this.lapTicks / 2 ? OUTBOUND_DAMAGE : RETURN_DAMAGE);
				}
			}
			case RICOCHET -> {
				if (++this.ricochetTicks > MAX_RICOCHET_TICKS) {
					this.goHome();
				} else {
					this.fly(level, owner, this.getDeltaMovement(), OUTBOUND_DAMAGE);
				}
			}
			case HOME -> {
				Vec3 way = hand.subtract(this.position());
				this.speed = Math.min(MAX_SPEED, this.speed + 0.1 * (1 + this.loyalty));
				if (way.length() <= this.speed) {
					this.arrive(level, owner);
				} else {
					// Straight through anything in between, so it always gets there.
					this.strikeAlong(level, owner, way.normalize().scale(this.speed), RETURN_DAMAGE);
				}
			}
		}
	}

	private void fly(ServerLevel level, Player owner, Vec3 movement, float damage) {
		Vec3 from = this.position();
		BlockHitResult hit = level.clipIncludingBorder(new ClipContext(from, from.add(movement), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (hit.getType() == HitResult.Type.MISS) {
			this.strikeAlong(level, owner, movement, damage);
			// A tick covers more than one block, and none of them should be skipped.
			int steps = Mth.ceil(movement.length() * 2.0);
			for (int i = 1; i <= steps; i++) {
				this.chillBlocks(level, owner, BlockPos.containing(from.add(movement.scale(i / (double) steps))));
			}
			return;
		}
		this.strikeAlong(level, owner, hit.getLocation().subtract(from), damage);
		this.bounce(level, hit, movement);
	}

	private void bounce(ServerLevel level, BlockHitResult hit, Vec3 movement) {
		Vec3 normal = hit.getDirection().getUnitVec3();
		this.setPos(hit.getLocation().add(normal.scale(0.05)));
		this.bounces++;
		this.speed = Math.min(MAX_SPEED, this.speed * BOUNCE_ACCELERATION);
		Vec3 direction = movement.subtract(normal.scale(2.0 * movement.dot(normal))).normalize();
		this.setDeltaMovement(direction.scale(this.speed));
		this.alreadyHit.clear();
		this.course = Course.RICOCHET;

		level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY(), this.getZ(), 10 + 5 * this.bounces, 0.1, 0.1, 0.1, 0.12);
		level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY(), this.getZ(), 4 + 2 * this.bounces, 0.05, 0.05, 0.05, 0.12);
		level.playSound(null, this, FrostDiscs.ICE_HIT, SoundSource.PLAYERS, 1.0F, Math.min(2.0F, 1.2F + 0.2F * this.bounces));
		if (this.bounces > MAX_BOUNCES) {
			this.goHome();
		}
	}

	private void goHome() {
		this.course = Course.HOME;
		this.alreadyHit.clear();
	}

	/** Moves the disc and hits everything it passes. */
	private void strikeAlong(ServerLevel level, Player owner, Vec3 movement, float damage) {
		Vec3 from = this.position();
		Vec3 to = from.add(movement);
		for (Entity target : level.getEntities(this, new AABB(from, to).inflate(HIT_MARGIN + 0.5), this::canHitEntity)) {
			AABB box = target.getBoundingBox().inflate(HIT_MARGIN);
			if (box.contains(from) || box.clip(from, to).isPresent()) {
				this.strike(level, owner, target, damage);
			}
		}
		this.setPos(to);
		this.setDeltaMovement(movement);
	}

	private void strike(ServerLevel level, Player owner, Entity target, float damage) {
		this.alreadyHit.add(target.getUUID());
		if (target.is(EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)) {
			damage *= 2.0F;
		}
		if (target instanceof LivingEntity living) {
			// Both discs may land in the same moment, and each one should count.
			living.damageCooldownTime = 0;
		}
		DamageSource source = this.damageSources().thrown(this, owner);
		damage = EnchantmentHelper.modifyDamage(level, this.weapon, target, source, damage);
		if (target.hurtServer(level, source, damage) && target instanceof LivingEntity living) {
			Frost.addStack(living, level);
		}
		Vec3 at = target.getBoundingBox().getCenter();
		level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 15, 0.3, 0.3, 0.3, 0.1);
		level.playSound(null, target.blockPosition(), FrostDiscs.ICE_BREAK, SoundSource.PLAYERS, 0.5F, 1.8F);
	}

	private void arrive(ServerLevel level, Player owner) {
		FrostDiscItem.returnDisc(owner, this.pair, this.isLeft());
		Vec3 hand = hand(owner, this.fromRightArm);
		level.sendParticles(ParticleTypes.SNOWFLAKE, hand.x, hand.y - 0.2, hand.z, 6, 0.15, 0.15, 0.15, 0.03);
		level.playSound(null, owner.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
		this.discard();
	}

	@Override
	protected boolean canHitEntity(Entity target) {
		Entity owner = this.getOwner();
		return target != owner && target.canBeHitByProjectile() && !target.isSpectator() && !this.alreadyHit.contains(target.getUUID())
			&& !(owner != null && owner.isPassengerOfSameVehicle(target))
			&& !(target instanceof OwnableEntity pet && owner != null && pet.getOwner() == owner);
	}

	/** Puts out fire and leaves thin ice, which melts again, on water. */
	private void chillBlocks(ServerLevel level, Player owner, BlockPos here) {
		for (BlockPos pos : new BlockPos[] {here, here.below()}) {
			if (level.getBlockState(pos).getBlock() instanceof BaseFireBlock && owner.mayInteract(level, pos)) {
				level.removeBlock(pos, false);
				level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.8F);
			}
		}
		BlockPos water = here.below();
		if (level.getBlockState(water).is(Blocks.WATER) && level.getFluidState(water).isSource() && level.getBlockState(here).isAir() && owner.mayInteract(level, water)) {
			level.setBlockAndUpdate(water, Blocks.FROSTED_ICE.defaultBlockState());
			level.scheduleTick(water, Blocks.FROSTED_ICE, Mth.nextInt(this.random, 60, 120));
		}
	}

	private void spawnTrail() {
		// Behind the disc, so the disc itself stays visible. A faster disc leaves a denser trail.
		int flakes = 3 + (int) (this.getDeltaMovement().length() * 2.0);
		for (int i = 0; i < flakes; i++) {
			Vec3 at = this.position().subtract(this.getDeltaMovement().scale(0.4 + this.random.nextDouble()));
			this.level().addParticle(FrostDiscs.DRIFTING_SNOW, at.x + this.spread(), at.y + 0.1 + this.spread() * 0.3, at.z + this.spread(),
				this.spread() * 0.05, 0.0, this.spread() * 0.05);
		}
		if (this.tickCount % 3 == 0) {
			Vec3 at = this.position().subtract(this.getDeltaMovement());
			this.level().addParticle(ParticleTypes.END_ROD, at.x, at.y + 0.1, at.z, 0.0, 0.0, 0.0);
		}
	}

	private double spread() {
		return (this.random.nextDouble() - 0.5) * 0.8;
	}
}
