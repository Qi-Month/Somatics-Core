package top.matcha.somatics.api.playerstate;

import java.util.List;
import java.util.Objects;
import top.matcha.somatics.api.modifier.ModifierChain;
import top.matcha.somatics.api.modifier.ModifierEntry;

public class PlayerStateValueMath {

	private PlayerStateValueMath() {
	}

	// 计算玩家状态值的有效上限，小数结果向下取整.
	public static int effectiveMax(int baseMax, List<ModifierEntry> modifiers) {
		if (baseMax < 0) {
			throw new IllegalArgumentException("baseMax must be >= 0, got " + baseMax);
		}
		Objects.requireNonNull(modifiers, "modifiers");
		double evaluated = ModifierChain.apply(baseMax, modifiers);
		if (!Double.isFinite(evaluated) || evaluated <= 0.0D) {
			return 0;
		}
		if (evaluated >= Integer.MAX_VALUE) {
			return Integer.MAX_VALUE;
		}
		return (int) Math.floor(evaluated + 1.0E-9D);
	}
}