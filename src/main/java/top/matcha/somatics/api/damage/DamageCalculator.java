package top.matcha.somatics.api.damage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.modifier.DefenseMath;
import top.matcha.somatics.api.modifier.ModifierChain;
import top.matcha.somatics.api.modifier.ModifierKeys;

public class DamageCalculator {

	private DamageCalculator() {
	}

	// 计算整个伤害包各通道的数值结果.
	public static DamageCalculationResult calculate(DamagePacket packet, DamageCalculationInput input) {
		Objects.requireNonNull(packet, "packet");
		Objects.requireNonNull(input, "input");
		double baseDefense = input.baseStatValues().getOrDefault(ModifierKeys.DEFENSE, 0.0D);
		double effectiveDefense = DefenseMath.clampDefense(
				ModifierChain.applyForKey(baseDefense, input.statModifiers(), ModifierKeys.DEFENSE));
		double physicalMultiplier = DefenseMath.defenseMultiplier(effectiveDefense);
		Map<ResourceLocation, Double> resistanceMultipliers = new HashMap<>(2);
		List<ChannelDamageResult> results = new ArrayList<>(packet.channels().size());
		int totalFinalDamage = 0;
		for (DamageChannelEntry entry : packet.channels()) {
			ChannelDamageResult result = calculateChannel(entry, input, physicalMultiplier, resistanceMultipliers);
			results.add(result);
			totalFinalDamage = saturatingAdd(totalFinalDamage, result.finalDamage());
		}
		return new DamageCalculationResult(results, totalFinalDamage);
	}

	private static ChannelDamageResult calculateChannel(DamageChannelEntry entry, DamageCalculationInput input,
														double physicalMultiplier,
														Map<ResourceLocation, Double> resistanceMultipliers) {
		DamageChannelDefinition definition = DamageChannelRegistry.get(entry.channelId())
				.orElseThrow(() -> {
					return new IllegalArgumentException("Unregistered damage channel: " + entry.channelId());
				});
		Set<DamageFlag> flags = entry.flags();
		boolean fixed = flags.contains(DamageFlag.FIXED);
		boolean percentMaxHealth = flags.contains(DamageFlag.PERCENT_MAX_HEALTH);
		boolean skipMitigation = fixed || percentMaxHealth;

		double amount;
		if (percentMaxHealth) {
			amount = Math.max(0.0D, input.maxHealth()) * entry.rawDamage() / 100.0D;
		} else {
			amount = entry.rawDamage();
		}
		requireFinite(amount, "base damage", entry.channelId());

		if (!skipMitigation && !flags.contains(DamageFlag.IGNORE_HITZONE)) {
			int hitzonePercent = input.hitzonePercents().getOrDefault(entry.channelId(), 100);
			amount *= hitzonePercent / 100.0D;
		}
		requireFinite(amount, "hitzone step", entry.channelId());
		double afterHitzone = amount;

		if (!skipMitigation) {
			if (definition.kind() == DamageChannelKind.PHYSICAL) {
				if (!flags.contains(DamageFlag.IGNORE_DEFENSE)) {
					amount *= physicalMultiplier;
				}
			} else if (!flags.contains(DamageFlag.IGNORE_RESISTANCE)) {
				ResourceLocation elementId = entry.effectiveElementId();
				if (elementId != null) {
					Double multiplier = resistanceMultipliers.get(elementId);
					if (multiplier == null) {
						double baseResistance = input.baseStatValues().getOrDefault(elementId, 0.0D);
						double effectiveResistance = DefenseMath.clampResistance(
								ModifierChain.applyForKey(baseResistance, input.statModifiers(), elementId));
						multiplier = DefenseMath.resistanceMultiplier(effectiveResistance);
						resistanceMultipliers.put(elementId, multiplier);
					}
					amount *= multiplier;
				}
			}
		}
		requireFinite(amount, "defense/resistance step", entry.channelId());
		double afterDefense = definition.kind() == DamageChannelKind.PHYSICAL ? amount : afterHitzone;
		double afterResistance = definition.kind() == DamageChannelKind.ELEMENTAL ? amount : afterDefense;

		amount = ModifierChain.applyForChannel(amount, input.damageTakenModifiers(), definition.kind(),
				entry.channelId(), entry.effectiveElementId());
		requireFinite(amount, "damage modifier step", entry.channelId());
		amount = Math.max(0.0D, amount);
		double afterModifiers = amount;

		int finalDamage = roundFinalDamage(amount);
		return new ChannelDamageResult(entry.channelId(), afterHitzone, afterDefense, afterResistance,
				afterModifiers, finalDamage);
	}

	// 最终取整规则：x 0, 否则 max(1, floor(x + 0.5)), 饱和到…
	public static int roundFinalDamage(double remaining) {
		if (remaining <= 0.0D) {
			return 0;
		}
		double rounded = Math.floor(remaining + 0.5D);
		if (rounded >= (double) Integer.MAX_VALUE) {
			return Integer.MAX_VALUE;
		}
		return Math.max(1, (int) rounded);
	}

	// 饱和 int 加法.
	public static int saturatingAdd(int left, int right) {
		long sum = (long) left + (long) right;
		if (sum >= Integer.MAX_VALUE) {
			return Integer.MAX_VALUE;
		}
		return (int) sum;
	}

	private static void requireFinite(double value, String stage, ResourceLocation channelId) {
		if (!Double.isFinite(value)) {
			throw new IllegalArgumentException("Damage calculation produced a non-finite value at "
					+ stage + " for channel " + channelId);
		}
	}
}