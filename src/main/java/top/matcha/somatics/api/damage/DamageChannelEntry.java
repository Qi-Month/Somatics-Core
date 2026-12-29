package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.EnumSet;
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
public class DamageChannelEntry {
	private final ResourceLocation channelId;
	private final float rawDamage;
	private final ResourceLocation damageTypeTag;
	private final @Nullable ResourceLocation elementId;
	private final Set<DamageFlag> flags;

	// 伤害包中的一个分通道条目：通道 id、原始伤害、肉质标签与减伤标志.
	public DamageChannelEntry(ResourceLocation channelId, float rawDamage, ResourceLocation damageTypeTag, @Nullable ResourceLocation elementId, Set<DamageFlag> flags) {
		Objects.requireNonNull(channelId, "channelId");
		if (!Float.isFinite(rawDamage) || rawDamage < 0.0F) {
			throw new IllegalArgumentException("Damage channel rawDamage must be finite and >= 0, got " + rawDamage);
		}
		Objects.requireNonNull(damageTypeTag, "damageTypeTag");
		Objects.requireNonNull(flags, "flags");
		Set<DamageFlag> flagCopy = EnumSet.noneOf(DamageFlag.class);
		for (DamageFlag flag : flags) {
			flagCopy.add(Objects.requireNonNull(flag, "damage flag"));
		}
		flags = Collections.unmodifiableSet(flagCopy);
		if (flags.contains(DamageFlag.FIXED) && flags.contains(DamageFlag.PERCENT_MAX_HEALTH)) {
			throw new IllegalArgumentException("FIXED and PERCENT_MAX_HEALTH flags are mutually exclusive for " + channelId);
		}
		DamageChannelDefinition definition = DamageChannelRegistry.get(channelId)
				.orElseThrow(() -> {
					return new IllegalArgumentException("Unregistered damage channel: " + channelId);
				});
		if (definition.kind() == DamageChannelKind.PHYSICAL && elementId != null) {
			throw new IllegalArgumentException("Physical damage channel entry must not specify an elementId: " + channelId);
		}
		if (definition.kind() == DamageChannelKind.ELEMENTAL && elementId == null && definition.elementId() == null) {
			throw new IllegalArgumentException("Elemental damage channel entry needs an elementId: " + channelId);
		}

		this.channelId = channelId;
		this.rawDamage = rawDamage;
		this.damageTypeTag = damageTypeTag;
		this.elementId = elementId;
		this.flags = flags;
	}

	@Nullable
	// 返回该条目结算时应使用的属性 id；物理通道返回 null.
	public ResourceLocation effectiveElementId() {
		if (elementId != null) {
			return elementId;
		}
		return DamageChannelRegistry.get(channelId).map(DamageChannelDefinition::elementId).orElse(null);
	}
}