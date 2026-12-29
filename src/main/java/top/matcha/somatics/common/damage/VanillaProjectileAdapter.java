package top.matcha.somatics.common.damage;

import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.damage.DamagePacket;
import top.matcha.somatics.api.damage.DamageResolver;
import top.matcha.somatics.api.damage.HitReceipt;
import top.matcha.somatics.api.damage.ResolutionOutcome;
import top.matcha.somatics.api.parts.BodyPartRegistry;
import top.matcha.somatics.api.parts.HitzoneApi;
import top.matcha.somatics.api.shield.DamageShieldApi;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ImmunityShieldState;
import top.matcha.somatics.api.shield.ProjectileDisposition;
import top.matcha.somatics.api.shield.ShieldResolver;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.common.parts.BodyPartEntity;
import top.matcha.somatics.common.shield.ShieldRuntime;
import top.matcha.somatics.mixin.AbstractArrowAccessor;

public class VanillaProjectileAdapter {

	private VanillaProjectileAdapter() {
	}

	// 箭矢 tick 移动前检查耐久护盾碰撞箱（普通箭矢命中 AABB 即停在护盾上）.
	public static boolean interceptArrowSweep(AbstractArrow arrow) {
		if (!(arrow.level() instanceof ServerLevel level) || arrow.isRemoved() || arrow.isNoPhysics()) {
			return false;
		}
		Vec3 motion = arrow.getDeltaMovement();
		if (motion.lengthSqr() < 1.0E-7D) {
			return false;
		}
		Vec3 start = arrow.position();
		Vec3 end = start.add(motion);
		AABB swept = arrow.getBoundingBox().expandTowards(motion).inflate(1.0D);
		List<LivingEntity> hosts = level.getEntitiesOfClass(LivingEntity.class, swept, (living) -> {
			if (living.isRemoved() || !living.isAlive() || !BodyPartRegistry.hasParts(living.getType())) {
				return false;
			}
			return ShieldRuntime.store().get(living.getUUID())
					.map((state) -> {
						return state instanceof DurabilityShieldState;
					}).orElse(false);
		});
		if (hosts.isEmpty()) {
			return false;
		}
		double blockDistance = Double.MAX_VALUE;
		BlockHitResult blockHit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, arrow));
		if (blockHit.getType() != HitResult.Type.MISS) {
			blockDistance = start.distanceTo(blockHit.getLocation());
		}
		LivingEntity bestHost = null;
		DurabilityShieldState bestShield = null;
		int bestBox = -1;
		double bestDistance = Double.MAX_VALUE;
		for (LivingEntity host : hosts) {
			ShieldState state = ShieldRuntime.store().get(host.getUUID()).orElse(null);
			if (!(state instanceof DurabilityShieldState durability)) {
				continue;
			}
			List<AABB> boxes = DamageShieldApi.getHitboxes(host, 1.0F);
			for (int index = 0; index < boxes.size(); index++) {
				double distance = segmentBoxDistance(boxes.get(index), start, end);
				if (distance >= 0.0D && distance < bestDistance) {
					bestDistance = distance;
					bestHost = host;
					bestShield = durability;
					bestBox = index;
				}
			}
		}
		if (bestHost == null || bestDistance > blockDistance + 1.0E-6D) {
			return false;
		}
		DamageSource source = arrow.damageSources().arrow(arrow, arrow.getOwner());
		DamagePacket packet = VanillaDamageAdapter.fromVanillaSource(source, arrowDamage(arrow),
				bestShield.spec().hitzones());
		DamageResolver.resolveShieldHit(level, packet, bestHost, bestShield.spec().sourceId(), bestBox);
		arrow.discard();
		return true;
	}

	// 箭矢即将命中实体前的护盾判定.
	public static boolean interceptArrowOnEntity(AbstractArrow arrow, EntityHitResult result) {
		if (!(arrow.level() instanceof ServerLevel level) || arrow.isRemoved()) {
			return false;
		}
		Entity hitEntity = result.getEntity();
		LivingEntity host;
		BodyPartEntity part = null;
		if (hitEntity instanceof BodyPartEntity bodyPart) {
			host = bodyPart.getParent();
			part = bodyPart;
		} else if (hitEntity instanceof LivingEntity living) {
			host = living;
		} else {
			return false;
		}
		if (host.level() != level || host.isRemoved() || !host.isAlive() || !BodyPartRegistry.hasParts(host.getType())) {
			return false;
		}
		ShieldState shield = ShieldRuntime.store().get(host.getUUID()).orElse(null);
		if (shield == null) {
			return false;
		}
		DamageSource source = arrow.damageSources().arrow(arrow, arrow.getOwner());
		float damage = arrowDamage(arrow);
		if (shield instanceof ImmunityShieldState immunity) {
			Map<ResourceLocation, Integer> profile = part == null ? null
					: HitzoneApi.getProfile(host, part.getPartId()).channels();
			DamagePacket packet = VanillaDamageAdapter.fromVanillaSource(source, damage, profile);
			if (ShieldResolver.passesThroughShield(packet) || !immunity.spec().filter().matches(packet)) {
				return false;
			}
			HitReceipt receipt = part == null
					? DamageResolver.resolve(level, packet, host, null, -1)
					: DamageResolver.resolve(level, packet, host, part, part.getBoxIndex());
			if (receipt.outcome() == ResolutionOutcome.SETTLED || receipt.outcome() == ResolutionOutcome.INVALIDATED) {
				if (receipt.projectileDeflected() && receipt.projectileDisposition() != null) {
					disposeArrow(arrow, receipt.projectileDisposition());
				} else {
					arrow.discard();
				}
			} else {
				arrow.discard();
			}
			return true;
		}
		if (shield instanceof DurabilityShieldState durability) {
			Vec3 start = new Vec3(arrow.xo, arrow.yo, arrow.zo);
			Vec3 end = arrow.position();
			int boxIndex = VanillaDamageAdapter.findShieldBoxHit(host, durability, start, end);
			if (boxIndex < 0) {
				return false;
			}
			DamagePacket packet = VanillaDamageAdapter.fromVanillaSource(source, damage, durability.spec().hitzones());
			DamageResolver.resolveShieldHit(level, packet, host, durability.spec().sourceId(), boxIndex);
			arrow.discard();
			return true;
		}
		return false;
	}

	// 计算原版箭矢本次命中基础伤害（与 AbstractArrow.onHitEntity…
	public static float arrowDamage(AbstractArrow arrow) {
		float speed = (float) arrow.getDeltaMovement().length();
		int damage = Mth.ceil(Mth.clamp((double) speed * arrow.getBaseDamage(), 0.0D, 2.147483647E9D));
		if (arrow.isCritArrow()) {
			long bonus = arrow.level().getRandom().nextInt(damage / 2 + 2);
			damage = (int) Math.min((long) damage + bonus, 2147483647L);
		}
		return damage;
	}

	private static void disposeArrow(AbstractArrow arrow, ProjectileDisposition disposition) {
		if (disposition == ProjectileDisposition.DROP) {
			if (arrow.pickup == AbstractArrow.Pickup.ALLOWED) {
				arrow.spawnAtLocation(((AbstractArrowAccessor) arrow).somatics$getPickupItem(), 0.1F);
			}
			arrow.discard();
			return;
		}
		arrow.discard();
	}

	private static double segmentBoxDistance(AABB box, Vec3 start, Vec3 end) {
		if (box.contains(start)) {
			return 0.0D;
		}
		return box.clip(start, end).map((hit) -> {
			return start.distanceToSqr(hit);
		}).orElse(-1.0D);
	}
}