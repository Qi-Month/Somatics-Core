package top.matcha.somatics.api;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import top.matcha.somatics.api.counter.CombatCounterChecks;
import top.matcha.somatics.api.damage.AuthoritativeHitFeedbackChecks;
import top.matcha.somatics.api.damage.DamageCalculatorChecks;
import top.matcha.somatics.api.damage.DamageChannelChecks;
import top.matcha.somatics.api.damage.DamageFastPathChecks;
import top.matcha.somatics.api.damage.HealthThresholdChecks;
import top.matcha.somatics.api.damage.DamagePipelineChecks;
import top.matcha.somatics.api.damage.VanillaDamageAdapterChecks;
import top.matcha.somatics.api.modifier.ModifierChecks;
import top.matcha.somatics.api.parts.BodyPartChecks;
import top.matcha.somatics.api.parts.CombatPhaseChecks;
import top.matcha.somatics.api.parts.PartBreakChecks;
import top.matcha.somatics.api.parts.HitzoneChecks;
import top.matcha.somatics.api.playerstate.PlayerStateValueChecks;
import top.matcha.somatics.api.shield.ShieldChecks;
import top.matcha.somatics.api.shield.ShieldDurabilityChecks;
import top.matcha.somatics.api.stagger.StaggerChecks;
import top.matcha.somatics.api.state.EntityStateChecks;
import top.matcha.somatics.common.counter.CombatCounterStoreChecks;
import top.matcha.somatics.common.modifier.ModifierPersistenceChecks;
import top.matcha.somatics.common.modifier.ModifierStoreChecks;
import top.matcha.somatics.common.parts.PartStateChecks;
import top.matcha.somatics.common.playerstate.PlayerStateValueStoreChecks;
import top.matcha.somatics.common.shield.ShieldPersistenceChecks;
import top.matcha.somatics.common.shield.ShieldStoreChecks;
import top.matcha.somatics.common.stagger.StaggerStoreChecks;
import top.matcha.somatics.common.state.EntityStateStoreChecks;

public class RegistrySelfCheck {

	private RegistrySelfCheck() {
	}

	public static void main(String[] args) {
				SharedConstants.tryDetectVersion();
		try {
			Bootstrap.bootStrap();
		} catch (LinkageError e) {
									System.out.println("[registry-check] vanilla bootstrap completed before Forge network hook init failed: " + e);
		}
		int damageChecks = DamageChannelChecks.run();
		int hitzoneChecks = HitzoneChecks.run();
		int partChecks = BodyPartChecks.run();
		int playerChecks = PlayerStateValueChecks.run();
		int playerStateStoreChecks = PlayerStateValueStoreChecks.run();
		int authoritativeHitChecks = AuthoritativeHitFeedbackChecks.run();
		int stateChecks = PartStateChecks.run();
		int modifierChecks = ModifierChecks.run();
		int modifierStoreChecks = ModifierStoreChecks.run();
		int calculatorChecks = DamageCalculatorChecks.run();
		int shieldChecks = ShieldChecks.run();
		int shieldDurabilityChecks = ShieldDurabilityChecks.run();
		int shieldStoreChecks = ShieldStoreChecks.run();
		int pipelineChecks = DamagePipelineChecks.run();
		int fastPathChecks = DamageFastPathChecks.run();
		int vanillaAdapterChecks = VanillaDamageAdapterChecks.run();
		int entityStateChecks = EntityStateChecks.run();
		int entityStateStoreChecks = EntityStateStoreChecks.run();
		int staggerChecks = StaggerChecks.run();
		int staggerStoreChecks = StaggerStoreChecks.run();
		int combatCounterChecks = CombatCounterChecks.run();
		int combatCounterStoreChecks = CombatCounterStoreChecks.run();
		int partBreakChecks = PartBreakChecks.run();
		int combatPhaseChecks = CombatPhaseChecks.run();
		int healthThresholdChecks = HealthThresholdChecks.run();
		int modifierPersistenceChecks = ModifierPersistenceChecks.run();
		int shieldPersistenceChecks = ShieldPersistenceChecks.run();
		System.out.println("[registry-check] damage channels: " + damageChecks + " checks passed");
		System.out.println("[registry-check] hitzones: " + hitzoneChecks + " checks passed");
		System.out.println("[registry-check] body parts: " + partChecks + " checks passed");
		System.out.println("[registry-check] player state values: " + playerChecks + " checks passed");
		System.out.println("[registry-check] player state value store: " + playerStateStoreChecks + " checks passed");
		System.out.println("[registry-check] authoritative hit feedback: " + authoritativeHitChecks + " checks passed");
		System.out.println("[registry-check] part runtime state: " + stateChecks + " checks passed");
		System.out.println("[registry-check] modifiers: " + modifierChecks + " checks passed");
		System.out.println("[registry-check] modifier store: " + modifierStoreChecks + " checks passed");
		System.out.println("[registry-check] damage calculator: " + calculatorChecks + " checks passed");
		System.out.println("[registry-check] shields: " + shieldChecks + " checks passed");
		System.out.println("[registry-check] shield durability: " + shieldDurabilityChecks + " checks passed");
		System.out.println("[registry-check] shield store: " + shieldStoreChecks + " checks passed");
		System.out.println("[registry-check] damage pipeline: " + pipelineChecks + " checks passed");
		System.out.println("[registry-check] damage fast path: " + fastPathChecks + " checks passed");
		System.out.println("[registry-check] vanilla damage adapter: " + vanillaAdapterChecks + " checks passed");
		System.out.println("[registry-check] entity states: " + entityStateChecks + " checks passed");
		System.out.println("[registry-check] entity state store: " + entityStateStoreChecks + " checks passed");
		System.out.println("[registry-check] stagger: " + staggerChecks + " checks passed");
		System.out.println("[registry-check] stagger store: " + staggerStoreChecks + " checks passed");
		System.out.println("[registry-check] combat counters: " + combatCounterChecks + " checks passed");
		System.out.println("[registry-check] combat counter store: " + combatCounterStoreChecks + " checks passed");
		System.out.println("[registry-check] part break: " + partBreakChecks + " checks passed");
		System.out.println("[registry-check] combat phases: " + combatPhaseChecks + " checks passed");
		System.out.println("[registry-check] health thresholds: " + healthThresholdChecks + " checks passed");
		System.out.println("[registry-check] modifier persistence: " + modifierPersistenceChecks + " checks passed");
		System.out.println("[registry-check] shield persistence: " + shieldPersistenceChecks + " checks passed");
		System.out.println("[registry-check] OK, total "
				+ (damageChecks + hitzoneChecks + partChecks + playerChecks + playerStateStoreChecks + authoritativeHitChecks + stateChecks
				+ modifierChecks + modifierStoreChecks + calculatorChecks + shieldChecks
				+ shieldDurabilityChecks + shieldStoreChecks + pipelineChecks + fastPathChecks + vanillaAdapterChecks
				+ entityStateChecks + entityStateStoreChecks + staggerChecks + staggerStoreChecks
				+ combatCounterChecks + combatCounterStoreChecks + partBreakChecks + combatPhaseChecks
				+ healthThresholdChecks + modifierPersistenceChecks + shieldPersistenceChecks)
				+ " checks passed");
	}
}