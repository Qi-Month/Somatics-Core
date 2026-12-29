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
public class ImmunityShieldState implements ShieldState {
	private final ImmunityShieldSpec spec;
	private final int remainingTicks;

	// 免伤屏障的只读运行期快照.
	public ImmunityShieldState(ImmunityShieldSpec spec, int remainingTicks) {
		Objects.requireNonNull(spec, "spec");

		this.spec = spec;
		this.remainingTicks = remainingTicks;
	}
}