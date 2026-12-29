package top.matcha.somatics.api.stagger;

import lombok.AllArgsConstructor;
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
@AllArgsConstructor
public class ImpactTypeDefinition {
	private final int priority;
	private final @Nullable ResourceLocation resistanceKey;

	public boolean hasSpecificResistance() {
		return resistanceKey != null;
	}
}