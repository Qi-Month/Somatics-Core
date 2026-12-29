package top.matcha.somatics.api.parts;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.damage.ResolutionChannel;
import top.matcha.somatics.api.damage.ResolutionContext;

public class PartBreakApi {
	private static final Object LOCK = new Object();
	private static final Map<RuleKey, PartBreakRule> RULES = new LinkedHashMap<>();

	// 禁止实例化工具类.
	public PartBreakApi() {
	}

	// 为指定实体部位阶段登记破坏规则，重复键拒绝.
	public static void registerRule(EntityType<?> type, ResourceLocation partId, int stageIndex, PartBreakRule rule) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(partId, "partId");
		Objects.requireNonNull(rule, "rule");
		if (stageIndex < 0) {
			throw new IllegalArgumentException("stageIndex must be >= 0, got " + stageIndex);
		}
		synchronized (LOCK) {
			RuleKey key = new RuleKey(type, partId, stageIndex);
			if (RULES.containsKey(key)) {
				throw new IllegalStateException("Duplicate part break rule for " + type + " " + partId + " stage " + stageIndex);
			}
			RULES.put(key, rule);
		}
	}

	// 查询指定实体部位阶段的规则.
	public static Optional<PartBreakRule> getRule(EntityType<?> type, ResourceLocation partId, int stageIndex) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(partId, "partId");
		synchronized (LOCK) {
			return Optional.ofNullable(RULES.get(new RuleKey(type, partId, stageIndex)));
		}
	}

	// 返回全部规则的不可变快照.
	public static Map<RuleKey, PartBreakRule> getAllRules() {
		synchronized (LOCK) {
			return Collections.unmodifiableMap(new LinkedHashMap<>(RULES));
		}
	}

	// 查询服务端或客户端的只读破坏进度快照.
	public static Optional<PartBreakProgress> getProgress(LivingEntity host, ResourceLocation partId) {
		Objects.requireNonNull(host, "host");
		Objects.requireNonNull(partId, "partId");
		PartSnapshot snapshot = PartQueryApi.getState(host, partId).orElse(null);
		if (snapshot == null) {
			return Optional.empty();
		}
		BodyPartDefinition definition = BodyPartRegistry.get(host.getType(), partId).orElse(null);
		BreakStage stage = null;
		if (definition != null && snapshot.stageIndex() >= 0 && snapshot.stageIndex() < definition.stages().size()) {
			stage = definition.stages().get(snapshot.stageIndex());
		}
		PartBreakRule rule = stage == null ? null : getRule(host.getType(), partId, snapshot.stageIndex()).orElse(null);
		boolean hasRule = rule != null;
		boolean immune = rule != null && rule.immune();
		boolean unlocked = rule == null || isUnlocked(rule, host, snapshot, null);
		double multiplier = rule == null ? 1.0D : rule.damageMultiplier();
		return Optional.of(new PartBreakProgress(partId, snapshot.stageIndex(), snapshot.stageCount(),
				snapshot.durability(), snapshot.stageMaxDurability(), snapshot.durabilityPercent(),
				snapshot.broken(), snapshot.severed(), hasRule, immune, unlocked, multiplier));
	}

	// 计算本次命中对部位耐久的实际伤害，无规则时返回原始总和.
	public static float durabilityDamage(ResolutionContext context, float fallbackDamage) {
		Objects.requireNonNull(context, "context");
		LivingEntity target = context.target();
		ResourceLocation partId = context.partId();
		if (target == null || partId == null) {
			return fallbackDamage;
		}
		int stageIndex = context.request().partStageBefore();
		PartBreakRule rule = getRule(target.getType(), partId, stageIndex).orElse(null);
		if (rule == null) {
			return fallbackDamage;
		}
		PartSnapshot snapshot = PartQueryApi.getState(target, partId).orElse(null);
		if (snapshot == null || !isUnlocked(rule, target, snapshot, context) || rule.immune()) {
			return 0.0F;
		}
		if (!rule.attackTraits().isEmpty() && Collections.disjoint(rule.attackTraits(), context.originalPacket().attackTraits())) {
			return 0.0F;
		}
		double total = 0.0D;
		for (int index = 0; index < context.channels().size(); index++) {
			ResolutionChannel channel = context.channels().get(index);
			if (rule.allowedDamageTypeTags().isEmpty() || rule.allowedDamageTypeTags().contains(channel.damageTypeTag())) {
				total += channel.finalDamage();
			}
		}
		double scaled = total * rule.damageMultiplier();
		if (!Double.isFinite(scaled) || scaled <= 0.0D) {
			return 0.0F;
		}
		return scaled >= Float.MAX_VALUE ? Float.MAX_VALUE : (float) scaled;
	}

	// 安全求值解锁条件，异常时记录日志并视为未解锁.
	public static boolean isUnlocked(PartBreakRule rule, LivingEntity target, PartSnapshot snapshot,
			@Nullable ResolutionContext context) {
		if (rule.unlockCondition() == null) {
			return true;
		}
		try {
			return rule.unlockCondition().test(target, snapshot, context);
		} catch (RuntimeException exception) {
			SomaticsCore.LOGGER.warn("Part break unlock condition threw for {}", snapshot.partId(), exception);
			return false;
		}
	}

	// 清空规则，仅用于纯 Java 自检隔离.
	public static void clearRulesForTests() {
		synchronized (LOCK) {
			RULES.clear();
		}
	}

	@Getter
	@Accessors(fluent = true)
	@EqualsAndHashCode
	@ToString
	public static class RuleKey {
		private final EntityType<?> entityType;
		private final ResourceLocation partId;
		private final int stageIndex;

		// 规则键由实体类型、部位 id 与阶段索引唯一确定.
		public RuleKey(EntityType<?> entityType, ResourceLocation partId, int stageIndex) {
			this.entityType = entityType;
			this.partId = partId;
			this.stageIndex = stageIndex;
		}
	}
}