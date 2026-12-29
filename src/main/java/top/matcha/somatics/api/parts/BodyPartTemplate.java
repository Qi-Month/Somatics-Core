package top.matcha.somatics.api.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
public class BodyPartTemplate {
	private final ResourceLocation id;
	private final Map<ResourceLocation, BodyPartDefinition> parts;

	// 构造一个命名部位模板并校验部位 id 唯一.
	public BodyPartTemplate(ResourceLocation id, BodyPartDefinition... parts) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(parts, "parts");
		if (parts.length == 0) {
			throw new IllegalArgumentException("Body part template must contain at least one part");
		}
		List<BodyPartDefinition> partList = new ArrayList<>(parts.length);
		for (int index = 0; index < parts.length; index++) {
			if (parts[index] == null) {
				throw new IllegalArgumentException("parts[" + index + "] is null");
			}
			partList.add(parts[index]);
		}
		this.id = id;
		this.parts = copyParts(partList);
	}

	// 按顺序复制模板部位表并检查重复 id.
	private static Map<ResourceLocation, BodyPartDefinition> copyParts(List<BodyPartDefinition> partList) {
		Map<ResourceLocation, BodyPartDefinition> copied = new LinkedHashMap<>();
		for (BodyPartDefinition part : partList) {
			Objects.requireNonNull(part, "part");
			if (copied.containsKey(part.id())) {
				throw new IllegalStateException("Duplicate body part id '" + part.id() + "' in template");
			}
			copied.put(part.id(), part);
		}
		return Collections.unmodifiableMap(copied);
	}
}