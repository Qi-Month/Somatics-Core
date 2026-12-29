package top.matcha.somatics.api.counter;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class CounterGainRule {
	private final CounterGainSource source;
	private final float scale;
	private final float fixed;

	// 定义单条伤害积蓄来源的倍率与固定加成.
	public CounterGainRule(CounterGainSource source, float scale, float fixed) {
		this.source = Objects.requireNonNull(source, "source");
		if (!Float.isFinite(scale) || scale < 0.0F) {
			throw new IllegalArgumentException("Counter gain scale must be finite and >= 0, got " + scale);
		}
		if (!Float.isFinite(fixed) || fixed < 0.0F) {
			throw new IllegalArgumentException("Counter gain fixed must be finite and >= 0, got " + fixed);
		}
		this.scale = scale;
		this.fixed = fixed;
	}

	// 仅按倍率累积, 无固定加成.
	public static CounterGainRule of(CounterGainSource source, float scale) {
		return new CounterGainRule(source, scale, 0.0F);
	}
}