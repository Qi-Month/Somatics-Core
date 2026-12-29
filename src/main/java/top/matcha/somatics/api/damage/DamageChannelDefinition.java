package top.matcha.somatics.api.damage;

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
public class DamageChannelDefinition {
	private final ResourceLocation id;
	private final DamageChannelKind kind;
	private final @Nullable ResourceLocation elementId;

	// 一个伤害通道的注册定义：通道 id、减伤算法类别与可选的属性 id.
	public DamageChannelDefinition(ResourceLocation id, DamageChannelKind kind, @Nullable ResourceLocation elementId) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(kind, "kind");
		if (kind == DamageChannelKind.PHYSICAL && elementId != null) {
			throw new IllegalArgumentException("Physical damage channel must not specify an elementId: " + id);
		}

		this.id = id;
		this.kind = kind;
		this.elementId = elementId;
	}
}