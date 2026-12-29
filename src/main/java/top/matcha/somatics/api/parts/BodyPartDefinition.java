package top.matcha.somatics.api.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
public class BodyPartDefinition {
	private final ResourceLocation id;
	private final Map<ResourceLocation, Integer> hitzones;
	private final List<BreakStage> stages;
	private final int boxCount;
	private final PartPositioner positioner;
	private final Set<ResourceLocation> tags;

	public static final int DEFAULT_HITZONE = 100;

	public static final int MIN_HITZONE = 0;

	public static final int MAX_HITZONE = 100;

	// 一个怪物部位的不可变定义, 由使用方在注册时提供.
	public BodyPartDefinition(ResourceLocation id, Map<ResourceLocation, Integer> hitzones, List<BreakStage> stages, int boxCount, PartPositioner positioner, Set<ResourceLocation> tags) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(hitzones, "hitzones");
		Objects.requireNonNull(stages, "stages");
		Objects.requireNonNull(positioner, "positioner");
		Objects.requireNonNull(tags, "tags");
		if (boxCount < 1) {
			throw new IllegalArgumentException("Body part " + id + " must declare at least one collision box, got " + boxCount);
		}

		Map<ResourceLocation, Integer> hitzoneCopy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Integer> entry : hitzones.entrySet()) {
			ResourceLocation damageTypeTag = Objects.requireNonNull(entry.getKey(), "hitzone damage type tag");
			Integer value = Objects.requireNonNull(entry.getValue(), "hitzone value for " + damageTypeTag);
			if (value < MIN_HITZONE || value > MAX_HITZONE) {
				throw new IllegalArgumentException("Hitzone for " + damageTypeTag + " on body part " + id
						+ " must be within " + MIN_HITZONE + ".." + MAX_HITZONE + ", got " + value);
			}
			hitzoneCopy.put(damageTypeTag, value);
		}
		hitzones = Collections.unmodifiableMap(hitzoneCopy);

		List<BreakStage> stageCopy = new ArrayList<>(stages.size());
		for (BreakStage stage : stages) {
			stageCopy.add(Objects.requireNonNull(stage, "break stage"));
		}
		stages = List.copyOf(stageCopy);

		Set<ResourceLocation> tagCopy = new LinkedHashSet<>();
		for (ResourceLocation tag : tags) {
			tagCopy.add(Objects.requireNonNull(tag, "part tag"));
		}
		tags = Collections.unmodifiableSet(tagCopy);

		this.id = id;
		this.hitzones = hitzones;
		this.stages = stages;
		this.boxCount = boxCount;
		this.positioner = positioner;
		this.tags = tags;
	}

	// 查询该部位对某个伤害类型标签的肉质百分比.
	public int hitzoneFor(@Nullable ResourceLocation damageTypeTag) {
		if (damageTypeTag == null) {
			return DEFAULT_HITZONE;
		}
		return hitzones.getOrDefault(damageTypeTag, DEFAULT_HITZONE);
	}

	// 空阶段列表表示不可破坏部位.
	public boolean unbreakable() {
		return stages.isEmpty();
	}
}