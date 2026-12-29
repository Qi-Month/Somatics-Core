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
public class HealthThresholdRule {
	private final ResourceLocation id;
	private final float threshold;
	private final boolean ratio;

	// 构造按生命比例或绝对生命值判定的阈值规则.
	public HealthThresholdRule(ResourceLocation id, float threshold, boolean ratio) {
		this.id = Objects.requireNonNull(id, "id");
		if (!Float.isFinite(threshold) || threshold < 0.0F) {
			throw new IllegalArgumentException("Health threshold must be finite and >= 0, got " + threshold);
		}
		if (ratio && threshold > 1.0F) {
			throw new IllegalArgumentException("Ratio health threshold must be within 0..1, got " + threshold);
		}
		this.threshold = threshold;
		this.ratio = ratio;
	}

	// 创建按最大生命比例的阈值规则.
	public static HealthThresholdRule ratio(ResourceLocation id, float ratio) {
		return new HealthThresholdRule(id, ratio, true);
	}

	// 创建按绝对生命值的阈值规则.
	public static HealthThresholdRule absolute(ResourceLocation id, float value) {
		return new HealthThresholdRule(id, value, false);
	}
}