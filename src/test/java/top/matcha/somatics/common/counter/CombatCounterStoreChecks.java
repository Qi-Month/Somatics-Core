package top.matcha.somatics.common.counter;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.counter.CombatCounterDefinition;
import top.matcha.somatics.api.counter.CombatCounterRegistry;
import top.matcha.somatics.api.counter.CombatCounterState;
import top.matcha.somatics.api.counter.CounterScope;

public class CombatCounterStoreChecks {
	private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-0000000000f2");
	private static final ResourceLocation DECAY = ResourceLocation.fromNamespaceAndPath("somatics_check", "accum_store_decay");
	private static final ResourceLocation EXTRA = ResourceLocation.fromNamespaceAndPath("somatics_check", "accum_store_extra");
	private static final ResourceLocation HEAD = ResourceLocation.fromNamespaceAndPath("somatics_check", "accum_store_head");
	private static final ResourceLocation TAIL = ResourceLocation.fromNamespaceAndPath("somatics_check", "accum_store_tail");

	private CombatCounterStoreChecks() {
	}

	public static int run() {
		CheckSupport c = new CheckSupport();
		CombatCounterDefinition decay = new CombatCounterDefinition(CounterScope.ENTITY, 0.0F, 20.0F, 1.0F, 2, 2, 0, List.of(), List.of());
		CombatCounterDefinition extra = new CombatCounterDefinition(CounterScope.PART, 0.0F, 20.0F, 0.0F, 0, 2, 0, List.of(), List.of());
		CombatCounterRegistry.register(DECAY, decay);
		CombatCounterRegistry.register(EXTRA, extra);
		storeRules(c, decay, extra);
		decayRules(c, decay);
		nbtRules(c);
		clientCacheRules(c);
		return c.count();
	}

	private static void storeRules(CheckSupport c, CombatCounterDefinition decay, CombatCounterDefinition extra) {
		CombatCounterStore store = new CombatCounterStore();
		c.check(store.get(TARGET, null, DECAY).isEmpty(), "empty store returns no entry");
		c.check(!store.hasAny(TARGET), "empty store has no target entries");
		store.put(TARGET, null, DECAY, 10.0F, 1, 2, decay);
		store.put(TARGET, HEAD, DECAY, 5.0F, 0, 0, decay);
		store.put(TARGET, HEAD, EXTRA, 3.0F, 1, 0, extra);
		store.put(TARGET, TAIL, EXTRA, 4.0F, 0, 0, extra);
		c.equal(4, store.snapshot(TARGET).size(), "store snapshot includes entity and part entries");
		c.equal(CounterScope.ENTITY, store.snapshot(TARGET).get(0).scope(), "entity entries ordered first");
		c.equal(HEAD, store.get(TARGET, HEAD, DECAY).orElseThrow().partId(), "part lookup returns matching part");
		c.equal(2, store.clearPart(TARGET, HEAD), "clearPart removes all counters for one part");
		c.check(store.get(TARGET, HEAD, DECAY).isEmpty(), "cleared part counter absent");
		c.check(store.get(TARGET, null, DECAY).isPresent(), "clearPart keeps entity counter");
		c.check(store.get(TARGET, TAIL, EXTRA).isPresent(), "clearPart keeps other part");
		c.check(store.remove(TARGET, TAIL, EXTRA), "remove existing part counter returns true");
		c.check(!store.remove(TARGET, TAIL, EXTRA), "remove missing part counter returns false");
		List<CombatCounterState> restored = List.of(new CombatCounterState(CounterScope.ENTITY, null, DECAY, 7.0F, 2, 1), new CombatCounterState(CounterScope.PART, HEAD, EXTRA, 2.0F, 1, 0));
		store.replaceTarget(TARGET, restored);
		c.equal(restored, store.snapshot(TARGET), "replaceTarget restores snapshot");
		c.equal(2, store.clearTarget(TARGET), "clearTarget returns total removed entity and part entries");
	}

