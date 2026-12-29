package top.matcha.somatics.api.counter;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.ResolutionContext;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class PartRuleContext {
	private final UUID targetId;
	private final @Nullable LivingEntity target;
	private final @Nullable EntityType<?> entityType;
	private final @Nullable ResolutionContext resolutionContext;
	private final @Nullable ResourceLocation partId;
	private final Set<ResourceLocation> partTags;
	private final ResourceLocation counterId;
	private final boolean preview;

	// 部位准入判断所需的命中与宿主上下文.
	public PartRuleContext(UUID targetId, @Nullable LivingEntity target, @Nullable EntityType<?> entityType, @Nullable ResolutionContext resolutionContext, @Nullable ResourceLocation partId, Set<ResourceLocation> partTags, ResourceLocation counterId, boolean preview) {
		this.targetId = Objects.requireNonNull(targetId, "targetId");
		this.target = target;
		this.entityType = entityType;
		this.resolutionContext = resolutionContext;
		this.partId = partId;
		Objects.requireNonNull(partTags, "partTags");
		Set<ResourceLocation> tagCopy = new LinkedHashSet<>();
		for (ResourceLocation tag : partTags) {
			tagCopy.add(Objects.requireNonNull(tag, "part tag"));
		}
		this.partTags = Collections.unmodifiableSet(tagCopy);
		this.counterId = Objects.requireNonNull(counterId, "counterId");
		this.preview = preview;
	}
}