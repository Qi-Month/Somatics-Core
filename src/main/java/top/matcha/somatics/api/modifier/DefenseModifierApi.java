package top.matcha.somatics.api.modifier;

import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraftforge.registries.RegistryObject;
import top.matcha.somatics.common.attributes.SomaticsAttributes;
import top.matcha.somatics.common.modifier.ModifierRuntime;

public class DefenseModifierApi {

	private DefenseModifierApi() {
	}

	// 添加一条默认优先级（0）的防御/耐性修正器.
	public static void add(ResourceLocation sourceId, LivingEntity target, ResourceLocation statKey,
						   ModifierOperation operation, double value, int durationTicks) {
		// 添加一条带优先级的防御/耐性修正器；同 (目标, 键, 来源) 已存在时覆盖并重置时…
		add(sourceId, target, statKey, operation, value, 0, durationTicks);
	}

	public static void add(ResourceLocation sourceId, LivingEntity target, ResourceLocation statKey,
						   ModifierOperation operation, double value, int priority, int durationTicks) {
		requireServerTarget(target);
		ModifierRuntime.ensureHydrated(target);
		ModifierEntry entry = new ModifierEntry(sourceId, statKey, operation, value, priority, durationTicks);
		ModifierRuntime.defenseStore().add(target.getUUID(), entry);
		ModifierRuntime.onChanged(target);
	}

	// 移除指定目标、键与来源的防御/耐性修正器.
	public static boolean remove(ResourceLocation sourceId, LivingEntity target, ResourceLocation statKey) {
		requireServerTarget(target);
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(statKey, "statKey");
		ModifierRuntime.ensureHydrated(target);
		boolean removed = ModifierRuntime.defenseStore().remove(target.getUUID(), statKey, sourceId);
		if (removed) {
			ModifierRuntime.onChanged(target);
		}
		return removed;
	}

	// 读取指定属性的基础值（原版属性实例当前值, 不含本库修正器链）.
	public static double getBaseValue(LivingEntity target, ResourceLocation statKey) {
		requireServerTarget(target);
		Objects.requireNonNull(statKey, "statKey");
		return baseValue(target, statKey);
	}

	// 计算某个防御/耐性键的有效值（基础属性值 + 修正器链 + 范围夹取）.
	public static double getEffective(LivingEntity target, ResourceLocation statKey) {
		requireServerTarget(target);
		ModifierRuntime.ensureHydrated(target);
		Objects.requireNonNull(statKey, "statKey");
		double base = baseValue(target, statKey);
		List<ModifierEntry> modifiers = ModifierRuntime.defenseStore().getModifiers(target.getUUID(), statKey);
		if (ModifierKeys.DEFENSE.equals(statKey)) {
			return DefenseMath.effectiveDefense(base, modifiers);
		}
		return DefenseMath.effectiveResistance(base, modifiers);
	}

	// 返回目标全部防御/耐性修正器的不可变快照（注册先后）.
	public static List<ModifierEntry> getModifiers(LivingEntity target) {
		requireServerTarget(target);
		ModifierRuntime.ensureHydrated(target);
		return ModifierRuntime.defenseStore().getModifiers(target.getUUID());
	}

	// 返回目标在指定防御/耐性键下的修正器不可变快照（注册先后）.
	public static List<ModifierEntry> getModifiers(LivingEntity target, ResourceLocation statKey) {
		requireServerTarget(target);
		ModifierRuntime.ensureHydrated(target);
		Objects.requireNonNull(statKey, "statKey");
		return ModifierRuntime.defenseStore().getModifiers(target.getUUID(), statKey);
	}

	private static double baseValue(LivingEntity target, ResourceLocation statKey) {
		if (ModifierKeys.DEFENSE.equals(statKey)) {
			return attributeValue(target, SomaticsAttributes.DEFENSE);
		}
		RegistryObject<Attribute> resistanceAttribute = SomaticsAttributes.resistanceAttribute(statKey);
		if (resistanceAttribute == null) {
			return 0.0D;
		}
		return attributeValue(target, resistanceAttribute);
	}

	private static double attributeValue(LivingEntity target, RegistryObject<Attribute> attribute) {
		AttributeInstance instance = target.getAttribute(attribute.get());
		if (instance == null) {
			return 0.0D;
		}
		return instance.getValue();
	}

	private static void requireServerTarget(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		if (target.level().isClientSide()) {
			throw new IllegalStateException("Defense modifiers are stored server-side only");
		}
	}
}