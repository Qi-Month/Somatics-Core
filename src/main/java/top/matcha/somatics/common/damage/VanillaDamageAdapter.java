package top.matcha.somatics.common.damage;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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

/**
 * 原版（非 MotionValue）受击适配器：把 DamageSource 转换为统一管线伤害包并接管部分宿主受伤入口.
 *
 * <p>2026-12-28 裁定 P5-2 A / P5-3 A / P5-4 / P5-8：原版来源按 DamageType 标签与部位/护盾肉质键映射,
 * 无匹配时回退第 9 个内置通道 {@code somatics_core:generic_physical}; 只有攻击类来源进入本库管线
 * （有伤害实体, 或 DamageType 带 is_projectile / is_explosion 标签）, 环境/持续伤害保留原版路径;
 * 没有注册部位的 LivingEntity 不受影响.</p>
 */
public final class VanillaDamageAdapter {

    private static final Set<ResourceLocation> PROJECTILE_ATTACK_TRAITS = new LinkedHashSet<>();
    private static final ResourceLocation VANILLA_IS_PROJECTILE = DamageTypeTags.IS_PROJECTILE.location();
    private static final ResourceLocation VANILLA_IS_EXPLOSION = DamageTypeTags.IS_EXPLOSION.location();

    private VanillaDamageAdapter() {
    }

    /**
     * 原版来源映射结果：通道 id 与肉质键.
     *
     * @param channelId     通道 id
     * @param damageTypeTag 在肉质表中查找的键
     */
    public record DamageMapping(ResourceLocation channelId, ResourceLocation damageTypeTag) {
    }

    /**
     * 注册原版投射物应携带的攻击特性 id（由 MotionValue 统一约定, 本库不硬编码具体值）.
     *
     * @param traitId 攻击特性 id
     */
    public static void addProjectileAttackTrait(ResourceLocation traitId) {
        Objects.requireNonNull(traitId, "traitId");
        synchronized (PROJECTILE_ATTACK_TRAITS) {
            PROJECTILE_ATTACK_TRAITS.add(traitId);
        }
    }

    /**
     * 清空已登记的原版投射物攻击特性.
     */
    public static void clearProjectileAttackTraits() {
        synchronized (PROJECTILE_ATTACK_TRAITS) {
            PROJECTILE_ATTACK_TRAITS.clear();
        }
    }

    /**
     * 返回当前原版投射物携带的攻击特性不可变快照.
     *
     * @return 攻击特性集合
     */
    public static Set<ResourceLocation> projectileAttackTraits() {
        synchronized (PROJECTILE_ATTACK_TRAITS) {
            return Collections.unmodifiableSet(new LinkedHashSet<>(PROJECTILE_ATTACK_TRAITS));
        }
    }

    /**
     * 纯映射规则：优先在有效肉质表（或护盾肉质表）的键中按插入顺序寻找与来源标签一致的首个键;
     * 命中键已注册为通道时使用该通道, 否则使用通用物理通道并保留该肉质键; 没有肉质命中时再尝试直接匹配已注册通道标签,
     * 最后回退 {@code somatics_core:generic_physical}.
     *
     * @param sourceTags     来源 DamageType 的标签 id 集合
     * @param hitzoneProfile 肉质表（按插入顺序的键）, 无部位/无护盾时为 null
     * @return 通道与肉质键映射
     */
    public static DamageMapping selectMapping(Set<ResourceLocation> sourceTags,
                                              @Nullable Map<ResourceLocation, Integer> hitzoneProfile) {
        Objects.requireNonNull(sourceTags, "sourceTags");
        if (hitzoneProfile != null) {
            for (ResourceLocation key : hitzoneProfile.keySet()) {
                if (sourceTags.contains(key)) {
                    if (DamageChannelRegistry.isRegistered(key)) {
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

    /**
     * 纯规则：是否为应进入本库管线的攻击类原版来源.
     *
     * @param sourceTags 来源标签 id 集合
     * @param hasEntity  是否存在直接实体或来源实体
     * @return 攻击类来源返回 true
     */
    public static boolean isAttackLike(Set<ResourceLocation> sourceTags, boolean hasEntity) {
        Objects.requireNonNull(sourceTags, "sourceTags");
        if (hasEntity) {
            return true;
        }
        return sourceTags.contains(VANILLA_IS_PROJECTILE) || sourceTags.contains(VANILLA_IS_EXPLOSION);
    }

    /**
     * 纯规则：原版来源的 AttackForm 分类.
     *
     * @param sourceTags         来源标签 id 集合
     * @param directIsProjectile 直接实体是否属于 Projectile
     * @param attackerIsLiving   攻击者或直接实体是否为 LivingEntity
     * @return 攻击形态
     */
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

    /**
     * 把原版 DamageSource 与伤害量转换为单通道伤害包, 使用命中部位的当前有效肉质表做映射.
     *
     * @param source  原版伤害源
     * @param amount  原始伤害量
     * @param target  受击宿主
     * @param hitPart 命中的部位；无部位命中原版宿主时为 null
     * @return 伤害包（dedupeKey 为原 DamageSource 实例）
     */
    public static DamagePacket fromVanillaSource(DamageSource source, float amount, LivingEntity target,
                                                 @Nullable BodyPartEntity hitPart) {
        Objects.requireNonNull(target, "target");
        Map<ResourceLocation, Integer> profile = null;
        if (hitPart != null) {
            profile = HitzoneApi.getProfile(target, hitPart.getPartId()).channels();
        }
        return fromVanillaSource(source, amount, profile);
    }

    /**
     * 把原版 DamageSource 与伤害量转换为单通道伤害包.
     *
     * @param source         原版伤害源
     * @param amount         原始伤害量
     * @param hitzoneProfile 用于映射的肉质表（可为 null）
     * @return 伤害包（dedupeKey 为原 DamageSource 实例）
     */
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

    /**
     * 按 P5-4 返回原版 hurt 入口的 boolean 语义：SETTLED/INVALIDATED 为 true, 其余为 false.
     *
     * @param receipt 管线回执
     * @return 原版 hurt 返回值
     */
    public static boolean isHurtHandled(HitReceipt receipt) {
        Objects.requireNonNull(receipt, "receipt");
        return receipt.outcome() == ResolutionOutcome.SETTLED || receipt.outcome() == ResolutionOutcome.INVALIDATED;
    }

    /**
     * 接管对有注册部位宿主的原版 {@code LivingEntity.hurt} 攻击类来源.
     *
     * @param target 受击实体
     * @param source 原版伤害源
     * @param amount 原始伤害量
     * @return 需要接管时返回应返回给原版调用方的 boolean；不接管返回空
     */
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

    /**
     * 在源位置到目标点的线段上寻找耐久护盾碰撞箱的最早交点, 返回碰撞箱下标; 未命中返回 -1.
     *
     * @param target     护盾宿主
     * @param durability 当前耐久护盾状态
     * @param start      线段起点
     * @param end        线段终点
     * @return 碰撞箱下标或 -1
     */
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

    /**
     * 选择离来源位置最近的可用部位碰撞箱；距离相同保持注册/扫描顺序.
     *
     * @param attachment 宿主部位附挂
     * @param origin     攻击来源位置
     * @return 最近可命中部位；没有可用部位返回 null
     */
    @Nullable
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

    /**
     * 取原版伤害源的位置：优先 sourcePosition, 否则来源实体/直接实体位置.
     *
     * @param source 原版伤害源
     * @return 位置或 null
     */
    @Nullable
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
        source.typeHolder().tags().forEach(tag -> tags.add(tag.location()));
        return tags;
    }
}