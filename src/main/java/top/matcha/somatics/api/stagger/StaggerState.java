package top.matcha.somatics.api.stagger;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import top.matcha.somatics.api.damage.ImpactLevel;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class StaggerState {
	private final ResourceLocation typeId;
	private final int typePriority;
	private final ImpactLevel level;
	private final int totalTicks;
	private final int remainingTicks;
	private final Vec3 knockback;
	private final ResourceLocation sourceId;

	// 一个正在生效的硬直条目快照（不可变）.
	public StaggerState(ResourceLocation typeId, int typePriority, ImpactLevel level, int totalTicks, int remainingTicks, Vec3 knockback, ResourceLocation sourceId) {
		Objects.requireNonNull(typeId, "typeId");
		Objects.requireNonNull(level, "level");
		Objects.requireNonNull(knockback, "knockback");
		Objects.requireNonNull(sourceId, "sourceId");
		if (totalTicks < 1) {
			throw new IllegalArgumentException("Stagger totalTicks must be >= 1, got " + totalTicks);
		}
		if (remainingTicks < 1 || remainingTicks > totalTicks) {
			throw new IllegalArgumentException("Stagger remainingTicks must be within 1.." + totalTicks + ", got " + remainingTicks);
		}
		if (!Double.isFinite(knockback.x) || !Double.isFinite(knockback.y) || !Double.isFinite(knockback.z)) {
			throw new IllegalArgumentException("Stagger knockback must be finite: " + knockback);
		}

		this.typeId = typeId;
		this.typePriority = typePriority;
		this.level = level;
		this.totalTicks = totalTicks;
		this.remainingTicks = remainingTicks;
		this.knockback = knockback;
		this.sourceId = sourceId;
	}

	// 冲击等级刻度, INTERRUPT=1..LAUNCH=5.
	public int levelRank() {
		return level.rank();
	}

	// 同级优先比较类型优先级, 再比较冲击等级; 返回正数表示 left 更优先.
	public static int comparePriority(int leftTypePriority, ImpactLevel leftLevel,
									  int rightTypePriority, ImpactLevel rightLevel) {
		Objects.requireNonNull(leftLevel, "leftLevel");
		Objects.requireNonNull(rightLevel, "rightLevel");
		int byType = Integer.compare(leftTypePriority, rightTypePriority);
		if (byType != 0) {
			return byType;
		}
		return Integer.compare(leftLevel.rank(), rightLevel.rank());
	}

	public StaggerState withRemaining(int newRemainingTicks) {
		return new StaggerState(typeId, typePriority, level, totalTicks, newRemainingTicks, knockback, sourceId);
	}
}