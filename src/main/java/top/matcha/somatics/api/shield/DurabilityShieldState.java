package top.matcha.somatics.api.shield;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class DurabilityShieldState implements ShieldState {
	private final DurabilityShieldSpec spec;
	private final int remainingTicks;
	private final double remainingDurability;

	// 耐久护盾部位的只读运行期快照.
	public DurabilityShieldState(DurabilityShieldSpec spec, int remainingTicks, double remainingDurability) {
		Objects.requireNonNull(spec, "spec");
		if (!Double.isFinite(remainingDurability) || remainingDurability < 0.0D
				|| remainingDurability > spec.maxDurability()) {
			throw new IllegalArgumentException("remainingDurability must be finite and within 0.."
					+ spec.maxDurability() + ", got " + remainingDurability);
		}

		this.spec = spec;
		this.remainingTicks = remainingTicks;
		this.remainingDurability = remainingDurability;
	}
}