package top.matcha.somatics.api.modifier;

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
public class ModifierEntry {
	private final ResourceLocation sourceId;
	private final ResourceLocation key;
	private final ModifierOperation operation;
	private final double value;
	private final int priority;
	private final int durationTicks;

	// 一条修正器的不可变记录（添加时的描述或读取时的快照）.
	public ModifierEntry(ResourceLocation sourceId, ResourceLocation key, ModifierOperation operation, double value, int priority, int durationTicks) {
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(key, "key");
		Objects.requireNonNull(operation, "operation");
		if (!Double.isFinite(value)) {
			throw new IllegalArgumentException("Modifier value must be finite, got " + value);
		}

		this.sourceId = sourceId;
		this.key = key;
		this.operation = operation;
		this.value = value;
		this.priority = priority;
		this.durationTicks = durationTicks;
	}

	// 判断该修正器当前是否永久有效.
	public boolean isPermanent() {
		return durationTicks < 0;
	}
}