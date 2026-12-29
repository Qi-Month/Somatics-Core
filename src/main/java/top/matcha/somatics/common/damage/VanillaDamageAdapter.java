package top.matcha.somatics.common.damage;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.AttackForm;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.api.damage.DamagePacket;
import top.matcha.somatics.api.damage.DamageResolver;
import top.matcha.somatics.api.damage.HitReceipt;
import top.matcha.somatics.api.damage.ResolutionOutcome;
import top.matcha.somatics.api.parts.BodyPartRegistry;
import top.matcha.somatics.api.parts.HitzoneApi;
import top.matcha.somatics.api.shield.DamageShieldApi;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.common.parts.BodyPartEntity;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.common.parts.PartAttachments;
import top.matcha.somatics.common.shield.ShieldRuntime;

public class VanillaDamageAdapter {

	private static final Set<ResourceLocation> PROJECTILE_ATTACK_TRAITS = new LinkedHashSet<>();
	private static final ResourceLocation VANILLA_IS_PROJECTILE = DamageTypeTags.IS_PROJECTILE.location();
	private static final ResourceLocation VANILLA_IS_EXPLOSION = DamageTypeTags.IS_EXPLOSION.location();

	private VanillaDamageAdapter() {
	}

	@Getter
	@Accessors(fluent = true)
	@EqualsAndHashCode
	@ToString
	public static class DamageMapping {
		private final ResourceLocation channelId;
		private final ResourceLocation damageTypeTag;

		public DamageMapping(ResourceLocation channelId, ResourceLocation damageTypeTag) {
			this.channelId = channelId;
			this.damageTypeTag = damageTypeTag;
		}
	}

	// 注册原版投射物应携带的攻击特性 id（由 MotionValue 统一约定, 本库不…
	public static void addProjectileAttackTrait(ResourceLocation traitId) {
		Objects.requireNonNull(traitId, "traitId");
		synchronized (PROJECTILE_ATTACK_TRAITS) {
			PROJECTILE_ATTACK_TRAITS.add(traitId);
		}
	}

	// 清空已登记的原版投射物攻击特性.
	public static void clearProjectileAttackTraits() {
		synchronized (PROJECTILE_ATTACK_TRAITS) {
			PROJECTILE_ATTACK_TRAITS.clear();
		}
	}

	// 返回当前原版投射物携带的攻击特性不可变快照.
	public static Set<ResourceLocation> projectileAttackTraits() {
		synchronized (PROJECTILE_ATTACK_TRAITS) {
			return Collections.unmodifiableSet(new LinkedHashSet<>(PROJECTILE_ATTACK_TRAITS));
		}
	}

	// 纯映射规则：优先在有效肉质表（或护盾肉质表）的键中按插入顺序寻找与来源标签一致的首个…
	public static DamageMapping selectMapping(Set<ResourceLocation> sourceTags,
											  @Nullable Map<ResourceLocation, Integer> hitzoneProfile) {
		Objects.requireNonNull(sourceTags, "sourceTags");
		if (hitzoneProfile != null) {
			for (ResourceLocation key : hitzoneProfile.keySet()) {
				if (sourceTags.contains(key)) {
					if (DamageChannelRegistry.isRegistered(key)) {
						// 原版来源映射结果：通道 id 与肉质键.
						return new DamageMapping(key, key);
					}
					return new DamageMapping(DamageChannelRegistry.GENERIC_PHYSICAL, key);
				}
			}
		}
		for (ResourceLocation tag : sourceTags) {
			if (DamageChannelRegistry.isRegistered(tag)) {
				return new DamageMapping(tag, tag);
			}
		}
		return new DamageMapping(DamageChannelRegistry.GENERIC_PHYSICAL,
				DamageChannelRegistry.GENERIC_PHYSICAL);
	}

	// 纯规则：是否为应进入本库管线的攻击类原版来源.
	public static boolean isAttackLike(Set<ResourceLocation> sourceTags, boolean hasEntity) {
		Objects.requireNonNull(sourceTags, "sourceTags");
		if (hasEntity) {
			return true;
		}
		return sourceTags.contains(VANILLA_IS_PROJECTILE) || sourceTags.contains(VANILLA_IS_EXPLOSION);
	}

	// 纯规则：原版来源的 AttackForm 分类.
	public static AttackForm classifyAttackForm(Set<ResourceLocation> sourceTags, boolean directIsProjectile,
												boolean attackerIsLiving) {
		Objects.requireNonNull(sourceTags, "sourceTags");
		if (sourceTags.contains(VANILLA_IS_EXPLOSION)) {
			return AttackForm.AREA;
		}
		if (directIsProjectile || sourceTags.contains(VANILLA_IS_PROJECTILE)) {
			return AttackForm.PROJECTILE;
		}
		if (attackerIsLiving) {
			return AttackForm.MELEE;
		}
		return AttackForm.OTHER;
	}

	// 把原版 DamageSource 与伤害量转换为单通道伤害包, 使用命中部位的当前有…
	public static DamagePacket fromVanillaSource(DamageSource source, float amount, LivingEntity target,
												 @Nullable BodyPartEntity hitPart) {
		Objects.requireNonNull(target, "target");
		Map<ResourceLocation, Integer> profile = null;
		if (hitPart != null) {
			profile = HitzoneApi.getProfile(target, hitPart.getPartId()).channels();
		}
		// 把原版 DamageSource 与伤害量转换为单通道伤害包.
		return fromVanillaSource(source, amount, profile);
	}

