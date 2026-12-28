package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.modifier.DefenseMath;
import top.matcha.somatics.api.modifier.ModifierChain;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.shield.DurabilityShieldSpec;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ProjectileDisposition;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.api.shield.ShieldType;
import top.matcha.somatics.api.stagger.StaggerResolution;
import top.matcha.somatics.common.parts.BodyPartEntity;

/**
 * 单次受击结算的工作上下文：由 {@link DamageResolver} 创建, 随管线阶段推进并供
 * {@link ResolutionHandler} 与各 Damage*Event 读取/受控改写.
 *
 * <p>纯 Java 自检中 {@link #level()}, {@link #target()} 与 {@link #hitPart()} 可以为 null,
 * 所有计算只依赖 {@link DamagePipelineRequest} 中的快照数据. 运行期适配器提供真实实体/世界引用.</p>
 */
public final class ResolutionContext {

    private final DamagePipelineRequest request;
    private final @Nullable ServerLevel level;
    private final @Nullable LivingEntity target;
    private final @Nullable BodyPartEntity hitPart;
    private final List<ResolutionChannel> channels;
    private final Map<ResourceLocation, Integer> hitzonePercents;
    private final double effectiveDefense;
    private final double physicalDefenseMultiplier;
    private final Map<ResourceLocation, Double> effectiveResistanceByElement;
    private final Map<ResourceLocation, Double> resistanceMultiplierByElement;
    private final double maxHealth;
    private final @Nullable ResourceLocation partId;
    private final int boxIndex;
    private final Set<ResourceLocation> partTags;

    private DamageEventPublisher publisher = DamageEventPublisher.NOOP;
    ResolutionStage currentStage = ResolutionStage.RECEIVE;
    boolean calculatingWindow;
    boolean calculatedWindow;
    boolean cancelAllowed;
    boolean cancelled;
    String cancelReason = "";
    boolean invalidated;
    boolean shieldInvalidated;
    boolean projectileDeflected;
    @Nullable ProjectileDisposition projectileDisposition;
    @Nullable ResourceLocation shieldSourceId;
    @Nullable ShieldType shieldType;
    boolean shieldHit;
    double shieldDurabilityDamage;
    double shieldOverkill;
    double shieldRemainingDurability;
    boolean shieldBroken;
    boolean shieldBypassedNoTarget;
    boolean deflected;
    @Nullable ImpactLevel staggerLevel;
    @Nullable StaggerResolution pendingStagger;
    final Map<ResourceLocation, Float> accumulations = new LinkedHashMap<>();
    final Set<ResourceLocation> triggeredStates = new LinkedHashSet<>();
    final Set<ResourceLocation> flags = new LinkedHashSet<>();
    int totalFinalDamage;
    float totalHealthDamage;
    int stageBefore;
    int stageAfter;
    boolean broken;
    boolean severed;

    ResolutionContext(DamagePipelineRequest request, @Nullable ServerLevel level, @Nullable LivingEntity target,
                      @Nullable BodyPartEntity hitPart) {
        this.request = Objects.requireNonNull(request, "request");
        this.level = level;
        this.target = target;
        this.hitPart = hitPart;
        this.channels = new ArrayList<>(request.packet().channels().size());
        for (DamageChannelEntry entry : request.packet().channels()) {
            DamageChannelDefinition definition = DamageChannelRegistry.get(entry.channelId())
                    .orElseThrow(() -> {
                        return new IllegalArgumentException("Unregistered damage channel: " + entry.channelId());
                    });
            this.channels.add(new ResolutionChannel(this, entry, definition));
        }
        this.hitzonePercents = buildEffectiveHitzoneMap(request);
        this.maxHealth = request.targetInput().maxHealth();
        List<ModifierEntry> statModifiers = request.targetInput().statModifiers();
        double baseDefense = request.targetInput().baseStatValues().getOrDefault(ModifierKeys.DEFENSE, 0.0D);
        this.effectiveDefense = DefenseMath.clampDefense(
                ModifierChain.applyForKey(baseDefense, statModifiers, ModifierKeys.DEFENSE));
        this.physicalDefenseMultiplier = DefenseMath.defenseMultiplier(this.effectiveDefense);
        Map<ResourceLocation, Double> effectiveResistance = new LinkedHashMap<>();
        Map<ResourceLocation, Double> resistanceMultiplier = new LinkedHashMap<>();
        for (ResolutionChannel channel : channels) {
            if (channel.kind() != DamageChannelKind.ELEMENTAL) {
                continue;
            }
            ResourceLocation elementId = channel.elementId();
            if (elementId == null || effectiveResistance.containsKey(elementId)) {
                continue;
            }
            double base = request.targetInput().baseStatValues().getOrDefault(elementId, 0.0D);
            double clamped = DefenseMath.clampResistance(ModifierChain.applyForKey(base, statModifiers, elementId));
            effectiveResistance.put(elementId, clamped);
            resistanceMultiplier.put(elementId, DefenseMath.resistanceMultiplier(clamped));
        }
        this.effectiveResistanceByElement = effectiveResistance.isEmpty()
                ? Map.of() : Collections.unmodifiableMap(effectiveResistance);
        this.resistanceMultiplierByElement = resistanceMultiplier.isEmpty()
                ? Map.of() : Collections.unmodifiableMap(resistanceMultiplier);
        this.partId = request.hitPartId();
        this.boxIndex = request.boxIndex();
        this.partTags = request.partTags();
        this.stageBefore = request.partStageBefore();
        this.stageAfter = request.partStageBefore();
        this.broken = false;
        this.severed = request.partSeveredBefore();
    }

