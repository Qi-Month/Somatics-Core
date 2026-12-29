package top.matcha.somatics.api.playerstate;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class PlayerStateValueDefinition {
	private final int initialValue;
	private final int baseMax;

	// 一个玩家状态值的不可变注册定义：初始值与基础上限（均为整数）.
	public PlayerStateValueDefinition(int initialValue, int baseMax) {
		if (baseMax < 0) {
			throw new IllegalArgumentException("Player state value baseMax must be >= 0, got " + baseMax);
		}
		if (initialValue < 0 || initialValue > baseMax) {
			throw new IllegalArgumentException("Player state value initialValue must be within 0.." + baseMax + ", got " + initialValue);
		}

		this.initialValue = initialValue;
		this.baseMax = baseMax;
	}
}