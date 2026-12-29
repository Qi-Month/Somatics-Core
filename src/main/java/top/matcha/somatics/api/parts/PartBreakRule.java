package top.matcha.somatics.api.parts;

import java.util.Collections;
import java.util.LinkedHashSet;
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
public class PartBreakRule {
	private final Set<ResourceLocation> allowedDamageTypeTags;
	private final Set<ResourceLocation> attackTraits;
	private final double damageMultiplier;
	private final boolean immune;
	private final @Nullable PartBreakCondition unlockCondition;

	// 创建部位破坏规则，空白名单表示不限制.
	public PartBreakRule(Set<ResourceLocation> allowedDamageTypeTags, Set<ResourceLocation> attackTraits,
			double damageMultiplier, boolean immune, @Nullable PartBreakCondition unlockCondition) {
		Objects.requireNonNull(allowedDamageTypeTags, "allowedDamageTypeTags");
		Objects.requireNonNull(attackTraits, "attackTraits");
		if (!Double.isFinite(damageMultiplier) || damageMultiplier < 0.0D) {
			throw new IllegalArgumentException("Part break damage multiplier must be finite and >= 0");
		}
		Set<ResourceLocation> tagCopy = new LinkedHashSet<>();
		for (ResourceLocation tag : allowedDamageTypeTags) {
			tagCopy.add(Objects.requireNonNull(tag, "allowed damage type tag"));
		}
		Set<ResourceLocation> traitCopy = new LinkedHashSet<>();
		for (ResourceLocation trait : attackTraits) {
			traitCopy.add(Objects.requireNonNull(trait, "attack trait"));
		}
		this.allowedDamageTypeTags = Collections.unmodifiableSet(tagCopy);
		this.attackTraits = Collections.unmodifiableSet(traitCopy);
		this.damageMultiplier = damageMultiplier;
		this.immune = immune;
		this.unlockCondition = unlockCondition;
	}

	// 创建无过滤与倍率的默认允许规则.
	public static PartBreakRule allowAll() {
		return new PartBreakRule(Set.of(), Set.of(), 1.0D, false, null);
	}

	// 创建仅设置倍率的规则.
	public PartBreakRule(double damageMultiplier) {
		this(Set.of(), Set.of(), damageMultiplier, false, null);
	}
}