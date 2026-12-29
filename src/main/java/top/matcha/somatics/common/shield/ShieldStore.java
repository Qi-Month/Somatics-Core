package top.matcha.somatics.common.shield;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.shield.DurabilityHitResult;
import top.matcha.somatics.api.shield.DurabilityShieldSpec;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ImmunityShieldSpec;
import top.matcha.somatics.api.shield.ImmunityShieldState;
import top.matcha.somatics.api.shield.ShieldResolver;
import top.matcha.somatics.api.shield.ShieldSpec;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.api.shield.ShieldType;

public class ShieldStore {

	private final Map<UUID, Entry> shields = new LinkedHashMap<>();

	// 为目标添加唯一的一层护盾.
	public synchronized void add(UUID targetId, ShieldSpec spec) {
		Objects.requireNonNull(targetId, "targetId");
		Objects.requireNonNull(spec, "spec");
		Entry existing = shields.get(targetId);
		if (existing != null) {
			throw new IllegalStateException("Target " + targetId + " already has an active shield from "
					+ existing.spec.sourceId() + "; at most one shield per target is allowed");
		}
		shields.put(targetId, new Entry(spec));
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
		if (entry == null || entry.spec.type() != ShieldType.DURABILITY) {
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
		private int remainingTicks;
		private double remainingDurability;

		private Entry(ShieldSpec spec) {
			this.spec = spec;
			this.remainingTicks = spec.durationTicks();
			if (spec instanceof DurabilityShieldSpec) {
				this.remainingDurability = ((DurabilityShieldSpec) spec).maxDurability();
			} else {
				this.remainingDurability = 0.0D;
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