	private static void decayRules(CheckSupport c, CombatCounterDefinition decay) {
		CombatCounterStore store = new CombatCounterStore();
		store.put(TARGET, null, DECAY, 3.0F, 1, 2, decay);
		Map<ResourceLocation, CombatCounterDefinition> definitions = Map.of(DECAY, decay);
		CombatCounterStore.TickOutcome first = store.tick(definitions);
		c.equal(3.0F, store.get(TARGET, null, DECAY).orElseThrow().value(), "tick in decay delay keeps value");
		c.equal(1, store.get(TARGET, null, DECAY).orElseThrow().decayDelayRemaining(), "decay delay decremented");
		c.check(first.changedTargets().contains(TARGET), "delay decrement reports changed target");
		c.check(first.immediateSyncTargets().isEmpty(), "delay decrement not immediately synced");
		store.tick(definitions);
		c.equal(3.0F, store.get(TARGET, null, DECAY).orElseThrow().value(), "second delay tick keeps value");
		c.equal(0, store.get(TARGET, null, DECAY).orElseThrow().decayDelayRemaining(), "delay reaches zero");
		store.tick(definitions);
		c.equal(2.0F, store.get(TARGET, null, DECAY).orElseThrow().value(), "decay starts after delay");
		store.tick(definitions);
		store.tick(definitions);
		CombatCounterState layered = store.get(TARGET, null, DECAY).orElseThrow();
		c.equal(0.0F, layered.value(), "decay clamps to zero");
		c.equal(1, layered.resistanceLayers(), "zero value keeps resistance layers");
		c.check(store.get(TARGET, null, DECAY).isPresent(), "layered zero entry retained");
		CombatCounterState withLayers = new CombatCounterState(CounterScope.ENTITY, null, DECAY, 0.0F, 0, 0);
		store.replaceTarget(TARGET, List.of(withLayers));
		store.put(TARGET, null, DECAY, 0.0F, 0, 0, decay);
		c.check(store.get(TARGET, null, DECAY).isEmpty(), "default value/layers entry removed");
		store.put(TARGET, null, DECAY, 1.0F, 0, 0, decay);
		CombatCounterStore.TickOutcome immediate = store.tick(definitions);
		c.check(immediate.immediateSyncTargets().contains(TARGET), "reaching zero marks immediate sync");
		c.equal(0, store.snapshot(TARGET).size(), "empty zero entry removed after tick");
		store.put(TARGET, null, DECAY, 1.0F, 1, 2, decay);
		CombatCounterStore.TickOutcome untouched = store.tick(Map.of());
		c.equal(1.0F, store.get(TARGET, null, DECAY).orElseThrow().value(), "unregistered definition does not decay");
		c.check(untouched.changedTargets().isEmpty(), "unregistered definition reports no changes");
		store.clearAll();
		c.check(!store.hasAny(TARGET), "clearAll empties store");
	}

	private static void nbtRules(CheckSupport c) {
		CombatCounterState entity = new CombatCounterState(CounterScope.ENTITY, null, DECAY, 4.5F, 2, 1);
		CombatCounterState part = new CombatCounterState(CounterScope.PART, HEAD, EXTRA, 1.25F, 1, 0);
		CompoundTag tag = CombatCounterNbt.write(List.of(entity, part));
		c.equal(List.of(entity, part), CombatCounterNbt.read(tag), "counter NBT roundtrip keeps entity and part entries");
		CompoundTag wrongVersion = tag.copy();
		wrongVersion.putInt("version", 99);
		c.check(CombatCounterNbt.read(wrongVersion).isEmpty(), "wrong counter NBT version rejected");
		c.check(CombatCounterNbt.read(new CompoundTag()).isEmpty(), "empty compound decodes to empty list");
		CompoundTag dirty = tag.copy();
		ListTag entries = dirty.getList("entries", 10);
		CompoundTag invalid = entries.getCompound(0).copy();
		invalid.putString("id", "not a valid id");
		entries.add(invalid);
		entries.add(entries.getCompound(0).copy());
		c.equal(2, CombatCounterNbt.read(dirty).size(), "invalid and duplicate NBT entries ignored");
	}

	private static void clientCacheRules(CheckSupport c) {
		CombatCounterDefinition decay = CombatCounterRegistry.get(DECAY).orElseThrow();
		CombatCounterState active = new CombatCounterState(CounterScope.ENTITY, null, DECAY, 2.5F, 0, 1, List.of(10.0F));
		CombatCounterClientCache.replace(7, List.of(active));
		c.equal(2.5F, CombatCounterClientCache.find(7, null, DECAY).orElseThrow().value(), "client cache stores synced state");
		c.equal(1, CombatCounterClientCache.snapshot(7).size(), "client snapshot contains synced counter");
		CombatCounterClientCache.tickCountdown();
		c.equal(2.5F, CombatCounterClientCache.find(7, null, DECAY).orElseThrow().value(), "client delay tick keeps value");
		c.equal(0, CombatCounterClientCache.find(7, null, DECAY).orElseThrow().decayDelayRemaining(), "client delay decremented");
		CombatCounterClientCache.tickCountdown();
		c.equal(1.5F, CombatCounterClientCache.find(7, null, DECAY).orElseThrow().value(), "client locally decays value");
		CombatCounterClientCache.tickCountdown();
		c.equal(0.5F, CombatCounterClientCache.find(7, null, DECAY).orElseThrow().value(), "client second decay");
		CombatCounterClientCache.tickCountdown();
		c.check(CombatCounterClientCache.find(7, null, DECAY).isEmpty(), "client removes zero default counter");
		CombatCounterState missing = CombatCounterClientCache.stateOrDefault(8, decay, null, DECAY);
		c.equal(decay.initialValue(), missing.value(), "client default state uses definition initial");
		c.equal(decay.decayDelayTicks(), missing.decayDelayRemaining(), "client default state uses definition delay");
		CombatCounterClientCache.clearAll();
		c.check(CombatCounterClientCache.trackedEntityIds().isEmpty(), "client cache clearAll empties cache");
	}
}