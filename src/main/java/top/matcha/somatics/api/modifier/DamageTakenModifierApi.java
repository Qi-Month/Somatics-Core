package top.matcha.somatics.api.modifier;

import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.api.damage.DamageChannelDefinition;
import top.matcha.somatics.api.damage.DamageChannelEntry;
import top.matcha.somatics.api.damage.DamageChannelRegistry;
import top.matcha.somatics.common.modifier.ModifierRuntime;

public class DamageTakenModifierApi {

	private DamageTakenModifierApi() {
	}

	// 添加一条默认优先级（0）的受伤修正器.
	public static void add(ResourceLocation sourceId, LivingEntity target, ResourceLocation key,
						   ModifierOperation operation, double value, int durationTicks) {
		// 添加一条带优先级的受伤修正器；同 (目标, 键, 来源) 已存在时覆盖并重置时长.
		add(sourceId, target, key, operation, value, 0, durationTicks);
	}

	public static void add(ResourceLocation sourceId, LivingEntity target, ResourceLocation key,
						   ModifierOperation operation, double value, int priority, int durationTicks) {
		requireServerTarget(target);
		ModifierRuntime.ensureHydrated(target);
		ModifierEntry entry = new ModifierEntry(sourceId, key, operation, value, priority, durationTicks);
		ModifierRuntime.damageTakenStore().add(target.getUUID(), entry);
		ModifierRuntime.onChanged(target);
	}

	// 移除指定目标、键与来源的受伤修正器.
	public static boolean remove(ResourceLocation sourceId, LivingEntity target, ResourceLocation key) {
		requireServerTarget(target);
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(key, "key");
		ModifierRuntime.ensureHydrated(target);
		boolean removed = ModifierRuntime.damageTakenStore().remove(target.getUUID(), key, sourceId);
		if (removed) {
			ModifierRuntime.onChanged(target);
		}
		return removed;
	}

	// 返回目标全部受伤修正器的不可变快照（注册先后）, 供计算器按通道匹配.
	public static List<ModifierEntry> getModifiers(LivingEntity target) {
		requireServerTarget(target);
		ModifierRuntime.ensureHydrated(target);
		return ModifierRuntime.damageTakenStore().getModifiers(target.getUUID());
	}

	// 返回目标在指定键下的受伤修正器不可变快照（注册先后）.
	public static List<ModifierEntry> getModifiers(LivingEntity target, ResourceLocation key) {
		requireServerTarget(target);
		ModifierRuntime.ensureHydrated(target);
		Objects.requireNonNull(key, "key");
		return ModifierRuntime.damageTakenStore().getModifiers(target.getUUID(), key);
	}

	// 对某个通道条目的数值应用匹配的受伤修正器链（纯查询, 不修改任何状态）.
	public static double apply(LivingEntity target, DamageChannelEntry entry, double amount) {
		requireServerTarget(target);
		ModifierRuntime.ensureHydrated(target);
		Objects.requireNonNull(entry, "entry");
		if (!Double.isFinite(amount)) {
			throw new IllegalArgumentException("Amount must be finite, got " + amount);
		}
		DamageChannelDefinition definition = DamageChannelRegistry.get(entry.channelId())
				.orElseThrow(() -> {
					return new IllegalArgumentException("Unregistered damage channel: " + entry.channelId());
				});
		List<ModifierEntry> modifiers = ModifierRuntime.damageTakenStore().getModifiers(target.getUUID());
		List<ModifierEntry> matched = ModifierChain.collectForChannel(modifiers, definition.kind(),
				entry.channelId(), entry.effectiveElementId());
		double result = ModifierChain.apply(amount, matched);
		return Math.max(0.0D, result);
	}

	private static void requireServerTarget(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		if (target.level().isClientSide()) {
			throw new IllegalStateException("Damage taken modifiers are stored server-side only");
		}
	}
}