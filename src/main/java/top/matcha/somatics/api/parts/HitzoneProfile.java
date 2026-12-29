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
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class HitzoneProfile {
	private final Map<ResourceLocation, Integer> channels;

	public static final int DEFAULT_HITZONE = BodyPartDefinition.DEFAULT_HITZONE;

	// 一个部位的肉质/属性吸收表只读快照, 键为伤害类型/通道标签, 值为 0..100 …
	public HitzoneProfile(Map<ResourceLocation, Integer> channels) {
		Objects.requireNonNull(channels, "channels");
		Map<ResourceLocation, Integer> copy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Integer> entry : channels.entrySet()) {
			ResourceLocation channelKey = Objects.requireNonNull(entry.getKey(), "hitzone channel key");
			Integer value = Objects.requireNonNull(entry.getValue(), "hitzone value for " + channelKey);
			if (value < BodyPartDefinition.MIN_HITZONE || value > BodyPartDefinition.MAX_HITZONE) {
				throw new IllegalArgumentException("Hitzone for " + channelKey + " must be within "
						+ BodyPartDefinition.MIN_HITZONE + ".." + BodyPartDefinition.MAX_HITZONE + ", got " + value);
			}
			copy.put(channelKey, value);
		}
		channels = Collections.unmodifiableMap(copy);

		this.channels = channels;
	}

	// 查询某通道的肉质百分比；未配置或 channelKey 为 null 时返回默认 1…
	public int get(@Nullable ResourceLocation channelKey) {
		if (channelKey == null) {
			return DEFAULT_HITZONE;
		}
		return channels.getOrDefault(channelKey, DEFAULT_HITZONE);
	}

	// 是否未配置任何肉质条目.
	public boolean isEmpty() {
		return channels.isEmpty();
	}
}