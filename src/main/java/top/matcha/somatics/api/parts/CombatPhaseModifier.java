package top.matcha.somatics.api.parts;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.modifier.ModifierOperation;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class CombatPhaseModifier {
	private final CombatPhaseModifierTarget target;
	private final ResourceLocation key;
	private final ModifierOperation operation;
	private final double value;
	private final int priority;

	// 阶段自带的固定修正器条目，阶段存续期间永久生效.
	public CombatPhaseModifier(CombatPhaseModifierTarget target, ResourceLocation key,
			ModifierOperation operation, double value, int priority) {
		this.target = Objects.requireNonNull(target, "target");
		this.key = Objects.requireNonNull(key, "key");
		this.operation = Objects.requireNonNull(operation, "operation");
		if (!Double.isFinite(value)) {
			throw new IllegalArgumentException("Phase modifier value must be finite, got " + value);
		}
		this.value = value;
		this.priority = priority;
	}
}