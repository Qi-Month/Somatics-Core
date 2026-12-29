package top.matcha.somatics.api.shield;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class DurabilityHitResult {
	private final double damageApplied;
	private final double overkill;
	private final double remainingDurability;
	private final boolean broken;

	// 一次命中作用于耐久护盾部位后的结果.
	public DurabilityHitResult(double damageApplied, double overkill, double remainingDurability, boolean broken) {
		requireNonNegativeFinite(damageApplied, "damageApplied");
		requireNonNegativeFinite(overkill, "overkill");
		requireNonNegativeFinite(remainingDurability, "remainingDurability");
		if (broken != (remainingDurability == 0.0D)) {
			throw new IllegalArgumentException("broken must be true exactly when remainingDurability is 0");
		}
		if (broken && damageApplied <= 0.0D) {
			throw new IllegalArgumentException("Broken result must have positive damageApplied");
		}

		this.damageApplied = damageApplied;
		this.overkill = overkill;
		this.remainingDurability = remainingDurability;
		this.broken = broken;
	}

	private static void requireNonNegativeFinite(double value, String name) {
		if (!Double.isFinite(value) || value < 0.0D) {
			throw new IllegalArgumentException(name + " must be finite and >= 0, got " + value);
		}
	}
}