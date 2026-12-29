package top.matcha.somatics.common.shield;

import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.shield.DurabilityShieldSpec;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ImmunityShieldSpec;
import top.matcha.somatics.api.shield.ImmunityShieldState;
import top.matcha.somatics.api.shield.ProjectileDisposition;
import top.matcha.somatics.api.shield.ShieldFilter;
import top.matcha.somatics.api.shield.ShieldPositioner;
import top.matcha.somatics.api.shield.ShieldSpec;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.api.shield.ShieldTemplate;
import top.matcha.somatics.api.shield.ShieldTemplateRegistry;

public class ShieldPersistenceChecks {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("somatics_core", "step9_shield/" + path);
	}

	// 运行护盾模板、NBT 编解码与恢复检查.
	public static int run() {
		CheckSupport c = new CheckSupport();
		ShieldTemplateRegistry.clearForTests();
		ShieldPositioner positioner = (host, partialTick) -> {
			return new AABB[] { new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D) };
		};
		ShieldTemplate durability = ShieldTemplate.durability(id("barrier"), 100, 25.0D, 1, positioner,
				Map.of(id("slash"), 50));
		ShieldTemplate immunity = ShieldTemplate.immunity(id("aura"), ShieldFilter.ALL,
				ProjectileDisposition.KILL, 50);
		c.expectThrows(IllegalArgumentException.class, () -> {
			ShieldTemplate.durability(id("bad"), 10, 0.0D, 1, positioner, Map.of());
		}, "zero durability template rejected");
		ShieldTemplateRegistry.register(durability);
		ShieldTemplateRegistry.register(immunity);
		c.expectThrows(IllegalStateException.class, () -> {
			ShieldTemplateRegistry.register(immunity);
		}, "duplicate shield template rejected");
		ShieldSpec createdDurability = durability.create(id("source"), 80);
		c.check(createdDurability instanceof DurabilityShieldSpec, "durability template creates durability spec");
		DurabilityShieldSpec durabilitySpec = (DurabilityShieldSpec) createdDurability;
		c.equal(80, durabilitySpec.durationTicks(), "template override duration");
		c.equal(25.0D, durabilitySpec.maxDurability(), "template max durability");
		c.equal(50, durabilitySpec.hitzoneFor(id("slash")), "template hitzone copied");
		ShieldSpec createdImmunity = immunity.create(id("guard"));
		c.check(createdImmunity instanceof ImmunityShieldSpec, "immunity template creates immunity spec");
		c.equal(50, createdImmunity.durationTicks(), "template default duration");
		CompoundTag tag = ShieldNbt.write(id("barrier"), id("source"), 75, 18.5D);
		ShieldNbt.PersistedShield decoded = ShieldNbt.read(tag);
		c.check(decoded != null, "shield nbt decoded");
		c.equal(id("barrier"), decoded.templateId(), "template id roundtrip");
		c.equal(id("source"), decoded.sourceId(), "source id roundtrip");
		c.equal(75, decoded.remainingTicks(), "remaining ticks roundtrip");
		c.equal(18.5D, decoded.remainingDurability(), "remaining durability roundtrip");
		c.check(ShieldNbt.read(new CompoundTag()) == null, "empty tag rejected");
		CompoundTag badVersion = tag.copy();
		badVersion.putInt(ShieldNbt.VERSION_KEY, 99);
		c.check(ShieldNbt.read(badVersion) == null, "unknown version rejected");
		ShieldState state = ShieldRuntime.restoreState(decoded);
		c.check(state instanceof DurabilityShieldState, "durability state restored");
		DurabilityShieldState durabilityState = (DurabilityShieldState) state;
		c.equal(75, durabilityState.remainingTicks(), "restored state ticks");
		c.equal(18.5D, durabilityState.remainingDurability(), "restored state durability");
		ShieldState immunityState = ShieldRuntime.restoreState(new ShieldNbt.PersistedShield(id("aura"),
				id("guard"), 40, 0.0D));
		c.check(immunityState instanceof ImmunityShieldState, "immunity state restored");
		ShieldStore store = new ShieldStore();
		UUID target = UUID.randomUUID();
		store.restore(target, durabilitySpec, 80, 12.0D, id("barrier"));
		c.equal(id("barrier"), store.getTemplateId(target), "store keeps template id");
		c.equal(80, store.getRemainingTicks(target).orElse(-1), "store remaining ticks");
		c.equal(12.0D, store.getRemaining(target, id("source")).orElse(-1.0D), "store remaining durability");
		c.check(store.tick().isEmpty(), "store tick not expired");
		c.equal(79, store.getRemainingTicks(target).orElse(-1), "store tick decrements");
		ShieldTemplateRegistry.clearForTests();
		return c.count();
	}
}