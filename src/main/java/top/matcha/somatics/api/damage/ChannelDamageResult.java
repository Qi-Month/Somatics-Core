package top.matcha.somatics.api.damage;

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
public class ChannelDamageResult {
	private final ResourceLocation channelId;
	private final double afterHitzone;
	private final double afterDefense;
	private final double afterResistance;
	private final double afterModifiers;
	private final int finalDamage;

	// 单个伤害通道经过数值内核各步骤后的只读结果.
	public ChannelDamageResult(ResourceLocation channelId, double afterHitzone, double afterDefense, double afterResistance, double afterModifiers, int finalDamage) {
		Objects.requireNonNull(channelId, "channelId");
		requireNonNegativeFinite(afterHitzone, "afterHitzone");
		requireNonNegativeFinite(afterDefense, "afterDefense");
		requireNonNegativeFinite(afterResistance, "afterResistance");
		requireNonNegativeFinite(afterModifiers, "afterModifiers");
		if (finalDamage < 0) {
			throw new IllegalArgumentException("finalDamage must be >= 0, got " + finalDamage);
		}

		this.channelId = channelId;
		this.afterHitzone = afterHitzone;
		this.afterDefense = afterDefense;
		this.afterResistance = afterResistance;
		this.afterModifiers = afterModifiers;
		this.finalDamage = finalDamage;
	}

	private static void requireNonNegativeFinite(double value, String name) {
		if (!Double.isFinite(value) || value < 0.0D) {
			throw new IllegalArgumentException(name + " must be finite and >= 0, got " + value);
		}
	}
}