    private static Map<ResourceLocation, Integer> buildEffectiveHitzoneMap(DamagePipelineRequest request) {
        Map<ResourceLocation, Integer> map = new LinkedHashMap<>();
        if (request.shieldTarget()) {
            DurabilityShieldSpec spec = ((DurabilityShieldState) request.shield()).spec();
            for (DamageChannelEntry entry : request.packet().channels()) {
                map.put(entry.channelId(), spec.hitzoneFor(entry.damageTypeTag()));
            }
        } else {
            map.putAll(request.targetInput().hitzonePercents());
        }
        return Collections.unmodifiableMap(map);
    }

    void setPublisher(DamageEventPublisher publisher) {
        this.publisher = Objects.requireNonNull(publisher, "publisher");
    }

    void postEvent(Event event) {
        if (!request.preview()) {
            publisher.post(event);
        }
    }

    public @Nullable ServerLevel level() {
        return level;
    }

    public @Nullable LivingEntity target() {
        return target;
    }

    public @Nullable BodyPartEntity hitPart() {
        return hitPart;
    }

    public DamagePipelineRequest request() {
        return request;
    }

    public DamagePacket originalPacket() {
        return request.packet();
    }

    public UUID targetId() {
        return request.targetId();
    }

    public boolean isPreview() {
        return request.preview();
    }

    public boolean isShieldTarget() {
        return request.shieldTarget();
    }

    public @Nullable ShieldState shieldState() {
        return request.shield();
    }

    public @Nullable DurabilityShieldState durabilityShieldState() {
        return request.shield() instanceof DurabilityShieldState ? (DurabilityShieldState) request.shield() : null;
    }

    public @Nullable ResourceLocation partId() {
        return partId;
    }

    public int boxIndex() {
        return boxIndex;
    }

    public Set<ResourceLocation> partTags() {
        return partTags;
    }

    public double maxHealth() {
        return maxHealth;
    }

