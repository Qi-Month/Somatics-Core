package top.matcha.somatics.api.parts;

import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.world.entity.EntityType;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class CarveDefinition {
	private final EntityType<?> sourceType;
	private final int baseCount;
	private final List<PartBreakReward> rewards;

	// 原实体类型的不可变剥取定义.
	public CarveDefinition(EntityType<?> sourceType, int baseCount, List<PartBreakReward> rewards) {
		this.sourceType = sourceType;
		this.baseCount = baseCount;
		this.rewards = List.copyOf(rewards);
	}
}