	// 把原版 DamageSource 与伤害量转换为单通道伤害包.
	public static DamagePacket fromVanillaSource(DamageSource source, float amount,
												 @Nullable Map<ResourceLocation, Integer> hitzoneProfile) {
		Objects.requireNonNull(source, "source");
		Set<ResourceLocation> tags = sourceTags(source);
		DamageMapping mapping = selectMapping(tags, hitzoneProfile);
		DamageChannelEntry entry = new DamageChannelEntry(mapping.channelId(), amount, mapping.damageTypeTag(),
				null, Set.of());
		AttackForm form = classifyAttackForm(tags, source.getDirectEntity() instanceof Projectile,
				source.getEntity() instanceof LivingEntity || source.getDirectEntity() instanceof LivingEntity);
		Set<ResourceLocation> traits = form == AttackForm.PROJECTILE ? projectileAttackTraits() : Set.of();
		return new DamagePacket(source.getDirectEntity(), source.getEntity(), List.of(entry), null, Map.of(),
				null, null, source, form, traits);
	}

	// 按 P5-4 返回原版 hurt 入口的 boolean 语义：SETTLED/IN…
	public static boolean isHurtHandled(HitReceipt receipt) {
		Objects.requireNonNull(receipt, "receipt");
		return receipt.outcome() == ResolutionOutcome.SETTLED || receipt.outcome() == ResolutionOutcome.INVALIDATED;
	}

	// 接管对有注册部位宿主的原版 LivingEntity.hurt 攻击类来源.
	public static Optional<Boolean> interceptLivingHurt(LivingEntity target, DamageSource source, float amount) {
		Objects.requireNonNull(target, "target");
		if (!(target.level() instanceof ServerLevel level) || target.level().isClientSide) {
			return Optional.empty();
		}
		if (source == null || SomaticsDamageTypes.isSettledDamage(source)) {
			return Optional.empty();
		}
		if (!BodyPartRegistry.hasParts(target.getType())) {
			return Optional.empty();
		}
		if (target.isRemoved() || !target.isAlive()) {
			return Optional.empty();
		}
		if (!Float.isFinite(amount) || amount <= 0.0F) {
			return Optional.empty();
		}
		Set<ResourceLocation> tags = sourceTags(source);
		boolean hasEntity = source.getEntity() != null || source.getDirectEntity() != null;
		if (!isAttackLike(tags, hasEntity)) {
			return Optional.empty();
		}
		Vec3 origin = sourcePosition(source);
		Optional<ShieldState> current = ShieldRuntime.store().get(target.getUUID());
		if (current.isPresent() && current.get() instanceof DurabilityShieldState durability && origin != null) {
			int boxIndex = findShieldBoxHit(target, durability, origin, target.getBoundingBox().getCenter());
			if (boxIndex >= 0) {
				DamagePacket packet = fromVanillaSource(source, amount, durability.spec().hitzones());
				HitReceipt receipt = DamageResolver.resolveShieldHit(level, packet, target,
						durability.spec().sourceId(), boxIndex);
				return Optional.of(isHurtHandled(receipt));
			}
		}
		BodyPartEntity hitPart = null;
		if (origin != null) {
			PartAttachment attachment = PartAttachments.getOrCreate(target);
			if (attachment != null) {
				hitPart = nearestPart(attachment, origin);
			}
		}
		DamagePacket packet = fromVanillaSource(source, amount, target, hitPart);
		HitReceipt receipt;
		if (hitPart == null) {
			receipt = DamageResolver.resolve(level, packet, target, null, -1);
		} else {
			receipt = DamageResolver.resolve(level, packet, target, hitPart, hitPart.getBoxIndex());
		}
		return Optional.of(isHurtHandled(receipt));
	}

	// 在源位置到目标点的线段上寻找耐久护盾碰撞箱的最早交点, 返回碰撞箱下标; 未命中返回…
	static int findShieldBoxHit(LivingEntity target, DurabilityShieldState durability, Vec3 start, Vec3 end) {
		Objects.requireNonNull(durability, "durability");
		List<AABB> boxes = DamageShieldApi.getHitboxes(target, 1.0F);
		int bestIndex = -1;
		double bestDistance = Double.MAX_VALUE;
		for (int index = 0; index < boxes.size(); index++) {
			AABB box = boxes.get(index);
			double distance;
			if (box.contains(start)) {
				distance = 0.0D;
			} else {
				Optional<Vec3> hit = box.clip(start, end);
				if (hit.isEmpty()) {
					continue;
				}
				distance = start.distanceToSqr(hit.get());
			}
			if (distance < bestDistance) {
				bestDistance = distance;
				bestIndex = index;
			}
		}
		return bestIndex;
	}

	@Nullable
	// 选择离来源位置最近的可用部位碰撞箱；距离相同保持注册/扫描顺序.
	static BodyPartEntity nearestPart(PartAttachment attachment, Vec3 origin) {
		BodyPartEntity best = null;
		double bestDistance = Double.MAX_VALUE;
		for (BodyPartEntity part : attachment.partList()) {
			if (!part.isPickable()) {
				continue;
			}
			double distance = part.getBoundingBox().distanceToSqr(origin);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = part;
			}
		}
		return best;
	}

	@Nullable
	// 取原版伤害源的位置：优先 sourcePosition, 否则来源实体/直接实体位置.
	static Vec3 sourcePosition(DamageSource source) {
		Vec3 position = source.getSourcePosition();
		if (position != null) {
			return position;
		}
		Entity entity = source.getEntity();
		if (entity == null) {
			entity = source.getDirectEntity();
		}
		return entity == null ? null : entity.position();
	}

	static Set<ResourceLocation> sourceTags(DamageSource source) {
		Set<ResourceLocation> tags = new LinkedHashSet<>();
		source.typeHolder().tags().forEach((tag) -> {
			tags.add(tag.location());
		});
		return tags;
	}
}