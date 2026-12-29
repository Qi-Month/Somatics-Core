package top.matcha.somatics.api.parts;

import java.util.ArrayList;
import java.util.List;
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
public class CombatPhaseDefinition {
	private final ResourceLocation id;
	private final int priority;
	private final CombatPhaseCondition enterCondition;
	private final CombatPhaseCondition exitCondition;
	private final List<CombatPhaseModifier> modifiers;

	// 定义一个互斥战斗阶段、进入退出条件与固定修正器.
	public CombatPhaseDefinition(ResourceLocation id, int priority, CombatPhaseCondition enterCondition,
			CombatPhaseCondition exitCondition, List<CombatPhaseModifier> modifiers) {
		this.id = Objects.requireNonNull(id, "id");
		this.priority = priority;
		this.enterCondition = Objects.requireNonNull(enterCondition, "enterCondition");
		this.exitCondition = Objects.requireNonNull(exitCondition, "exitCondition");
		Objects.requireNonNull(modifiers, "modifiers");
		List<CombatPhaseModifier> copy = new ArrayList<>(modifiers.size());
		for (CombatPhaseModifier modifier : modifiers) {
			copy.add(Objects.requireNonNull(modifier, "modifier"));
		}
		this.modifiers = List.copyOf(copy);
	}
	// 创建无修正器的阶段定义.
	public CombatPhaseDefinition(ResourceLocation id, int priority, CombatPhaseCondition enterCondition,
			CombatPhaseCondition exitCondition) {
		this(id, priority, enterCondition, exitCondition, List.of());
	}
}