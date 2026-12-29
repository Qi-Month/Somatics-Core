package top.matcha.somatics.api.parts;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class PartSnapshot {
	private final ResourceLocation partId;
	private final int stageIndex;
	private final int stageCount;
	private final float durability;
	private final float stageMaxDurability;
	private final float durabilityPercent;
	private final boolean broken;
	private final boolean severed;
	private final boolean enabled;
	private final boolean pickable;
	private final boolean breakable;
	private final int boxCount;
	private final Set<ResourceLocation> tags;

	// 一个部位的只读运行期状态快照, 服务端与客户端均可通过 PartQueryApi 读…
	public PartSnapshot(ResourceLocation partId, int stageIndex, int stageCount, float durability, float stageMaxDurability, float durabilityPercent, boolean broken, boolean severed, boolean enabled, boolean pickable, boolean breakable, int boxCount, Set<ResourceLocation> tags) {
		Objects.requireNonNull(partId, "partId");
		Objects.requireNonNull(tags, "tags");
		Set<ResourceLocation> copy = new LinkedHashSet<>();
		for (ResourceLocation tag : tags) {
			copy.add(Objects.requireNonNull(tag, "tag"));
		}
		tags = Collections.unmodifiableSet(copy);

		this.partId = partId;
		this.stageIndex = stageIndex;
		this.stageCount = stageCount;
		this.durability = durability;
		this.stageMaxDurability = stageMaxDurability;
		this.durabilityPercent = durabilityPercent;
		this.broken = broken;
		this.severed = severed;
		this.enabled = enabled;
		this.pickable = pickable;
		this.breakable = breakable;
		this.boxCount = boxCount;
		this.tags = tags;
	}
}