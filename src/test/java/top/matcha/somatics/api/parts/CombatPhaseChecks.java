package top.matcha.somatics.api.parts;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.modifier.ModifierOperation;

public class CombatPhaseChecks {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("somatics_core", "step9_phase/" + path);
	}

	// 运行战斗阶段定义、优先级与修正器检查.
	public static int run() {
		CheckSupport c = new CheckSupport();
		CombatPhaseModifier modifier = new CombatPhaseModifier(CombatPhaseModifierTarget.DAMAGE_TAKEN,
				ModifierKeys.ALL_DAMAGE, ModifierOperation.MULTIPLY, 1.5D, 10);
		c.equal(ModifierOperation.MULTIPLY, modifier.operation(), "phase modifier operation");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new CombatPhaseModifier(CombatPhaseModifierTarget.DEFENSE, ModifierKeys.DEFENSE,
					ModifierOperation.FIXED, Double.NaN, 0);
		}, "non-finite phase modifier rejected");
		CombatPhaseDefinition high = new CombatPhaseDefinition(id("high"), 10,
				(entity) -> {
					return true;
				}, (entity) -> {
					return false;
				}, List.of(modifier));
		CombatPhaseDefinition low = new CombatPhaseDefinition(id("low"), 0,
				(entity) -> {
					return true;
				}, (entity) -> {
					return false;
				});
		c.equal(1, high.modifiers().size(), "phase modifies list copied");
		CombatPhaseRegistry.clearForTests();
		CombatPhaseRegistry.register(EntityType.PIG, low, high);
		List<CombatPhaseDefinition> definitions = CombatPhaseRegistry.getDefinitions(EntityType.PIG);
		c.equal(2, definitions.size(), "phase definitions registered");
		c.equal(id("high"), definitions.get(0).id(), "phase sorted by priority descending");
		c.check(CombatPhaseRegistry.get(EntityType.PIG, id("low")).isPresent(), "phase lookup by id");
		c.expectThrows(IllegalStateException.class, () -> {
			CombatPhaseRegistry.register(EntityType.PIG, new CombatPhaseDefinition(id("high"), 1,
					(entity) -> {
						return false;
					}, (entity) -> {
						return true;
					}));
		}, "duplicate phase id rejected");
		ResourceLocation enragedId = ResourceLocation.fromNamespaceAndPath("somatics_core", "enraged");
		c.equal(enragedId, EnrageApi.ENRAGED_PHASE, "enraged phase constant");
		CombatPhaseRegistry.clearForTests();
		c.check(CombatPhaseRegistry.getDefinitions(EntityType.PIG).isEmpty(), "phases cleared");
		return c.count();
	}
}