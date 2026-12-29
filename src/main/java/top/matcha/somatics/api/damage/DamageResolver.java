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
import top.matcha.somatics.common.counter.CombatCounterEngine;
import top.matcha.somatics.common.counter.CombatCounterRuntime;
import top.matcha.somatics.common.damage.DamagePipelineRuntime;
import top.matcha.somatics.common.modifier.ModifierRuntime;
import top.matcha.somatics.common.parts.BodyPartEntity;
import top.matcha.somatics.common.shield.ShieldRuntime;
import top.matcha.somatics.common.stagger.StaggerRuntime;

public class DamageResolver {

	private DamageResolver() {
	}

	// 纯 Java 结算（新建一次性去重表, 不发布事件, 不修改外部状态）.
	public static HitReceipt resolve(DamagePipelineRequest request) {
		// 纯 Java 结算（注入去重表, tick 与事件发布器）.
		return resolve(request, 0L, new DamageDedupeTable(), DamageEventPublisher.NOOP);
	}

	// 纯 Java 结算（注入去重表, tick 与事件发布器）.
	public static HitReceipt resolve(DamagePipelineRequest request, long gameTime, DamageDedupeTable dedupeTable,
									 DamageEventPublisher publisher) {
		Objects.requireNonNull(request, "request");
		Objects.requireNonNull(dedupeTable, "dedupeTable");
		Objects.requireNonNull(publisher, "publisher");
		ResolutionContext context = new ResolutionContext(request, null, null, null);
		return DamageResolutionPipeline.run(context, gameTime, dedupeTable, publisher);
	}

	// 纯 Java 预览（不改状态, 不登记去重, 不发布事件）.
	public static HitReceipt preview(DamagePipelineRequest request) {
		Objects.requireNonNull(request, "request");
		// 运行期结算本体（或本体部位）命中：读取实体快照并走管线, 不提交本体部位耐久/生命/…
		return resolve(request.asPreview());
	}

	// 运行期结算本体（或本体部位）命中：读取实体快照并走管线, 不提交本体部位耐久/生命/…
	public static HitReceipt resolve(ServerLevel level, DamagePacket packet, LivingEntity target,
									 @Nullable BodyPartEntity hitPart, int boxIndex) {
		return resolveBodyRuntime(level, packet, target, hitPart, boxIndex, false);
	}

	// 运行期预览本体命中：不登记去重, 不发布事件, 不提交任何状态.
	public static HitReceipt preview(ServerLevel level, DamagePacket packet, LivingEntity target,
									 @Nullable BodyPartEntity hitPart, int boxIndex) {
		return resolveBodyRuntime(level, packet, target, hitPart, boxIndex, true);
	}

	// 运行期结算显式耐久护盾命中（A5 推荐入口）：护盾受击值按护盾自身肉质与宿主减伤计算…
	public static HitReceipt resolveShieldHit(ServerLevel level, DamagePacket packet, LivingEntity target,
											  ResourceLocation shieldSourceId, int boxIndex) {
		return resolveShieldRuntime(level, packet, target, shieldSourceId, boxIndex, false);
	}

	// 运行期预览显式耐久护盾命中：不提交护盾耐久, 不登记去重, 不发布事件.
	public static HitReceipt previewShieldHit(ServerLevel level, DamagePacket packet, LivingEntity target,
											  ResourceLocation shieldSourceId, int boxIndex) {
		return resolveShieldRuntime(level, packet, target, shieldSourceId, boxIndex, true);
	}

	// 非伤害直接冲击入口：不创建伤害、不经护盾与减伤阶段, 只走硬直计算、提交与通知.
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

	// 非伤害积蓄施加：实体级计数器入口（仅服务端）.
	public static HitReceipt applyAccumulation(LivingEntity target, ResourceLocation accumulationType, float amount,
											   ResourceLocation sourceId) {
		return applyAccumulation(target, null, accumulationType, amount, sourceId);
	}

	// 非伤害积蓄施加：可指定部位级计数器（仅服务端）.
	public static HitReceipt applyAccumulation(LivingEntity target, @Nullable ResourceLocation partId,
											   ResourceLocation accumulationType, float amount, ResourceLocation sourceId) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(accumulationType, "accumulationType");
		Objects.requireNonNull(sourceId, "sourceId");
		if (target.level().isClientSide()) {
			throw new IllegalStateException("applyAccumulation is server-authoritative and cannot run on the client");
		}
		if (!Float.isFinite(amount) || amount < 0.0F) {
			throw new IllegalArgumentException("Accumulation amount must be finite and >= 0, got " + amount);
		}
		if (target.isRemoved() || !target.isAlive()) {
			return unavailableReceipt();
		}
		Optional<CombatCounterEngine.ApplyResult> applied = CombatCounterRuntime.applyDirect(target, partId, accumulationType, amount, sourceId);
		if (applied.isEmpty()) {
			HitReceipt ignored = simpleReceipt(ResolutionOutcome.SETTLED, false, null, Map.of(), Set.of(), Set.of());
			MinecraftForge.EVENT_BUS.post(new DamageResolvedEvent(target.getUUID(), ignored));
			return ignored;
		}
		CombatCounterEngine.ApplyResult result = applied.get();
		Map<ResourceLocation, Float> accumulations = new LinkedHashMap<>();
		accumulations.put(accumulationType, result.valueAfter());
		Set<ResourceLocation> triggered = new java.util.LinkedHashSet<>();
		if (result.triggeredAilment() != null) {
			triggered.add(result.triggeredAilment());
		}
		HitReceipt receipt = simpleReceipt(ResolutionOutcome.SETTLED, false, null, accumulations, triggered, Set.of());
		MinecraftForge.EVENT_BUS.post(new DamageResolvedEvent(target.getUUID(), receipt));
		return receipt;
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
											Map<ResourceLocation, Float> accumulations, Set<ResourceLocation> triggeredAilments, Set<ResourceLocation> flags) {
		return new HitReceipt(outcome, 0.0F, 0.0F, invalidated, null, -1, Set.of(), -1, -1, false, false, false,
				staggerLevel, Map.of(), null, null, false, false, null, false, 0.0D, 0.0D, 0.0D, false,
				accumulations, triggeredAilments, flags);
	}

	private static HitReceipt simpleReceipt(ResolutionOutcome outcome, boolean invalidated,
											@Nullable ImpactLevel staggerLevel,
											Map<ResourceLocation, Float> accumulations, Set<ResourceLocation> flags) {
		return simpleReceipt(outcome, invalidated, staggerLevel, accumulations, Set.of(), flags);
	}
}