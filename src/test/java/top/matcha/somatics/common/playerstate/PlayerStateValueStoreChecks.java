package top.matcha.somatics.common.playerstate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.CheckSupport;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierOperation;
import top.matcha.somatics.api.playerstate.PlayerStateChangeCause;
import top.matcha.somatics.api.playerstate.PlayerStateValueChangedEvent;
import top.matcha.somatics.api.playerstate.PlayerStateValueMath;
import top.matcha.somatics.api.playerstate.PlayerStateValueSnapshot;
import top.matcha.somatics.api.playerstate.PlayerStateValueStore;

public class PlayerStateValueStoreChecks {

	private PlayerStateValueStoreChecks() {
	}

	// 运行玩家状态值账本、上限算法、NBT 与缓存自检.
	public static int run() {
		CheckSupport c = new CheckSupport();
		mathRules(c);
		storeRules(c);
		nbtRules(c);
		cacheAndEventRules(c);
		return c.count();
	}

	// 检查有效上限修正器链与取整规则.
	private static void mathRules(CheckSupport c) {
		ResourceLocation key = ResourceLocation.fromNamespaceAndPath("somatics_core", "player_state_max/check/value");
		ResourceLocation source = ResourceLocation.fromNamespaceAndPath("somatics_core", "check/source");
		c.equal(100, PlayerStateValueMath.effectiveMax(100, List.of()), "base max without modifiers");
		c.equal(120, PlayerStateValueMath.effectiveMax(100, List.of(new ModifierEntry(source, key,
				ModifierOperation.FIXED, 20.0D, 0, -1))), "fixed max modifier");
		c.equal(150, PlayerStateValueMath.effectiveMax(100, List.of(new ModifierEntry(source, key,
				ModifierOperation.PERCENT, 50.0D, 0, -1))), "percent max modifier");
		c.equal(50, PlayerStateValueMath.effectiveMax(100, List.of(new ModifierEntry(source, key,
				ModifierOperation.MULTIPLY, 0.5D, 0, -1))), "multiply max modifier");
		c.equal(7, PlayerStateValueMath.effectiveMax(100, List.of(new ModifierEntry(source, key,
				ModifierOperation.OVERRIDE, 7.9D, 0, -1))), "fractional max floors");
		c.equal(0, PlayerStateValueMath.effectiveMax(100, List.of(new ModifierEntry(source, key,
				ModifierOperation.FIXED, -200.0D, 0, -1))), "negative effective max clamps to zero");
		double[] sequence = {100.0D, 110.0D, 132.0D, 264.0D};
		List<ModifierEntry> chain = List.of(
				new ModifierEntry(source, key, ModifierOperation.FIXED, 10.0D, 1, -1),
				new ModifierEntry(source, key, ModifierOperation.PERCENT, 20.0D, 2, -1),
				new ModifierEntry(source, key, ModifierOperation.MULTIPLY, 2.0D, 3, -1));
		c.equal(264, PlayerStateValueMath.effectiveMax(100, chain), "modifier chain follows priority order");
		c.equal((int) sequence[3], PlayerStateValueMath.effectiveMax(100, chain), "chain result reference");
		c.expectThrows(IllegalArgumentException.class, () -> {
			PlayerStateValueMath.effectiveMax(-1, List.of());
		}, "negative base max must be rejected");
	}

	// 检查玩家状态值账本的初始化与快照隔离.
	private static void storeRules(CheckSupport c) {
		UUID playerId = UUID.randomUUID();
		ResourceLocation stamina = ResourceLocation.fromNamespaceAndPath("somatics_core", "check_store/stamina");
		ResourceLocation gauge = ResourceLocation.fromNamespaceAndPath("somatics_core", "check_store/gauge");
		PlayerStateValueStore store = new PlayerStateValueStore();
		c.check(store.get(playerId, stamina).isEmpty(), "unknown player value must be empty");
		c.check(store.initialize(playerId, stamina, 50), "first initialization succeeds");
		c.check(!store.initialize(playerId, stamina, 99), "second initialization is ignored");
		c.equal(50, store.get(playerId, stamina).orElseThrow(), "initial value is readable");
		c.equal(OptionalInt.empty(), store.put(playerId, gauge, 2), "new value has no previous value");
		c.equal(OptionalInt.of(2), store.put(playerId, gauge, 5), "put returns previous value");
		c.check(store.contains(playerId, gauge), "stored value must be present");
		Map<ResourceLocation, Integer> snapshot = store.snapshot(playerId);
		c.equal(2, snapshot.size(), "snapshot contains all player values");
		c.equal(List.of(stamina, gauge), List.copyOf(snapshot.keySet()), "snapshot keeps insertion order");
		c.expectThrows(UnsupportedOperationException.class, () -> {
			snapshot.put(stamina, 1);
		}, "snapshot must be unmodifiable");
		c.check(store.remove(playerId, gauge), "remove existing value succeeds");
		c.check(!store.remove(playerId, gauge), "remove missing value returns false");
		c.expectThrows(IllegalArgumentException.class, () -> {
			store.put(playerId, stamina, -1);
		}, "negative stored value must be rejected");
		c.check(store.clearTarget(playerId), "clear target removes stored values");
		c.check(store.snapshot(playerId).isEmpty(), "cleared target snapshot is empty");
	}

