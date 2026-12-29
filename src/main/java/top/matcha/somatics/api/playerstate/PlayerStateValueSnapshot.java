package top.matcha.somatics.api.playerstate;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class PlayerStateValueSnapshot {
	private final ResourceLocation valueId;
	private final int value;
	private final int effectiveMax;

	// 构造玩家状态值当前值与有效上限的不可变快照.
	public PlayerStateValueSnapshot(ResourceLocation valueId, int value, int effectiveMax) {
		Objects.requireNonNull(valueId, "valueId");
		if (effectiveMax < 0) {
			throw new IllegalArgumentException("effectiveMax must be >= 0, got " + effectiveMax);
		}
		if (value < 0 || value > effectiveMax) {
			throw new IllegalArgumentException("value must be within 0.." + effectiveMax + ", got " + value);
		}
		this.valueId = valueId;
		this.value = value;
		this.effectiveMax = effectiveMax;
	}
}