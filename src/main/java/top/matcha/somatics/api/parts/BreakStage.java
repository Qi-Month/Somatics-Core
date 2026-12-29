package top.matcha.somatics.api.parts;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class BreakStage {
	private final float durability;
	private final BreakBehavior behavior;
	private final @Nullable EntityType<?> severedEntity;
	private final Map<ResourceLocation, Integer> hitzoneOverrides;

	// 部位的一个破坏阶段：阶段耐久、阶段耗尽时的破坏行为、可选的残肢实体类型与可选的肉质覆…
	public BreakStage(float durability, BreakBehavior behavior, @Nullable EntityType<?> severedEntity, Map<ResourceLocation, Integer> hitzoneOverrides) {
		if (!Float.isFinite(durability) || durability <= 0.0F) {
			throw new IllegalArgumentException("Break stage durability must be finite and > 0, got " + durability);
		}
		Objects.requireNonNull(behavior, "behavior");
		if (behavior == BreakBehavior.BREAK && severedEntity != null) {
			throw new IllegalArgumentException("BREAK stage must not specify a severed entity type");
		}
		Objects.requireNonNull(hitzoneOverrides, "hitzoneOverrides");
		Map<ResourceLocation, Integer> overrideCopy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Integer> entry : hitzoneOverrides.entrySet()) {
			ResourceLocation channelKey = Objects.requireNonNull(entry.getKey(), "hitzone override key");
			Integer value = Objects.requireNonNull(entry.getValue(), "hitzone override value for " + channelKey);
			if (value < BodyPartDefinition.MIN_HITZONE || value > BodyPartDefinition.MAX_HITZONE) {
				throw new IllegalArgumentException("Hitzone override for " + channelKey + " on break stage must be within "
						+ BodyPartDefinition.MIN_HITZONE + ".." + BodyPartDefinition.MAX_HITZONE + ", got " + value);
			}
			overrideCopy.put(channelKey, value);
		}
		hitzoneOverrides = Collections.unmodifiableMap(overrideCopy);

		this.durability = durability;
		this.behavior = behavior;
		this.severedEntity = severedEntity;
		this.hitzoneOverrides = hitzoneOverrides;
	}

	// 构造一个不指定阶段肉质覆盖表的阶段.
	public BreakStage(float durability, BreakBehavior behavior, @Nullable EntityType<?> severedEntity) {
		this(durability, behavior, severedEntity, Map.of());
	}

	// 构造一个不指定残肢实体的阶段.
	public BreakStage(float durability, BreakBehavior behavior) {
		this(durability, behavior, null, Map.of());
	}
}