	// 检查玩家状态值持久化与同步 NBT 往返和过滤.
	private static void nbtRules(CheckSupport c) {
		ResourceLocation stamina = ResourceLocation.fromNamespaceAndPath("somatics_core", "check_nbt/stamina");
		Map<ResourceLocation, Integer> values = new LinkedHashMap<>();
		values.put(stamina, 75);
		CompoundTag root = PlayerStateValueNbt.writeValues(values);
		Map<ResourceLocation, Integer> decoded = PlayerStateValueNbt.readValues(root);
		c.equal(75, decoded.get(stamina), "persistence NBT round trip");
		c.expectThrows(UnsupportedOperationException.class, () -> {
			decoded.put(stamina, 1);
		}, "decoded persistence map must be unmodifiable");
		CompoundTag badVersion = root.copy();
		badVersion.putInt("version", 99);
		c.check(PlayerStateValueNbt.readValues(badVersion).isEmpty(), "unknown NBT version is ignored");
		CompoundTag negativeRoot = new CompoundTag();
		negativeRoot.putInt("version", PlayerStateValueNbt.VERSION);
		net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
		CompoundTag negative = new CompoundTag();
		negative.putString("id", stamina.toString());
		negative.putInt("value", -5);
		list.add(negative);
		negativeRoot.put("values", list);
		c.check(PlayerStateValueNbt.readValues(negativeRoot).isEmpty(), "negative persisted value is ignored");
		PlayerStateValueSnapshot snapshot = new PlayerStateValueSnapshot(stamina, 75, 100);
		CompoundTag syncRoot = PlayerStateValueNbt.writeSnapshots(Map.of(stamina, snapshot));
		Map<ResourceLocation, PlayerStateValueSnapshot> decodedSnapshots = PlayerStateValueNbt.readSnapshots(syncRoot);
		c.equal(snapshot, decodedSnapshots.get(stamina), "sync NBT round trip");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new PlayerStateValueSnapshot(stamina, 101, 100);
		}, "snapshot value above max must be rejected");
	}

	// 检查客户端缓存、事件字段与原因枚举.
	private static void cacheAndEventRules(CheckSupport c) {
		ResourceLocation stamina = ResourceLocation.fromNamespaceAndPath("somatics_core", "check_cache/stamina");
		PlayerStateValueSnapshot snapshot = new PlayerStateValueSnapshot(stamina, 40, 60);
		CompoundTag syncRoot = PlayerStateValueNbt.writeSnapshots(Map.of(stamina, snapshot));
		PlayerStateValueClientCache.replace(7, syncRoot);
		c.equal(snapshot, PlayerStateValueClientCache.get(7, stamina).orElseThrow(), "client cache stores snapshot");
		c.equal(snapshot, PlayerStateValueClientCache.snapshot(7).get(stamina), "client cache returns map snapshot");
		c.expectThrows(UnsupportedOperationException.class, () -> {
			PlayerStateValueClientCache.snapshot(7).clear();
		}, "client cache snapshot must be unmodifiable");
		PlayerStateValueClientCache.replace(7, new CompoundTag());
		c.check(PlayerStateValueClientCache.get(7, stamina).isEmpty(), "empty sync clears entity cache");
		PlayerStateValueClientCache.replace(8, syncRoot);
		PlayerStateValueClientCache.clearAll();
		c.check(PlayerStateValueClientCache.snapshot(8).isEmpty(), "clearAll clears client cache");
		UUID playerId = UUID.randomUUID();
		ResourceLocation source = ResourceLocation.fromNamespaceAndPath("somatics_core", "check_source");
		PlayerStateValueChangedEvent event = new PlayerStateValueChangedEvent(playerId, null, stamina, 40, 35,
				-5, -5, 60, source, PlayerStateChangeCause.CONSUMED);
		c.equal(playerId, event.getPlayerId(), "event player UUID");
		c.equal(stamina, event.getValueId(), "event value id");
		c.equal(40, event.getOldValue(), "event old value");
		c.equal(35, event.getNewValue(), "event new value");
		c.equal(-5, event.getRequestedDelta(), "event requested delta");
		c.equal(-5, event.getActualDelta(), "event actual delta");
		c.equal(60, event.getEffectiveMax(), "event effective max");
		c.equal(source, event.getSourceId(), "event source id");
		c.equal(PlayerStateChangeCause.CONSUMED, event.getCause(), "event cause");
		c.equal(8, PlayerStateChangeCause.values().length, "all player state change causes exist");
		c.expectThrows(IllegalArgumentException.class, () -> {
			new PlayerStateValueChangedEvent(playerId, null, stamina, 40, 35, -5, -4, 60, source,
					PlayerStateChangeCause.CONSUMED);
		}, "event actual delta must match old and new values");
	}
}