package top.matcha.somatics.api.state;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class EntityStateDefinition {
	private final int defaultDurationTicks;

	// 一个实体状态的不可变注册定义：只登记默认持续时长, 不承载激活/退出/tick 回调…
	public EntityStateDefinition(int defaultDurationTicks) {
		// 校验并返回一个合法时长.
		validateDuration(defaultDurationTicks);

		this.defaultDurationTicks = defaultDurationTicks;
	}

	public static int validateDuration(int durationTicks) {
		if (durationTicks < -1) {
			throw new IllegalArgumentException("Entity state duration must be -1 (permanent) or >= 0, got " + durationTicks);
		}
		return durationTicks;
	}

	// 判断该定义是否为永久状态.
	public boolean isPermanent() {
		return defaultDurationTicks == -1;
	}
}