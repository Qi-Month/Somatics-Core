package top.matcha.somatics.api.damage;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.parts.HitzoneApi;
import top.matcha.somatics.api.parts.HitzoneProfile;
import top.matcha.somatics.api.parts.PartQueryApi;
import top.matcha.somatics.api.parts.PartSnapshot;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.api.stagger.StaggerCalculator;
import top.matcha.somatics.api.stagger.StaggerResolution;
import top.matcha.somatics.api.stagger.StaggerState;
import top.matcha.somatics.common.attributes.SomaticsAttributes;
import top.matcha.somatics.common.damage.DamagePipelineRuntime;
import top.matcha.somatics.common.modifier.ModifierRuntime;
import top.matcha.somatics.common.parts.BodyPartEntity;
import top.matcha.somatics.common.shield.ShieldRuntime;
import top.matcha.somatics.common.stagger.StaggerRuntime;

/**
 * 受击结算统一入口：纯 Java 管线入口 + 运行期（Forge 实体/世界）适配入口.
 *
 * <p>纯 Java 入口只做计算与回执, 不修改任何外部状态. 运行期入口读取实体属性/修正器/部位/护盾账本并组装快照；
 * 本体/部位命中在非预览结算时由管线 DURABILITY_HEALTH 阶段提交阶段耐久、破坏事件与内层生命扣除；
 * 运行期耐久护盾命中在管线内先提交护盾账本耐久再发布 ShieldHitEvent/ShieldBrokenEvent；preview 不提交. 冲击/积蓄/部位后处理仍由后续步骤接入.</p>
 */
public final class DamageResolver {

    private DamageResolver() {
    }

    /**
     * 纯 Java 结算（新建一次性去重表, 不发布事件, 不修改外部状态）.
     *
     * @param request 管线请求
     * @return 回执
     */
    public static HitReceipt resolve(DamagePipelineRequest request) {
        return resolve(request, 0L, new DamageDedupeTable(), DamageEventPublisher.NOOP);
    }

