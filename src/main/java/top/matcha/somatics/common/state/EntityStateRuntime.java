package top.matcha.somatics.common.state;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.state.EntityStateEnteredEvent;
import top.matcha.somatics.api.state.EntityStateExitedEvent;
import top.matcha.somatics.api.state.EntityStateRegistry;
import top.matcha.somatics.api.state.EntityStateTickEvent;
import top.matcha.somatics.api.state.StateExitReason;
import top.matcha.somatics.common.network.SomaticsNetwork;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class EntityStateRuntime {

	public static final String PERSISTENT_KEY = "somatics_core:entity_states";

	private static final EntityStateStore STORE = new EntityStateStore();
	private static final Map<UUID, LivingEntity> TRACKED = new HashMap<>();
	private static final Map<UUID, LivingEntity> TRANSITION_DIRTY = new LinkedHashMap<>();

	private EntityStateRuntime() {
	}

	// 返回状态内存账本（服务端权威）.
	public static EntityStateStore store() {
		return STORE;
	}

	// LivingEntity 读档附加数据末尾调用：从宿主 PersistentData…
	public static void onEntityLoadedFromNbt(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		hydrateFromPersistent(entity);
	}

	// 进入新状态或刷新已存在状态的剩余时长（由 EntityStateApi 调用）.
	public static boolean add(LivingEntity entity, ResourceLocation stateId, int durationTicks) {
		ensureHydrated(entity);
		UUID targetId = entity.getUUID();
		if (STORE.contains(targetId, stateId)) {
			STORE.refresh(targetId, stateId, durationTicks);
			TRACKED.put(targetId, entity);
			persist(entity);
			syncNow(entity);
			return true;
		}
		EntityStateEnteredEvent entered = new EntityStateEnteredEvent(entity, stateId, durationTicks);
		MinecraftForge.EVENT_BUS.post(entered);
		if (entered.isCanceled()) {
			return false;
		}
		int finalDuration = entered.getDurationTicks();
		if (!STORE.putNew(targetId, stateId, finalDuration)) {
			STORE.refresh(targetId, stateId, finalDuration);
		}
		TRACKED.put(targetId, entity);
		persist(entity);
		markTransition(entity);
		syncNow(entity);
		return true;
	}

	// 通过公开 API 移除一个状态；确实移除时发布 REMOVED_BY_API 退出事…
	public static boolean remove(LivingEntity entity, ResourceLocation stateId) {
		ensureHydrated(entity);
		UUID targetId = entity.getUUID();
		if (!STORE.remove(targetId, stateId)) {
			return false;
		}
		persist(entity);
		if (STORE.snapshot(targetId).isEmpty() && TRACKED.get(targetId) == entity) {
			TRACKED.remove(targetId);
		}
		markTransition(entity);
		MinecraftForge.EVENT_BUS.post(new EntityStateExitedEvent(entity, stateId, StateExitReason.REMOVED_BY_API));
		syncNow(entity);
		return true;
	}

	// 通过公开 API 清空一个目标的全部现存状态；按首次加入顺序逐个发布 REMOVED…
	public static int clear(LivingEntity entity) {
		ensureHydrated(entity);
		UUID targetId = entity.getUUID();
		Map<ResourceLocation, Integer> initial = STORE.snapshot(targetId);
		if (initial.isEmpty()) {
			return 0;
		}
		int removed = 0;
		for (ResourceLocation stateId : new ArrayList<>(initial.keySet())) {
			if (!STORE.remove(targetId, stateId)) {
				continue;
			}
			removed++;
			markTransition(entity);
			MinecraftForge.EVENT_BUS.post(new EntityStateExitedEvent(entity, stateId, StateExitReason.REMOVED_BY_API));
		}
		if (removed == 0) {
			return 0;
		}
		persist(entity);
		if (STORE.snapshot(targetId).isEmpty() && TRACKED.get(targetId) == entity) {
			TRACKED.remove(targetId);
		}
		syncNow(entity);
		return removed;
	}

	// 服务端权威查询：目标是否处于指定状态.
	public static boolean has(LivingEntity entity, ResourceLocation stateId) {
		ensureHydrated(entity);
		return STORE.contains(entity.getUUID(), stateId);
	}

	// 服务端权威查询：指定状态的剩余时长.
	public static OptionalInt getRemainingTicks(LivingEntity entity, ResourceLocation stateId) {
		ensureHydrated(entity);
		return STORE.getRemaining(entity.getUUID(), stateId);
	}

	// 服务端权威查询：目标全部活跃状态的不可变有序快照.
	public static Map<ResourceLocation, Integer> getActiveStates(LivingEntity entity) {
		ensureHydrated(entity);
		return STORE.snapshot(entity.getUUID());
	}

	@SubscribeEvent
	// 服务端 tick 末推进计时：对每个活跃状态发布 tick 事件后扣减/到期；重入中…
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		List<EntityStateStore.TickTarget> targets = STORE.snapshotForTick();
		for (EntityStateStore.TickTarget target : targets) {
			UUID targetId = target.targetId();
			LivingEntity entity = TRACKED.get(targetId);
			if (entity == null || entity.isRemoved()) {
				STORE.clearTarget(targetId);
				if (TRACKED.get(targetId) == entity) {
					TRACKED.remove(targetId);
				}
				TRANSITION_DIRTY.remove(targetId);
				continue;
			}
			boolean changed = false;
			for (EntityStateStore.StateEntry candidate : target.entries()) {
				ResourceLocation stateId = candidate.stateId();
				if (!STORE.isUnchanged(targetId, stateId, candidate.revision())) {
					continue;
				}
				MinecraftForge.EVENT_BUS.post(new EntityStateTickEvent(entity, stateId, candidate.remainingTicks()));
				if (!STORE.isUnchanged(targetId, stateId, candidate.revision())) {
					continue;
				}
				int remaining = candidate.remainingTicks();
				if (remaining < 0) {
					continue;
				}
				if (remaining <= 1) {
					if (STORE.expireIfUnchanged(targetId, stateId, candidate.revision())) {
						changed = true;
						markTransition(entity);
						persist(entity);
						MinecraftForge.EVENT_BUS.post(new EntityStateExitedEvent(entity, stateId, StateExitReason.DURATION_EXPIRED));
						if (STORE.snapshot(targetId).isEmpty() && TRACKED.get(targetId) == entity) {
							TRACKED.remove(targetId);
						}
					}
				} else if (STORE.decrementIfUnchanged(targetId, stateId, candidate.revision())) {
					changed = true;
				}
			}
			if (changed && !entity.isRemoved()) {
				persist(entity);
			}
		}
		flushTransitionSync();
	}

	@SubscribeEvent
	// 玩家开始追踪某宿主时发送该宿主当前完整状态快照（含空快照，以覆盖客户端旧缓存）.
	public static void onStartTracking(PlayerEvent.StartTracking event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		Entity target = event.getTarget();
		if (!(target instanceof LivingEntity host) || host.level() == null || host.level().isClientSide()) {
			return;
		}
		ensureHydrated(host);
		SomaticsNetwork.sendEntityStateSnapshotTo(player, host, STORE.snapshot(host.getUUID()));
	}

	@SubscribeEvent
	// 玩家自身登录后补发一次完整快照（实体追踪同步之外的自身兜底）.
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureHydrated(player);
			SomaticsNetwork.sendEntityStateSnapshotTo(player, player, STORE.snapshot(player.getUUID()));
		}
	}

	@SubscribeEvent
	// 玩家重生后向自身发送一次空/当前快照, 避免旧缓存残留.
	public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureHydrated(player);
			SomaticsNetwork.sendEntityStateSnapshotTo(player, player, STORE.snapshot(player.getUUID()));
		}
	}

	@SubscribeEvent
	// 实体加入服务端世界时按需从 PersistentData 恢复（覆盖跨维度与由调用方…
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) {
			return;
		}
		if (TRACKED.get(entity.getUUID()) != entity) {
			hydrateFromPersistent(entity);
		}
		Map<ResourceLocation, Integer> snapshot = STORE.snapshot(entity.getUUID());
		if (!snapshot.isEmpty()) {
			SomaticsNetwork.sendEntityStateSnapshot(entity, snapshot);
		}
	}

	@SubscribeEvent
	// 实体死亡时静默清空状态并移除宿主 PersistentData 中的持久化记录（不发…
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		UUID targetId = entity.getUUID();
		STORE.clearTarget(targetId);
		TRACKED.remove(targetId);
		TRANSITION_DIRTY.remove(targetId);
		entity.getPersistentData().remove(PERSISTENT_KEY);
		SomaticsNetwork.sendEntityStateSnapshot(entity, Map.of());
	}

	@SubscribeEvent
	// 实体离开服务端世界（区块卸载、玩家离线、跨维度等）时清除内存账本与实体引用； 保留 …
	public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) {
			return;
		}
		UUID targetId = entity.getUUID();
		STORE.clearTarget(targetId);
		if (TRACKED.get(targetId) == entity) {
			TRACKED.remove(targetId);
		}
		TRANSITION_DIRTY.remove(targetId);
	}

	@SubscribeEvent
	// 服务器停止时清空全部运行期账本；持久化数据已随各实体 ForgeData 保存.
	public static void onServerStopped(ServerStoppedEvent event) {
		STORE.clearAll();
		TRACKED.clear();
		TRANSITION_DIRTY.clear();
	}

	private static void ensureHydrated(LivingEntity entity) {
		if (TRACKED.get(entity.getUUID()) != entity) {
			hydrateFromPersistent(entity);
		}
	}

	private static void hydrateFromPersistent(LivingEntity entity) {
		UUID targetId = entity.getUUID();
		CompoundTag persistent = entity.getPersistentData();
		Map<ResourceLocation, Integer> saved = persistent.contains(PERSISTENT_KEY, Tag.TAG_COMPOUND)
				? EntityStateNbt.read(persistent.getCompound(PERSISTENT_KEY))
				: Map.of();
		LinkedHashMap<ResourceLocation, Integer> valid = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Integer> state : saved.entrySet()) {
			if (EntityStateRegistry.isRegistered(state.getKey()) && !valid.containsKey(state.getKey())) {
				valid.put(state.getKey(), state.getValue());
			}
		}
		STORE.replaceTarget(targetId, valid);
		if (valid.isEmpty()) {
			persistent.remove(PERSISTENT_KEY);
		} else {
			persistent.put(PERSISTENT_KEY, EntityStateNbt.write(valid));
		}
		if (valid.isEmpty()) {
			if (TRACKED.get(targetId) == entity) {
				TRACKED.remove(targetId);
			}
		} else {
			TRACKED.put(targetId, entity);
		}
	}

	private static void persist(LivingEntity entity) {
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		Map<ResourceLocation, Integer> snapshot = STORE.snapshot(entity.getUUID());
		CompoundTag persistent = entity.getPersistentData();
		if (snapshot.isEmpty()) {
			persistent.remove(PERSISTENT_KEY);
		} else {
			persistent.put(PERSISTENT_KEY, EntityStateNbt.write(snapshot));
		}
	}

	private static void markTransition(LivingEntity entity) {
		if (entity.level() != null && !entity.level().isClientSide()) {
			TRANSITION_DIRTY.put(entity.getUUID(), entity);
		}
	}

	private static void syncNow(LivingEntity entity) {
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		SomaticsNetwork.sendEntityStateSnapshot(entity, STORE.snapshot(entity.getUUID()));
	}

	private static void flushTransitionSync() {
		if (TRANSITION_DIRTY.isEmpty()) {
			return;
		}
		List<LivingEntity> dirty = new ArrayList<>(TRANSITION_DIRTY.values());
		TRANSITION_DIRTY.clear();
		for (LivingEntity entity : dirty) {
			if (entity.level() == null || entity.level().isClientSide() || entity.isRemoved()) {
				continue;
			}
			SomaticsNetwork.sendEntityStateSnapshot(entity, STORE.snapshot(entity.getUUID()));
		}
	}
}