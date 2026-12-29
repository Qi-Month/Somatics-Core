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

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class ChannelReceipt {
	private final ResourceLocation channelId;
	private final float rawDamage;
	private final Set<DamageFlag> flags;
	private final int hitzonePercent;
	private final float afterHitzone;
	private final float afterDefense;
	private final float afterResistance;
	private final float afterModifiers;
	private final int finalDamage;

	// 单个伤害通道在回执中的只读结果.
	public ChannelReceipt(ResourceLocation channelId, float rawDamage, Set<DamageFlag> flags, int hitzonePercent, float afterHitzone, float afterDefense, float afterResistance, float afterModifiers, int finalDamage) {
		Objects.requireNonNull(channelId, "channelId");
		requireNonNegativeFinite(rawDamage, "rawDamage");
		Objects.requireNonNull(flags, "flags");
		Set<DamageFlag> flagCopy = EnumSet.noneOf(DamageFlag.class);
		for (DamageFlag flag : flags) {
			flagCopy.add(Objects.requireNonNull(flag, "damage flag"));
		}
		flags = Collections.unmodifiableSet(flagCopy);
		if (hitzonePercent < 0 || hitzonePercent > 100) {
			throw new IllegalArgumentException("hitzonePercent must be within 0..100, got " + hitzonePercent);
		}
		requireNonNegativeFinite(afterHitzone, "afterHitzone");
		requireNonNegativeFinite(afterDefense, "afterDefense");
		requireNonNegativeFinite(afterResistance, "afterResistance");
		requireNonNegativeFinite(afterModifiers, "afterModifiers");
		if (finalDamage < 0) {
			throw new IllegalArgumentException("finalDamage must be >= 0, got " + finalDamage);
		}

		this.channelId = channelId;
		this.rawDamage = rawDamage;
		this.flags = flags;
		this.hitzonePercent = hitzonePercent;
		this.afterHitzone = afterHitzone;
		this.afterDefense = afterDefense;
		this.afterResistance = afterResistance;
		this.afterModifiers = afterModifiers;
		this.finalDamage = finalDamage;
	}

	private static void requireNonNegativeFinite(double value, String name) {
		if (!Double.isFinite(value) || value < 0.0D) {
			throw new IllegalArgumentException(name + " must be finite and >= 0, got " + value);
		}
	}
}