    /**
     * 当前阶段（只读）.
     */
    public ResolutionStage currentStage() {
        return currentStage;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public String cancelReason() {
        return cancelReason;
    }

    public boolean isInvalidated() {
        return invalidated;
    }

    public boolean isDeflected() {
        return deflected;
    }

    public @Nullable ImpactLevel staggerLevel() {
        return staggerLevel;
    }

    /**
     * 当前待提交或已计算的硬直结果（STAGGER 阶段与之后可读）.
     *
     * @return 硬直计算结果；无有效冲击、被处理器清除或目标已死亡时为 null
     */
    public @Nullable StaggerResolution staggerResolution() {
        return pendingStagger;
    }

    public int totalFinalDamage() {
        return totalFinalDamage;
    }

    public float totalHealthDamage() {
        return totalHealthDamage;
    }

    public double effectiveDefense() {
        return effectiveDefense;
    }

    /**
     * 本次命中预计算的物理防御倍率（同一 hit 的斩/打/弹物理通道共用）.
     *
     * @return {@code 100 / (100 + D)}
     */
    double physicalDefenseMultiplier() {
        return physicalDefenseMultiplier;
    }

    /**
     * 本次命中预计算的属性耐性倍率（仅对本次伤害包内出现过的元素有效）.
     *
     * @param elementId 元素 id
     * @return 耐性倍率；未知元素返回 1.0
     */
    double resistanceMultiplier(ResourceLocation elementId) {
        return resistanceMultiplierByElement.getOrDefault(elementId, 1.0D);
    }

    public double effectiveResistance(ResourceLocation elementId) {
        Objects.requireNonNull(elementId, "elementId");
        Double cached = effectiveResistanceByElement.get(elementId);
        if (cached != null) {
            return cached;
        }
        double base = request.targetInput().baseStatValues().getOrDefault(elementId, 0.0D);
        return DefenseMath.clampResistance(
                ModifierChain.applyForKey(base, request.targetInput().statModifiers(), elementId));
    }

    public int effectiveHitzone(ResourceLocation channelId) {
        Objects.requireNonNull(channelId, "channelId");
        return hitzonePercents.getOrDefault(channelId, 100);
    }

    /**
     * 分通道工作状态的只读列表视图（保持输入顺序；通道对象的受控写方法仍可用）.
     */
    public List<ResolutionChannel> channels() {
        return Collections.unmodifiableList(channels);
    }

    public ResolutionChannel channel(ResourceLocation channelId) {
        Objects.requireNonNull(channelId, "channelId");
        for (ResolutionChannel channel : channels) {
            if (channel.channelId().equals(channelId)) {
                return channel;
            }
        }
        throw new IllegalArgumentException("Unknown damage channel in context: " + channelId);
    }

    public Optional<ResolutionChannel> findChannel(ResourceLocation channelId) {
        Objects.requireNonNull(channelId, "channelId");
        for (ResolutionChannel channel : channels) {
            if (channel.channelId().equals(channelId)) {
                return Optional.of(channel);
            }
        }
        return Optional.empty();
    }

    List<ResolutionChannel> channelList() {
        return channels;
    }

    /**
     * 取消本次结算（仅 RECEIVE 与 DamageCalculatingEvent / DamageCalculatedEvent 窗口允许）.
     *
     * @param reason 取消原因描述
     */
    public void cancel(String reason) {
        if (!cancelAllowed) {
            throw new UnsupportedOperationException("This stage/event window does not allow cancellation");
        }
        this.cancelled = true;
        this.cancelReason = reason == null ? "" : reason;
    }

    /**
     * 标记本次命中发生弹刀（仅 DEFLECTION 阶段处理器可调用）.
     */
    public void markDeflected() {
        if (currentStage != ResolutionStage.DEFLECTION) {
            throw new UnsupportedOperationException("markDeflected is only allowed in DEFLECTION stage");
        }
        this.deflected = true;
    }

    /**
     * 设置本次硬直等级（仅 STAGGER 阶段处理器可调用；传 null 表示取消本次硬直与击退）.
     *
     * @param level 硬直等级或 null
     */
    public void setStaggerLevel(@Nullable ImpactLevel level) {
        ensureStaggerStage();
        if (level == null) {
            this.pendingStagger = null;
            this.staggerLevel = null;
            return;
        }
        if (pendingStagger != null) {
            this.pendingStagger = pendingStagger.withLevel(level);
            this.staggerLevel = pendingStagger.hardStagger() ? level : null;
            return;
        }
        this.staggerLevel = level;
    }

    /**
     * 改写本次硬直的最终时长（仅 STAGGER 阶段且存在待提交结果时可用）.
     *
     * @param finalTicks 最终硬直 tick 数, >= 0；0 表示只保留当前击退向量
     */
    public void setStaggerTicks(int finalTicks) {
        ensureStaggerStage();
        if (pendingStagger == null) {
            throw new IllegalStateException("No pending stagger resolution to modify");
        }
        pendingStagger = pendingStagger.withFinalTicks(finalTicks);
        this.staggerLevel = pendingStagger.hardStagger() ? pendingStagger.level() : null;
    }

    /**
     * 改写本次硬直的击退向量（仅 STAGGER 阶段且存在待提交结果时可用）.
     *
     * @param knockback 新的击退冲量, 坐标必须有限
     */
    public void setStaggerKnockback(Vec3 knockback) {
        ensureStaggerStage();
        if (pendingStagger == null) {
            throw new IllegalStateException("No pending stagger resolution to modify");
        }
        Objects.requireNonNull(knockback, "knockback");
        if (!Double.isFinite(knockback.x) || !Double.isFinite(knockback.y) || !Double.isFinite(knockback.z)) {
            throw new IllegalArgumentException("knockback must be finite: " + knockback);
        }
        pendingStagger = pendingStagger.withKnockback(knockback);
        this.staggerLevel = pendingStagger.hardStagger() ? pendingStagger.level() : null;
    }

    private void ensureStaggerStage() {
        if (currentStage != ResolutionStage.STAGGER) {
            throw new UnsupportedOperationException("Stagger fields are only mutable in STAGGER stage");
        }
    }

    /**
     * 改写某通道最终整数（仅 DamageCalculatedEvent 窗口允许）.
     *
     * @param channelId   通道 id
     * @param finalDamage 新的最终整数, >= 0
     */
    public void setFinalDamage(ResourceLocation channelId, int finalDamage) {
        ensureCalculatedWindow();
        channel(channelId).setFinalDamageFromEvent(finalDamage);
    }

    void ensureRawMutable() {
        if (cancelled) {
            throw new UnsupportedOperationException("Context is cancelled");
        }
        if (calculatingWindow || currentStage.ordinal() < ResolutionStage.HITZONE.ordinal()) {
            return;
        }
        throw new UnsupportedOperationException("rawDamage can only be rewritten before HITZONE (DamageCalculatingEvent)");
    }

    void ensureFlagsMutable() {
        if (cancelled) {
            throw new UnsupportedOperationException("Context is cancelled");
        }
        if (calculatingWindow || (currentStage.ordinal() >= ResolutionStage.HITZONE.ordinal()
                && currentStage.ordinal() <= ResolutionStage.SHIELD.ordinal())) {
            return;
        }
        throw new UnsupportedOperationException("Channel flags can only be changed before or during HITZONE..SHIELD");
    }

    void ensureCurrentMutable() {
        if (cancelled || invalidated) {
            throw new UnsupportedOperationException("Context is cancelled or invalidated");
        }
        if (currentStage.ordinal() >= ResolutionStage.HITZONE.ordinal()
                && currentStage.ordinal() <= ResolutionStage.FINAL_DAMAGE.ordinal()) {
            return;
        }
        throw new UnsupportedOperationException("currentDamage can only be changed during HITZONE..FINAL_DAMAGE");
    }

    void ensureCalculatedWindow() {
        if (!calculatedWindow) {
            throw new UnsupportedOperationException("finalDamage can only be rewritten inside DamageCalculatedEvent");
        }
    }

    int sumFinalDamage() {
        long sum = 0L;
        for (ResolutionChannel channel : channels) {
            sum += channel.finalDamage();
        }
        return sum >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    HitReceipt buildReceipt(ResolutionOutcome outcome) {
        Map<ResourceLocation, ChannelReceipt> channelReceipts = new LinkedHashMap<>();
        for (ResolutionChannel channel : channels) {
            channelReceipts.put(channel.channelId(), channel.toReceipt());
        }
        return new HitReceipt(outcome, totalFinalDamage, totalHealthDamage, invalidated, partId, boxIndex, partTags,
                stageBefore, stageAfter, broken, severed, deflected, staggerLevel, channelReceipts,
                shieldSourceId, shieldType, shieldInvalidated, projectileDeflected, projectileDisposition,
                shieldHit, shieldDurabilityDamage, shieldOverkill, shieldRemainingDurability, shieldBroken,
                accumulations, triggeredStates, flags);
    }

    static HitReceipt zeroReceipt(ResolutionOutcome outcome, boolean invalidated, boolean deflected,
                                  @Nullable ProjectileDisposition projectileDisposition, ResourceLocation flag) {
        return new HitReceipt(outcome, 0.0F, 0.0F, invalidated, null, -1, Set.of(), -1, -1, false, false,
                deflected, null, Map.of(), null, null, false, deflected, projectileDisposition, false,
                0.0D, 0.0D, 0.0D, false, Map.of(), Set.of(), Set.of(flag));
    }
}