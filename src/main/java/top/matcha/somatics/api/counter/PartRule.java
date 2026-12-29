package top.matcha.somatics.api.counter;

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
public class PartRule {
	private final @Nullable EntityType<?> entityType;
	private final @Nullable ResourceLocation partId;
	private final @Nullable ResourceLocation partTag;
	private final ResourceLocation counterId;
	private final @Nullable PartRuleCondition condition;

	// 声明某实体或部位可为计数器贡献积蓄的白名单规则.
	public PartRule(@Nullable EntityType<?> entityType, @Nullable ResourceLocation partId, @Nullable ResourceLocation partTag, ResourceLocation counterId, @Nullable PartRuleCondition condition) {
		if (partId != null && partTag != null) {
			throw new IllegalArgumentException("PartRule cannot specify both partId and partTag");
		}
		this.entityType = entityType;
		this.partId = partId;
		this.partTag = partTag;
		this.counterId = Objects.requireNonNull(counterId, "counterId");
		this.condition = condition;
	}

	// 判断一条白名单规则是否适用于本次积累.
	public boolean matches(PartRuleContext context) {
		Objects.requireNonNull(context, "context");
		if (entityType != null && !entityType.equals(context.entityType())) {
			return false;
		}
		if (partId != null && !partId.equals(context.partId())) {
			return false;
		}
		if (partTag != null && !context.partTags().contains(partTag)) {
			return false;
		}
		if (condition != null) {
			return condition.test(context);
		}
		return true;
	}

	// 为指定逻辑部位注册白名单准入规则.
	public static PartRule forPart(@Nullable EntityType<?> entityType, ResourceLocation partId, ResourceLocation counterId) {
		return new PartRule(entityType, Objects.requireNonNull(partId, "partId"), null, counterId, null);
	}

	// 为指定部位标签注册白名单准入规则.
	public static PartRule forTag(@Nullable EntityType<?> entityType, ResourceLocation partTag, ResourceLocation counterId) {
		return new PartRule(entityType, null, Objects.requireNonNull(partTag, "partTag"), counterId, null);
	}
}