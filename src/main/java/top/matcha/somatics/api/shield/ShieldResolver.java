package top.matcha.somatics.api.shield;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.api.damage.AttackForm;
import top.matcha.somatics.api.damage.DamageCalculationInput;
import top.matcha.somatics.api.damage.DamageCalculationResult;
import top.matcha.somatics.api.damage.DamageCalculator;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageFlag;
import top.matcha.somatics.api.damage.DamagePacket;

public class ShieldResolver {

	private ShieldResolver() {
	}

	// 判断本次命中是否完全绕过护盾防护：伤害包中所有通道都带 DamageFlag#IGN…
	public static boolean passesThroughShield(DamagePacket packet) {
		Objects.requireNonNull(packet, "packet");
		for (DamageChannelEntry entry : packet.channels()) {
			if (!entry.flags().contains(DamageFlag.IGNORE_SHIELD)) {
				return false;
			}
		}
		return true;
	}

	// 计算免伤屏障对一次命中的判定结果.
	public static ImmunityResolution resolveImmunity(ImmunityShieldState state, DamagePacket packet) {
		Objects.requireNonNull(state, "state");
		Objects.requireNonNull(packet, "packet");
		if (passesThroughShield(packet)) {
			return ImmunityResolution.PASS;
		}
		if (!state.spec().filter().matches(packet)) {
			return ImmunityResolution.PASS;
		}
		if (packet.attackForm() == AttackForm.PROJECTILE) {
			ProjectileDisposition disposition = state.spec().projectileDisposition();
			return new ImmunityResolution(true, true, disposition);
		}
		return new ImmunityResolution(true, false, null);
	}

	// 按标准数值流程计算一次命中对耐久护盾部位的伤害.
	public static DamageCalculationResult calculateDurabilityDamage(DamagePacket packet,
																	DamageCalculationInput hostInput,
																	DurabilityShieldSpec spec) {
		Objects.requireNonNull(packet, "packet");
		Objects.requireNonNull(hostInput, "hostInput");
		Objects.requireNonNull(spec, "spec");
		Map<ResourceLocation, Integer> shieldHitzones = new LinkedHashMap<>();
		for (DamageChannelEntry entry : packet.channels()) {
			shieldHitzones.put(entry.channelId(), spec.hitzoneFor(entry.damageTypeTag()));
		}
		DamageCalculationInput shieldInput = new DamageCalculationInput(hostInput.maxHealth(),
				hostInput.baseStatValues(), hostInput.statModifiers(), shieldHitzones,
				hostInput.damageTakenModifiers());
		return DamageCalculator.calculate(packet, shieldInput);
	}

	// 计算一次命中对耐久护盾部位耐久的扣除.
	public static DurabilityHitResult applyDurabilityDamage(DurabilityShieldState state, double damage) {
		Objects.requireNonNull(state, "state");
		if (!Double.isFinite(damage) || damage < 0.0D) {
			throw new IllegalArgumentException("Shield damage must be finite and >= 0, got " + damage);
		}
		double remainingBefore = state.remainingDurability();
		if (remainingBefore <= 0.0D) {
			throw new IllegalArgumentException("Shield " + state.sourceId() + " has no remaining durability");
		}
		double applied = Math.min(damage, remainingBefore);
		double remainingAfter = remainingBefore - applied;
		double overkill = damage - applied;
		boolean broken = remainingAfter <= 0.0D;
		if (broken) {
			remainingAfter = 0.0D;
		}
		return new DurabilityHitResult(applied, overkill, remainingAfter, broken);
	}
}