package top.matcha.somatics.api.damage;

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
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class DamageCalculationInput {
	private final double maxHealth;
	private final Map<ResourceLocation, Double> baseStatValues;
	private final List<ModifierEntry> statModifiers;
	private final Map<ResourceLocation, Integer> hitzonePercents;
	private final List<ModifierEntry> damageTakenModifiers;

	// 纯 Java 伤害计算内核的只读输入：受击目标的数值状态快照.
	public DamageCalculationInput(double maxHealth, Map<ResourceLocation, Double> baseStatValues, List<ModifierEntry> statModifiers, Map<ResourceLocation, Integer> hitzonePercents, List<ModifierEntry> damageTakenModifiers) {
		if (!Double.isFinite(maxHealth)) {
			throw new IllegalArgumentException("maxHealth must be finite, got " + maxHealth);
		}
		Objects.requireNonNull(baseStatValues, "baseStatValues");
		Map<ResourceLocation, Double> baseCopy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Double> stat : baseStatValues.entrySet()) {
			ResourceLocation key = Objects.requireNonNull(stat.getKey(), "baseStatValues key");
			Double baseValue = Objects.requireNonNull(stat.getValue(), "baseStatValues value for " + key);
			if (!Double.isFinite(baseValue)) {
				throw new IllegalArgumentException("Base stat value for " + key + " must be finite, got " + baseValue);
			}
			baseCopy.put(key, baseValue);
		}
		baseStatValues = Collections.unmodifiableMap(baseCopy);
		statModifiers = copyModifiers(statModifiers, "statModifiers");
		Objects.requireNonNull(hitzonePercents, "hitzonePercents");
		Map<ResourceLocation, Integer> hitzoneCopy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Integer> hitzone : hitzonePercents.entrySet()) {
			ResourceLocation channelId = Objects.requireNonNull(hitzone.getKey(), "hitzonePercents key");
			Integer percent = Objects.requireNonNull(hitzone.getValue(), "hitzonePercents value for " + channelId);
			if (percent < 0 || percent > 100) {
				throw new IllegalArgumentException("Hitzone percent for " + channelId + " must be within 0..100, got " + percent);
			}
			hitzoneCopy.put(channelId, percent);
		}
		hitzonePercents = Collections.unmodifiableMap(hitzoneCopy);
		damageTakenModifiers = copyModifiers(damageTakenModifiers, "damageTakenModifiers");

		this.maxHealth = maxHealth;
		this.baseStatValues = baseStatValues;
		this.statModifiers = statModifiers;
		this.hitzonePercents = hitzonePercents;
		this.damageTakenModifiers = damageTakenModifiers;
	}

	private static List<ModifierEntry> copyModifiers(List<ModifierEntry> modifiers, String name) {
		Objects.requireNonNull(modifiers, name);
		List<ModifierEntry> copy = new ArrayList<>(modifiers.size());
		for (ModifierEntry modifier : modifiers) {
			copy.add(Objects.requireNonNull(modifier, name + " entry"));
		}
		return List.copyOf(copy);
	}

	// 构造不带任何修正器, 肉质均为默认 100 的基线输入.
	public static DamageCalculationInput baseline(double maxHealth, double defense) {
		Map<ResourceLocation, Double> baseStats = new LinkedHashMap<>();
		baseStats.put(ModifierKeys.DEFENSE, defense);
		return new DamageCalculationInput(maxHealth, baseStats, List.of(), Map.of(), List.of());
	}
}