package top.matcha.somatics.common.modifier;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierOperation;

public class ModifierPersistenceChecks {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("somatics_core", "step9_modifier/" + path);
	}

	// 运行修正器 NBT、来源移除与 tick 结果检查.
	public static int run() {
		CheckSupport c = new CheckSupport();
		ModifierEntry defense = new ModifierEntry(id("phase_a"), id("defense"), ModifierOperation.FIXED,
				10.0D, 2, -1);
		ModifierEntry damage = new ModifierEntry(id("phase_b"), id("all_damage"), ModifierOperation.PERCENT,
				-20.0D, 5, 10);
		CompoundTag tag = ModifierNbt.write(List.of(defense), List.of(damage));
		List<ModifierEntry> readDefense = ModifierNbt.readDefense(tag);
		List<ModifierEntry> readDamage = ModifierNbt.readDamage(tag);
		c.equal(1, readDefense.size(), "defense modifier roundtrip size");
		c.equal(defense, readDefense.get(0), "defense modifier roundtrip value");
		c.equal(1, readDamage.size(), "damage modifier roundtrip size");
		c.equal(damage, readDamage.get(0), "damage modifier roundtrip value");
		c.check(ModifierNbt.readDefense(new CompoundTag()).isEmpty(), "empty modifier tag yields empty");
		CompoundTag invalid = tag.copy();
		invalid.putInt(ModifierNbt.VERSION_KEY, 99);
		c.check(ModifierNbt.readDamage(invalid).isEmpty(), "invalid version rejected");
		ModifierStore store = new ModifierStore();
		UUID target = UUID.randomUUID();
		store.add(target, defense);
		store.add(target, new ModifierEntry(id("temp"), id("defense"), ModifierOperation.FIXED, 1.0D, 0, 2));
		ModifierStore.TickOutcome first = store.tickOutcome();
		c.equal(1, first.changedTargets().size(), "tick reports changed target");
		c.check(first.removedTargets().isEmpty(), "target still has permanent modifier");
		c.equal(2, store.getModifiers(target).size(), "temporary modifier waits second tick");
		ModifierStore.TickOutcome second = store.tickOutcome();
		c.equal(1, second.changedTargets().size(), "second tick reports changed target");
		c.equal(1, store.getModifiers(target).size(), "temporary modifier expired on second tick");
		store.add(target, new ModifierEntry(id("phase_a"), id("fire_resistance"), ModifierOperation.FIXED, 20.0D, 0, -1));
		c.equal(2, store.removeBySource(target, id("phase_a")), "removeBySource removes both keys");
		c.check(store.getModifiers(target).isEmpty(), "source removal leaves no entries");
		ModifierStore.TickOutcome removed = store.tickOutcome();
		c.check(removed.changedTargets().isEmpty(), "empty store tick no change");
		return c.count();
	}
}