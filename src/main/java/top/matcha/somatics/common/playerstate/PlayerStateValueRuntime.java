package top.matcha.somatics.common.playerstate;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierKeys;
import top.matcha.somatics.api.playerstate.PlayerStateChangeCause;
import top.matcha.somatics.api.playerstate.PlayerStateValueChangedEvent;
import top.matcha.somatics.api.playerstate.PlayerStateValueDefinition;
import top.matcha.somatics.api.playerstate.PlayerStateValueMath;
import top.matcha.somatics.api.playerstate.PlayerStateValueRegistry;
import top.matcha.somatics.api.playerstate.PlayerStateValueSnapshot;
import top.matcha.somatics.api.playerstate.PlayerStateValueStore;
import top.matcha.somatics.common.modifier.ModifierRuntime;
import top.matcha.somatics.common.network.SomaticsNetwork;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class PlayerStateValueRuntime {
	public static final String PERSISTENT_KEY = "somatics_core:player_state_values";
	public static final ResourceLocation INTERNAL_SOURCE = SomaticsCore.loadResource("internal");
	private static final PlayerStateValueStore STORE = new PlayerStateValueStore();
	private static final Map<UUID, ServerPlayer> TRACKED = new HashMap<>();
	private static final Map<UUID, Map<ResourceLocation, PlayerStateValueSnapshot>> LAST_SYNC = new HashMap<>();
	private static final Set<UUID> RESPAWNING = new HashSet<>();

	private PlayerStateValueRuntime() {
	}

	// 返回玩家状态值内存账本.
	public static PlayerStateValueStore store() {
		return STORE;
	}

	// 确保玩家状态值已从持久化恢复并补齐未初始化定义.
	public static void ensureHydrated(ServerPlayer player) {
		Objects.requireNonNull(player, "player");
		if (TRACKED.get(player.getUUID()) != player) {
			hydrateFromPersistent(player);
		}
		TRACKED.put(player.getUUID(), player);
		if (RESPAWNING.contains(player.getUUID())) {
			return;
		}
		boolean changed = initializeMissing(player);
		if (changed) {
			persist(player);
		}
	}

	// 读取玩家当前状态值，缺失时返回定义初值.
	public static int currentValue(ServerPlayer player, ResourceLocation valueId, PlayerStateValueDefinition definition) {
		ensureHydrated(player);
		return STORE.get(player.getUUID(), valueId).orElse(definition.initialValue());
	}

	// 计算玩家指定状态值的有效上限.
	public static int effectiveMax(ServerPlayer player, ResourceLocation valueId, PlayerStateValueDefinition definition) {
		Objects.requireNonNull(player, "player");
		Objects.requireNonNull(valueId, "valueId");
		Objects.requireNonNull(definition, "definition");
		List<ModifierEntry> modifiers = ModifierRuntime.defenseStore().getModifiers(player.getUUID(),
				ModifierKeys.playerStateMaxKey(valueId));
		return PlayerStateValueMath.effectiveMax(definition.baseMax(), modifiers);
	}

	// 构造玩家指定状态值的当前不可变快照.
	public static PlayerStateValueSnapshot snapshot(ServerPlayer player, ResourceLocation valueId,
			PlayerStateValueDefinition definition) {
		ensureHydrated(player);
		int max = effectiveMax(player, valueId, definition);
		int value = Math.min(currentValue(player, valueId, definition), max);
		return new PlayerStateValueSnapshot(valueId, value, max);
	}

	// 构造玩家全部已注册状态值的有序不可变快照.
	public static Map<ResourceLocation, PlayerStateValueSnapshot> snapshots(ServerPlayer player) {
		ensureHydrated(player);
		Map<ResourceLocation, PlayerStateValueSnapshot> snapshots = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, PlayerStateValueDefinition> entry : PlayerStateValueRegistry.getAll().entrySet()) {
			snapshots.put(entry.getKey(), snapshot(player, entry.getKey(), entry.getValue()));
		}
		return Collections.unmodifiableMap(snapshots);
	}

	// 增加玩家状态值并返回实际变化量.
	public static int add(ServerPlayer player, ResourceLocation valueId, int amount, ResourceLocation sourceId) {
		return increase(player, valueId, amount, sourceId, PlayerStateChangeCause.ADDED);
	}

	// 恢复玩家状态值并返回实际变化量.
	public static int recover(ServerPlayer player, ResourceLocation valueId, int amount, ResourceLocation sourceId) {
		return increase(player, valueId, amount, sourceId, PlayerStateChangeCause.REGEN);
	}

	// 消耗玩家状态值，不足时保持原值并返回 false.
	public static boolean consume(ServerPlayer player, ResourceLocation valueId, int amount, ResourceLocation sourceId) {
		Objects.requireNonNull(player, "player");
		Objects.requireNonNull(valueId, "valueId");
		Objects.requireNonNull(sourceId, "sourceId");
		PlayerStateValueDefinition definition = requireDefinition(valueId);
		if (amount < 0) {
			throw new IllegalArgumentException("Consume amount must be >= 0, got " + amount);
		}
		ensureHydrated(player);
		int oldValue = currentValue(player, valueId, definition);
		if (oldValue < amount) {
			return false;
		}
		if (amount == 0) {
			return true;
		}
		int newValue = oldValue - amount;
		int max = effectiveMax(player, valueId, definition);
		STORE.put(player.getUUID(), valueId, newValue);
		persist(player);
		postEvent(player, valueId, oldValue, newValue, -amount, newValue - oldValue, max, sourceId,
				PlayerStateChangeCause.CONSUMED);
		syncIfChanged(player);
		return true;
	}

	// 设置玩家状态值，超过有效上限时夹取并拒绝负数.
	public static int setValue(ServerPlayer player, ResourceLocation valueId, int value, ResourceLocation sourceId) {
		Objects.requireNonNull(player, "player");
		Objects.requireNonNull(valueId, "valueId");
		Objects.requireNonNull(sourceId, "sourceId");
		PlayerStateValueDefinition definition = requireDefinition(valueId);
		if (value < 0) {
			throw new IllegalArgumentException("Player state value must be >= 0, got " + value);
		}
		ensureHydrated(player);
		int oldValue = currentValue(player, valueId, definition);
		int max = effectiveMax(player, valueId, definition);
		int newValue = Math.min(value, max);
		if (newValue == oldValue) {
			return newValue;
		}
		STORE.put(player.getUUID(), valueId, newValue);
		persist(player);
		postEvent(player, valueId, oldValue, newValue, value - oldValue, newValue - oldValue, max, sourceId,
				PlayerStateChangeCause.SET);
		syncIfChanged(player);
		return newValue;
	}

	// 将指定状态值重置为定义初值并返回新值.
	public static int resetValue(ServerPlayer player, ResourceLocation valueId, ResourceLocation sourceId) {
		return resetValue(player, valueId, sourceId, PlayerStateChangeCause.RESET);
	}

	// 将指定状态值置为初值，按给定原因发布事件.
	private static int resetValue(ServerPlayer player, ResourceLocation valueId, ResourceLocation sourceId,
			PlayerStateChangeCause cause) {
		Objects.requireNonNull(player, "player");
		Objects.requireNonNull(valueId, "valueId");
		Objects.requireNonNull(sourceId, "sourceId");
		PlayerStateValueDefinition definition = requireDefinition(valueId);
		ensureHydrated(player);
		int oldValue = currentValue(player, valueId, definition);
		int max = effectiveMax(player, valueId, definition);
		int newValue = Math.min(definition.initialValue(), max);
		STORE.put(player.getUUID(), valueId, newValue);
		persist(player);
		if (newValue != oldValue || cause == PlayerStateChangeCause.RESPAWN_RESET) {
			postEvent(player, valueId, oldValue, newValue, newValue - oldValue, newValue - oldValue, max, sourceId,
					cause);
		}
		syncIfChanged(player);
		return newValue;
	}

	// 重置玩家全部状态值并发布统一原因事件.
	public static void resetAll(ServerPlayer player, ResourceLocation sourceId, PlayerStateChangeCause cause) {
		Objects.requireNonNull(player, "player");
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(cause, "cause");
		ensureHydrated(player);
		for (ResourceLocation valueId : PlayerStateValueRegistry.getAll().keySet()) {
			resetValue(player, valueId, sourceId, cause);
		}
	}

	// 按当前修正器上调或下调全部状态值上限并同步客户端.
	public static void reconcileMax(ServerPlayer player) {
		Objects.requireNonNull(player, "player");
		ensureHydrated(player);
		boolean changed = false;
		for (Map.Entry<ResourceLocation, PlayerStateValueDefinition> entry : PlayerStateValueRegistry.getAll().entrySet()) {
			ResourceLocation valueId = entry.getKey();
			int max = effectiveMax(player, valueId, entry.getValue());
			OptionalInt current = STORE.get(player.getUUID(), valueId);
			if (current.isEmpty()) {
				continue;
			}
			int oldValue = current.getAsInt();
			if (oldValue <= max) {
				continue;
			}
			STORE.put(player.getUUID(), valueId, max);
			changed = true;
			postEvent(player, valueId, oldValue, max, 0, max - oldValue, max, INTERNAL_SOURCE,
					PlayerStateChangeCause.MAX_CLAMPED);
		}
		if (changed) {
			persist(player);
		}
		syncIfChanged(player);
	}

	// 增加玩家状态值并处理上限夹取与事件.
	private static int increase(ServerPlayer player, ResourceLocation valueId, int amount, ResourceLocation sourceId,
			PlayerStateChangeCause cause) {
		Objects.requireNonNull(player, "player");
		Objects.requireNonNull(valueId, "valueId");
		Objects.requireNonNull(sourceId, "sourceId");
		PlayerStateValueDefinition definition = requireDefinition(valueId);
		if (amount < 0) {
			throw new IllegalArgumentException("Increase amount must be >= 0, got " + amount);
		}
		ensureHydrated(player);
		int oldValue = currentValue(player, valueId, definition);
		int max = effectiveMax(player, valueId, definition);
		long requested = (long) oldValue + (long) amount;
		int newValue = requested > (long) max ? max : (int) requested;
		int actualDelta = newValue - oldValue;
		if (actualDelta == 0) {
			return 0;
		}
		STORE.put(player.getUUID(), valueId, newValue);
		persist(player);
		postEvent(player, valueId, oldValue, newValue, amount, actualDelta, max, sourceId, cause);
		syncIfChanged(player);
		return actualDelta;
	}

	// 从持久化标签恢复玩家全部已注册状态值.
	private static void hydrateFromPersistent(ServerPlayer player) {
		UUID playerId = player.getUUID();
		STORE.clearTarget(playerId);
		LAST_SYNC.remove(playerId);
		TRACKED.put(playerId, player);
		ModifierRuntime.ensureHydrated(player);
		CompoundTag root = player.getPersistentData().getCompound(PERSISTENT_KEY);
		if (root.isEmpty()) {
			return;
		}
		for (Map.Entry<ResourceLocation, Integer> entry : PlayerStateValueNbt.readValues(root).entrySet()) {
			PlayerStateValueDefinition definition = PlayerStateValueRegistry.get(entry.getKey()).orElse(null);
			if (definition == null) {
				continue;
			}
			int max = effectiveMax(player, entry.getKey(), definition);
			int value = Math.min(entry.getValue(), max);
			STORE.put(playerId, entry.getKey(), value);
		}
	}

	// 为玩家补齐尚未初始化的已注册状态值并发布初始化事件.
	private static boolean initializeMissing(ServerPlayer player) {
		UUID playerId = player.getUUID();
		boolean changed = false;
		for (Map.Entry<ResourceLocation, PlayerStateValueDefinition> entry : PlayerStateValueRegistry.getAll().entrySet()) {
			ResourceLocation valueId = entry.getKey();
			PlayerStateValueDefinition definition = entry.getValue();
			if (STORE.contains(playerId, valueId)) {
				continue;
			}
			int max = effectiveMax(player, valueId, definition);
			int initial = Math.min(definition.initialValue(), max);
			STORE.initialize(playerId, valueId, initial);
			postEvent(player, valueId, initial, initial, 0, 0, max, INTERNAL_SOURCE,
					PlayerStateChangeCause.INITIALIZED);
			changed = true;
		}
		return changed;
	}

	// 查询并校验已注册的玩家状态值定义.
	private static PlayerStateValueDefinition requireDefinition(ResourceLocation valueId) {
		return PlayerStateValueRegistry.get(valueId).orElseThrow(() -> {
			return new IllegalArgumentException("Unregistered player state value id '" + valueId + "'");
		});
	}

	// 把玩家当前全部状态值写入宿主持久化标签.
	private static void persist(ServerPlayer player) {
		CompoundTag persistent = player.getPersistentData();
		Map<ResourceLocation, Integer> values = STORE.snapshot(player.getUUID());
		if (values.isEmpty()) {
			if (persistent.contains(PERSISTENT_KEY)) {
				persistent.remove(PERSISTENT_KEY);
			}
			return;
		}
		persistent.put(PERSISTENT_KEY, PlayerStateValueNbt.writeValues(values));
	}

	// 向玩家自身发送完整状态值快照并记录最近同步结果.
	private static void syncNow(ServerPlayer player) {
		Map<ResourceLocation, PlayerStateValueSnapshot> snapshots = snapshots(player);
		SomaticsNetwork.sendPlayerStateValueSnapshot(player, PlayerStateValueNbt.writeSnapshots(snapshots));
		LAST_SYNC.put(player.getUUID(), new LinkedHashMap<>(snapshots));
	}

	// 当快照内容变化时向玩家自身发送完整快照.
	private static void syncIfChanged(ServerPlayer player) {
		Map<ResourceLocation, PlayerStateValueSnapshot> snapshots = snapshots(player);
		Map<ResourceLocation, PlayerStateValueSnapshot> previous = LAST_SYNC.get(player.getUUID());
		if (previous != null && previous.equals(snapshots)) {
			return;
		}
		SomaticsNetwork.sendPlayerStateValueSnapshot(player, PlayerStateValueNbt.writeSnapshots(snapshots));
		LAST_SYNC.put(player.getUUID(), new LinkedHashMap<>(snapshots));
	}

	// 在服务端事件总线发布玩家状态值变更通知.
	private static void postEvent(Player player, ResourceLocation valueId, int oldValue, int newValue,
			int requestedDelta, int actualDelta, int effectiveMax, ResourceLocation sourceId,
			PlayerStateChangeCause cause) {
		MinecraftForge.EVENT_BUS.post(new PlayerStateValueChangedEvent(player.getUUID(), player, valueId,
				oldValue, newValue, requestedDelta, actualDelta, effectiveMax, sourceId, cause));
	}

	// 从实体附加保存数据读回首帧玩家状态值.
	public static void onEntityLoadedFromNbt(LivingEntity entity) {
		if (!(entity instanceof ServerPlayer player)) {
			return;
		}
		if (player.level() == null || player.level().isClientSide()) {
			return;
		}
		hydrateFromPersistent(player);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	// 服务端 tick 末对齐上限修正并同步快照变化.
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		for (ServerPlayer player : new java.util.ArrayList<>(TRACKED.values())) {
			if (player.isRemoved() || player.level() == null || player.level().isClientSide()) {
				TRACKED.remove(player.getUUID());
				continue;
			}
			reconcileMax(player);
		}
	}

	@SubscribeEvent
	// 玩家加入服务端世界时恢复状态值并发送完整快照.
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		ensureHydrated(player);
		persist(player);
		syncNow(player);
	}

	@SubscribeEvent
	// 玩家登录后恢复并发送玩家状态值完整快照.
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		ensureHydrated(player);
		persist(player);
		syncNow(player);
	}

	@SubscribeEvent
	// 玩家重生后把所有状态值重置为定义初值并同步.
	public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		ensureHydrated(player);
		resetAll(player, INTERNAL_SOURCE, PlayerStateChangeCause.RESPAWN_RESET);
		RESPAWNING.remove(player.getUUID());
		persist(player);
		syncNow(player);
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	// 玩家死亡时静默清空状态值与持久化数据，重生时再按初值初始化.
	public static void onLivingDeath(LivingDeathEvent event) {
		if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) {
			return;
		}
		RESPAWNING.add(player.getUUID());
		STORE.clearTarget(player.getUUID());
		TRACKED.remove(player.getUUID());
		LAST_SYNC.remove(player.getUUID());
		player.getPersistentData().remove(PERSISTENT_KEY);
		SomaticsNetwork.sendPlayerStateValueSnapshot(player, new CompoundTag());
	}

	@SubscribeEvent
	// 玩家离开服务端世界时清理内存账本并保留持久化标签.
	public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		STORE.clearTarget(player.getUUID());
		TRACKED.remove(player.getUUID());
		LAST_SYNC.remove(player.getUUID());
	}

	@SubscribeEvent
	// 服务器停止时清空全部状态值运行态数据.
	public static void onServerStopped(ServerStoppedEvent event) {
		STORE.clearAll();
		TRACKED.clear();
		LAST_SYNC.clear();
		RESPAWNING.clear();
	}
}