    /**
     * 纯 Java 结算（注入去重表, tick 与事件发布器）.
     *
     * @param request     管线请求
     * @param gameTime    当前 tick（同一去重表内不同 gameTime 自动清空）
     * @param dedupeTable 去重表
     * @param publisher   事件发布器
     * @return 回执
     */
    public static HitReceipt resolve(DamagePipelineRequest request, long gameTime, DamageDedupeTable dedupeTable,
                                     DamageEventPublisher publisher) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(dedupeTable, "dedupeTable");
        Objects.requireNonNull(publisher, "publisher");
        ResolutionContext context = new ResolutionContext(request, null, null, null);
        return DamageResolutionPipeline.run(context, gameTime, dedupeTable, publisher);
    }

    /**
     * 纯 Java 预览（不改状态, 不登记去重, 不发布事件）.
     *
     * @param request 管线请求
     * @return outcome=PREVIEW 的预测回执
     */
    public static HitReceipt preview(DamagePipelineRequest request) {
        Objects.requireNonNull(request, "request");
        return resolve(request.asPreview());
    }

    /**
     * 运行期结算本体（或本体部位）命中：读取实体快照并走管线, 不提交本体部位耐久/生命/世界状态.
     *
     * @param level    服务端世界
     * @param packet   伤害包
     * @param target   受击实体
     * @param hitPart  命中的部位实体；无部位命中为 null
     * @param boxIndex 部位碰撞箱下标；hitPart 为 null 时忽略并按 -1 处理
     * @return 回执
     */
    public static HitReceipt resolve(ServerLevel level, DamagePacket packet, LivingEntity target,
                                     @Nullable BodyPartEntity hitPart, int boxIndex) {
        return resolveBodyRuntime(level, packet, target, hitPart, boxIndex, false);
    }

    /**
     * 运行期预览本体命中：不登记去重, 不发布事件, 不提交任何状态.
     *
     * @param level    服务端世界
     * @param packet   伤害包
     * @param target   受击实体
     * @param hitPart  命中的部位实体；无部位命中为 null
     * @param boxIndex 部位碰撞箱下标
     * @return outcome=PREVIEW 的预测回执
     */
    public static HitReceipt preview(ServerLevel level, DamagePacket packet, LivingEntity target,
                                     @Nullable BodyPartEntity hitPart, int boxIndex) {
        return resolveBodyRuntime(level, packet, target, hitPart, boxIndex, true);
    }

    /**
     * 运行期结算显式耐久护盾命中（A5 推荐入口）：护盾受击值按护盾自身肉质与宿主减伤计算,
     * 返回统一回执, 并把护盾耐久变化提交到护盾账本；不触碰本体血量、本体部位、冲击或积蓄.
     *
     * @param level         服务端世界
     * @param packet        伤害包
     * @param target        护盾宿主实体
     * @param shieldSourceId 目标当前耐久护盾的来源 id
     * @param boxIndex      命中的护盾碰撞箱下标
     * @return 回执；目标无匹配耐久护盾时返回 TARGET_UNAVAILABLE 回执
     */
    public static HitReceipt resolveShieldHit(ServerLevel level, DamagePacket packet, LivingEntity target,
                                              ResourceLocation shieldSourceId, int boxIndex) {
        return resolveShieldRuntime(level, packet, target, shieldSourceId, boxIndex, false);
    }

    /**
     * 运行期预览显式耐久护盾命中：不提交护盾耐久, 不登记去重, 不发布事件.
     *
     * @param level          服务端世界
     * @param packet         伤害包
     * @param target         护盾宿主实体
     * @param shieldSourceId 目标当前耐久护盾的来源 id
     * @param boxIndex       命中的护盾碰撞箱下标
     * @return outcome=PREVIEW 的预测回执或 TARGET_UNAVAILABLE
     */
    public static HitReceipt previewShieldHit(ServerLevel level, DamagePacket packet, LivingEntity target,
                                              ResourceLocation shieldSourceId, int boxIndex) {
        return resolveShieldRuntime(level, packet, target, shieldSourceId, boxIndex, true);
    }

    /**
     * 非伤害直接冲击入口：不创建伤害、不经护盾与减伤阶段, 只走硬直计算、提交与通知.
     *
     * @param target   目标实体（服务端）
     * @param impact   冲击源参数
     * @param sourceId 来源 id
     * @return 回执；目标不可用返回 TARGET_UNAVAILABLE
     * @throws IllegalStateException 在客户端调用
     */
    public static HitReceipt applyImpact(LivingEntity target, ImpactSpec impact, ResourceLocation sourceId) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(impact, "impact");
        Objects.requireNonNull(sourceId, "sourceId");
        if (target.level().isClientSide()) {
            throw new IllegalStateException("applyImpact is server-authoritative and cannot run on the client");
        }
        if (target.isRemoved() || !target.isAlive()) {
            return unavailableReceipt();
        }
        List<ModifierEntry> statModifiers = ModifierRuntime.defenseStore().getModifiers(target.getUUID());
        StaggerResolution resolution = StaggerCalculator.calculate(impact, statModifiers);
        java.util.Optional<StaggerState> committed = StaggerRuntime.commit(target, sourceId, resolution);
        Set<ResourceLocation> flags = new java.util.LinkedHashSet<>();
        if (resolution.resisted()) {
            flags.add(DamageResultFlags.STAGGER_RESISTED);
        }
        if (resolution.knockbackOnly()) {
            flags.add(DamageResultFlags.KNOCKBACK_ONLY);
        }
        ImpactLevel receiptLevel = resolution.hardStagger() && committed.isPresent() ? resolution.level() : null;
        HitReceipt receipt = simpleReceipt(ResolutionOutcome.SETTLED, false, receiptLevel, Map.of(), flags);
        if (receiptLevel != null) {
            MinecraftForge.EVENT_BUS.post(new DamageStaggerEvent(target, impact, resolution));
        }
        MinecraftForge.EVENT_BUS.post(new DamageResolvedEvent(target.getUUID(), receipt));
        return receipt;
    }

    /**
     * 非伤害积蓄施加入口（第 4 步占位）：只生成回执骨架, 不修改实体/状态, 不发布事件.
     * 第 8 步接入 ACCUMULATION 计数器子系统后改为走统一积蓄处理.
     *
     * @param target           目标实体
     * @param accumulationType 积蓄类型 id
     * @param amount           施加量, 有限且 >= 0
     * @param sourceId         来源 id
     * @return 回执；目标不可用返回 TARGET_UNAVAILABLE
     */
    public static HitReceipt applyAccumulation(LivingEntity target, ResourceLocation accumulationType, float amount,
                                               ResourceLocation sourceId) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(accumulationType, "accumulationType");
        Objects.requireNonNull(sourceId, "sourceId");
        if (!Float.isFinite(amount) || amount < 0.0F) {
            throw new IllegalArgumentException("Accumulation amount must be finite and >= 0, got " + amount);
        }
        if (target.isRemoved() || !target.isAlive()) {
            return unavailableReceipt();
        }
        Map<ResourceLocation, Float> accumulations = new LinkedHashMap<>();
        accumulations.put(accumulationType, amount);
        return simpleReceipt(ResolutionOutcome.SETTLED, false, null, accumulations, Set.of());
    }

    private static HitReceipt resolveBodyRuntime(ServerLevel level, DamagePacket packet, LivingEntity target,
                                                 @Nullable BodyPartEntity hitPart, int boxIndex, boolean preview) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(packet, "packet");
        Objects.requireNonNull(target, "target");
        if (target.isRemoved() || !target.isAlive()) {
            return unavailableReceipt();
        }
        if (hitPart != null && hitPart.getParent() != target) {
            throw new IllegalArgumentException("Body part does not belong to target " + target.getUUID());
        }
        int effectiveBoxIndex = hitPart == null ? -1 : boxIndex;
        DamageCalculationInput hostInput = buildTargetInput(target, hitPart, packet);
        ResourceLocation partId = hitPart == null ? null : hitPart.getPartId();
        Set<ResourceLocation> partTags = hitPart == null ? Set.of() : hitPart.getPartTags();
        int stageBefore = -1;
        boolean brokenBefore = false;
        boolean severedBefore = false;
        if (hitPart != null) {
            PartSnapshot snapshot = PartQueryApi.getState(target, partId).orElse(null);
            if (snapshot != null) {
                stageBefore = snapshot.stageIndex();
                brokenBefore = snapshot.broken();
                severedBefore = snapshot.severed();
            } else {
                stageBefore = hitPart.getStageIndex();
                brokenBefore = hitPart.isBroken();
                severedBefore = hitPart.isSevered();
            }
        }
        ShieldState shield = ShieldRuntime.store().get(target.getUUID()).orElse(null);
        DamagePipelineRequest request = new DamagePipelineRequest(packet, target.getUUID(), hostInput, partId,
                effectiveBoxIndex, partTags, stageBefore, brokenBefore, severedBefore, shield, false, preview);
        ResolutionContext context = new ResolutionContext(request, level, target, hitPart);
        return DamageResolutionPipeline.run(context, level.getGameTime(), DamagePipelineRuntime.dedupeTable(),
                preview ? DamageEventPublisher.NOOP : DamagePipelineRuntime.publisher());
    }

    private static HitReceipt resolveShieldRuntime(ServerLevel level, DamagePacket packet, LivingEntity target,
                                                   ResourceLocation shieldSourceId, int boxIndex, boolean preview) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(packet, "packet");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(shieldSourceId, "shieldSourceId");
        if (target.isRemoved() || !target.isAlive()) {
            return unavailableReceipt();
        }
        Optional<ShieldState> current = ShieldRuntime.store().get(target.getUUID());
        if (current.isEmpty() || !(current.get() instanceof DurabilityShieldState)) {
            return unavailableReceipt();
        }
        DurabilityShieldState shield = (DurabilityShieldState) current.get();
        if (!shield.spec().sourceId().equals(shieldSourceId)) {
            return unavailableReceipt();
        }
        if (boxIndex < 0 || boxIndex >= shield.spec().boxCount()) {
            throw new IllegalArgumentException("Shield boxIndex " + boxIndex + " out of range 0.."
                    + (shield.spec().boxCount() - 1));
        }
        DamageCalculationInput hostInput = buildTargetInput(target, null, packet);
        DamagePipelineRequest request = DamagePipelineRequest.shieldHit(packet, target.getUUID(), hostInput, shield,
                boxIndex);
        if (preview) {
            request = request.asPreview();
        }
        ResolutionContext context = new ResolutionContext(request, level, target, null);
        return DamageResolutionPipeline.run(context, level.getGameTime(),
                DamagePipelineRuntime.dedupeTable(),
                preview ? DamageEventPublisher.NOOP : DamagePipelineRuntime.publisher());
    }

    private static DamageCalculationInput buildTargetInput(LivingEntity target, @Nullable BodyPartEntity hitPart,
                                                           DamagePacket packet) {
        Map<ResourceLocation, Double> baseStats = new LinkedHashMap<>();
        baseStats.put(ModifierKeys.DEFENSE, attributeValue(target, SomaticsAttributes.DEFENSE));
        for (DamageChannelEntry entry : packet.channels()) {
            ResourceLocation elementId = entry.effectiveElementId();
            if (elementId == null || baseStats.containsKey(elementId)) {
                continue;
            }
            RegistryObject<Attribute> resistance = SomaticsAttributes.resistanceAttribute(elementId);
            baseStats.put(elementId, resistance == null ? 0.0D : attributeValue(target, resistance));
        }
        Map<ResourceLocation, Integer> hitzones = new LinkedHashMap<>();
        if (hitPart != null) {
            HitzoneProfile profile = HitzoneApi.getProfile(target, hitPart.getPartId());
            for (DamageChannelEntry entry : packet.channels()) {
                hitzones.put(entry.channelId(), profile.get(entry.damageTypeTag()));
            }
        }
        List<ModifierEntry> statModifiers = ModifierRuntime.defenseStore().getModifiers(target.getUUID());
        List<ModifierEntry> damageTakenModifiers = ModifierRuntime.damageTakenStore().getModifiers(target.getUUID());
        return new DamageCalculationInput(target.getMaxHealth(), baseStats, statModifiers, hitzones,
                damageTakenModifiers);
    }

    private static double attributeValue(LivingEntity target, RegistryObject<Attribute> attribute) {
        if (!attribute.isPresent()) {
            return 0.0D;
        }
        AttributeInstance instance = target.getAttribute(attribute.get());
        return instance == null ? 0.0D : instance.getValue();
    }

    private static HitReceipt unavailableReceipt() {
        return ResolutionContext.zeroReceipt(ResolutionOutcome.TARGET_UNAVAILABLE, true, false, null,
                DamageResultFlags.TARGET_UNAVAILABLE);
    }

    private static HitReceipt simpleReceipt(ResolutionOutcome outcome, boolean invalidated,
                                            @Nullable ImpactLevel staggerLevel,
                                            Map<ResourceLocation, Float> accumulations, Set<ResourceLocation> flags) {
        return new HitReceipt(outcome, 0.0F, 0.0F, invalidated, null, -1, Set.of(), -1, -1, false, false, false,
                staggerLevel, Map.of(), null, null, false, false, null, false, 0.0D, 0.0D, 0.0D, false,
                accumulations, Set.of(), flags);
    }
}