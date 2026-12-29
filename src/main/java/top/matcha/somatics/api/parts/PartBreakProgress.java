package top.matcha.somatics.api.parts;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class PartBreakProgress {
	private final ResourceLocation partId;
	private final int stageIndex;
	private final int stageCount;
	private final float durability;
	private final float stageMaxDurability;
	private final float durabilityPercent;
	private final boolean broken;
	private final boolean severed;
	private final boolean hasRule;
	private final boolean immune;
	private final boolean unlocked;
	private final double damageMultiplier;

	// 构造某个部位的只读破坏进度快照.
	public PartBreakProgress(ResourceLocation partId, int stageIndex, int stageCount, float durability,
			float stageMaxDurability, float durabilityPercent, boolean broken, boolean severed,
			boolean hasRule, boolean immune, boolean unlocked, double damageMultiplier) {
		this.partId = partId;
		this.stageIndex = stageIndex;
		this.stageCount = stageCount;
		this.durability = durability;
		this.stageMaxDurability = stageMaxDurability;
		this.durabilityPercent = durabilityPercent;
		this.broken = broken;
		this.severed = severed;
		this.hasRule = hasRule;
		this.immune = immune;
		this.unlocked = unlocked;
		this.damageMultiplier = damageMultiplier;
	}
}