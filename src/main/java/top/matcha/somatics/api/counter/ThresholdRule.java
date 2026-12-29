package top.matcha.somatics.api.counter;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class ThresholdRule {
	private final float value;
	private final ResourceLocation triggerId;
	private final int priority;
	private final @Nullable ResourceLocation controlGroup;
	private final boolean resetOnTrigger;
	private final float resistanceStep;

	// 定义单档阈值及触发后的重置与抗性递增规则.
	public ThresholdRule(float value, ResourceLocation triggerId, int priority, @Nullable ResourceLocation controlGroup, boolean resetOnTrigger, float resistanceStep) {
		if (!Float.isFinite(value) || value <= 0.0F) {
			throw new IllegalArgumentException("Threshold value must be finite and > 0, got " + value);
		}
		if (!Float.isFinite(resistanceStep) || resistanceStep < 0.0F) {
			throw new IllegalArgumentException("Threshold resistanceStep must be finite and >= 0, got " + resistanceStep);
		}
		this.value = value;
		this.triggerId = Objects.requireNonNull(triggerId, "triggerId");
		this.priority = priority;
		this.controlGroup = controlGroup;
		this.resetOnTrigger = resetOnTrigger;
		this.resistanceStep = resistanceStep;
	}

	// 使用默认优先级且无控制组分组的阈值规则.
	public ThresholdRule(float value, ResourceLocation triggerId, boolean resetOnTrigger, float resistanceStep) {
		this(value, triggerId, 0, null, resetOnTrigger, resistanceStep);
	}
}