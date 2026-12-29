package top.matcha.somatics.common.shield;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.shield.*;

import java.util.*;

public class ShieldStore {
	private final Map<UUID, Entry> shields = new LinkedHashMap<>();

	// 为目标添加唯一的一层护盾，不关联可持久化模板.
	public synchronized void add(UUID targetId, ShieldSpec spec) {
		add(targetId, spec, null);
	}

	// 为目标添加唯一的一层护盾并记录模板 id.
	public synchronized void add(UUID targetId, ShieldSpec spec, @Nullable ResourceLocation templateId) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(spec, "spec");
		Entry existing = shields.get(targetId);
		if (existing != null) {
			throw new IllegalStateException("Target " + targetId + " already has an active shield from "
					+ existing.spec.sourceId() + "; at most one shield per target is allowed");
		}
		shields.put(targetId, new Entry(spec, templateId));
	}

	// 从持久化数据静默恢复护盾剩余时长与耐久.
	public synchronized void restore(UUID targetId, ShieldSpec spec, int remainingTicks,
			double remainingDurability, @Nullable ResourceLocation templateId) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(spec, "spec");
		if (remainingTicks < -1) {
			throw new IllegalArgumentException("remainingTicks must be -1 or >= 0, got " + remainingTicks);
		}
		Entry entry = new Entry(spec, templateId);
		entry.remainingTicks = remainingTicks;
		if (spec instanceof DurabilityShieldSpec durability) {
			if (!Double.isFinite(remainingDurability) || remainingDurability < 0.0D
					|| remainingDurability > durability.maxDurability()) {
				throw new IllegalArgumentException("remainingDurability out of range for " + spec.sourceId());
			}
			entry.remainingDurability = remainingDurability;
		}
		shields.put(targetId, entry);
	}

	// 返回目标护盾关联的模板 id，未关联或不存在时为空.
	public synchronized @Nullable ResourceLocation getTemplateId(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		Entry entry = shields.get(targetId);
		return entry == null ? null : entry.templateId;
	}

	// 返回目标护盾当前剩余时长，不存在时返回空.
	public synchronized OptionalInt getRemainingTicks(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		Entry entry = shields.get(targetId);
		return entry == null ? OptionalInt.empty() : OptionalInt.of(entry.remainingTicks);
	}

	// 移除指定目标上指定来源的护盾.
	public synchronized boolean remove(UUID targetId, ResourceLocation sourceId) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(sourceId, "sourceId");
		Entry existing = shields.get(targetId);
		if (existing == null || !existing.spec.sourceId().equals(sourceId)) {
			return false;
		}
		shields.remove(targetId);
		return true;
	}

	// 清除目标当前护盾（不校验来源）.
	public synchronized boolean clearTarget(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		return shields.remove(targetId) != null;
	}

	// 查询目标当前护盾快照.
	public synchronized Optional<ShieldState> get(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		Entry entry = shields.get(targetId);
		return entry == null ? Optional.empty() : Optional.of(entry.snapshot());
	}

	// 查询目标是否持有护盾.
	public synchronized boolean has(UUID targetId) {
		Objects.requireNonNull(targetId, "targetId");
		return shields.containsKey(targetId);
	}

	// 查询指定来源的耐久护盾剩余耐久.
	public synchronized OptionalDouble getRemaining(UUID targetId, ResourceLocation sourceId) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(sourceId, "sourceId");
		Entry entry = shields.get(targetId);
		if (entry == null || !entry.spec.sourceId().equals(sourceId)
				|| !(entry.spec instanceof DurabilityShieldSpec)) {
			return OptionalDouble.empty();
		}
		return OptionalDouble.of(entry.remainingDurability);
	}

	// 对目标当前护盾结算一次命中造成的耐久伤害；耐久归零时立即移除该护盾.
	public synchronized Optional<DurabilityHitResult> damageDurability(UUID targetId, double damage) {
		Objects.requireNonNull(targetId, "targetId");
		Entry entry = shields.get(targetId);
		if (entry == null || entry.spec.getShieldType() != ShieldType.DURABILITY) {
			return Optional.empty();
		}
		DurabilityHitResult result = ShieldResolver.applyDurabilityDamage(entry.durabilitySnapshot(), damage);
		entry.remainingDurability = result.remainingDurability();
		if (result.broken()) {
			shields.remove(targetId);
		}
		return Optional.of(result);
	}

	// 服务端 tick 末推进全部护盾的到期计时：移除时长 0 与 1, 递减大于 1 的…
	public synchronized List<ExpiredShield> tick() {
		List<ExpiredShield> expired = new ArrayList<>();
		Iterator<Map.Entry<UUID, Entry>> iterator = shields.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<UUID, Entry> mapEntry = iterator.next();
			Entry entry = mapEntry.getValue();
			if (entry.remainingTicks < 0) {
				continue;
			}
			if (entry.remainingTicks <= 1) {
				expired.add(new ExpiredShield(mapEntry.getKey(), entry.spec));
				iterator.remove();
			} else {
				entry.remainingTicks--;
			}
		}
		return List.copyOf(expired);
	}

	// 清除全部目标的护盾.
	public synchronized void clearAll() {
		shields.clear();
	}

	@Getter
	@Accessors(fluent = true)
	@EqualsAndHashCode
	@ToString
	public static class ExpiredShield {
		private final UUID targetId;
		private final ShieldSpec spec;

		// 到期被移除的护盾记录.
		public ExpiredShield(UUID targetId, ShieldSpec spec) {
			Objects.requireNonNull(targetId, "targetId");
			Objects.requireNonNull(spec, "spec");

			this.targetId = targetId;
			this.spec = spec;
		}
	}

	private static class Entry {

		private final ShieldSpec spec;
		private final @Nullable ResourceLocation templateId;
		private int remainingTicks;
		private double remainingDurability;

		private Entry(ShieldSpec spec, @Nullable ResourceLocation templateId) {
			this.spec = spec;
			this.templateId = templateId;
			remainingTicks = spec.durationTicks();
			if (spec instanceof DurabilityShieldSpec) {
				remainingDurability = ((DurabilityShieldSpec) spec).maxDurability();
			} else {
				remainingDurability = 0.0D;
			}
		}

		private ShieldState snapshot() {
			if (spec instanceof ImmunityShieldSpec) {
				return new ImmunityShieldState((ImmunityShieldSpec) spec, remainingTicks);
			}
			return durabilitySnapshot();
		}

		private DurabilityShieldState durabilitySnapshot() {
			return new DurabilityShieldState((DurabilityShieldSpec) spec, remainingTicks, remainingDurability);
		}
	}
}