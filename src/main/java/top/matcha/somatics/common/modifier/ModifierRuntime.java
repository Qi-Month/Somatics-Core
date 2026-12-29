package top.matcha.somatics.common.modifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.common.network.SomaticsNetwork;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ModifierRuntime {
	public static final String PERSISTENT_KEY = "somatics_core:modifiers";
	private static final ModifierStore DEFENSE_STORE = new ModifierStore();
	private static final ModifierStore DAMAGE_TAKEN_STORE = new ModifierStore();
	private static final Map<UUID, LivingEntity> TRACKED = new HashMap<>();

	// 返回防御/耐性修正器账本.
	public static ModifierStore defenseStore() {
		return DEFENSE_STORE;
	}

	// 返回受伤修正器账本.
	public static ModifierStore damageTakenStore() {
		return DAMAGE_TAKEN_STORE;
	}

	// 在修改账本前确保实体已从存档恢复.
	public static void ensureHydrated(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (TRACKED.get(entity.getUUID()) != entity) {
			hydrateFromPersistent(entity);
		}
	}

	// 将已恢复或阶段写入修正器的实体纳入跟踪，不触发额外同步.
	public static void markTracked(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (hasModifiers(entity.getUUID())) {
			TRACKED.put(entity.getUUID(), entity);
		}
	}

	// 账本变化后刷新跟踪、持久化并发送完整快照.
	public static void onChanged(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		UUID targetId = entity.getUUID();
		if (hasModifiers(targetId)) {
			TRACKED.put(targetId, entity);
		} else {
			TRACKED.remove(targetId);
		}
		persist(entity);
		syncNow(entity);
	}

	// 移除实体上指定来源的全部修正器并同步持久化.
	public static int removeSource(LivingEntity entity, ResourceLocation sourceId) {
		ensureHydrated(entity);
		int removed = DEFENSE_STORE.removeBySource(entity.getUUID(), sourceId)
			+ DAMAGE_TAKEN_STORE.removeBySource(entity.getUUID(), sourceId);
		if (removed > 0) {
			onChanged(entity);
		}
		return removed;
	}

	// 静默移除指定来源的全部修正器，不触发持久化与同步.
	public static int removeSourceSilently(LivingEntity entity, ResourceLocation sourceId) {
		return DEFENSE_STORE.removeBySource(entity.getUUID(), sourceId)
			+ DAMAGE_TAKEN_STORE.removeBySource(entity.getUUID(), sourceId);
	}

	// 返回实体全部防御与受伤修正器的组合持久化标签.
	public static CompoundTag snapshotTag(LivingEntity entity) {
		return ModifierNbt.write(DEFENSE_STORE.getModifiers(entity.getUUID()),
				DAMAGE_TAKEN_STORE.getModifiers(entity.getUUID()));
	}

	// 从宿主 PersistentData 恢复两类修正器，静默过滤非法条目.
	public static void onEntityLoadedFromNbt(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		hydrateFromPersistent(entity);
	}

	private static boolean hasModifiers(UUID targetId) {
		return !DEFENSE_STORE.getModifiers(targetId).isEmpty()
				|| !DAMAGE_TAKEN_STORE.getModifiers(targetId).isEmpty();
	}

	private static void hydrateFromPersistent(LivingEntity entity) {
		UUID targetId = entity.getUUID();
		DEFENSE_STORE.clearTarget(targetId);
		DAMAGE_TAKEN_STORE.clearTarget(targetId);
		CompoundTag persistent = entity.getPersistentData();
		CompoundTag root = persistent.getCompound(PERSISTENT_KEY);
		if (!root.isEmpty()) {
			for (ModifierEntry entry : ModifierNbt.readDefense(root)) {
				DEFENSE_STORE.add(targetId, entry);
			}
			for (ModifierEntry entry : ModifierNbt.readDamage(root)) {
				DAMAGE_TAKEN_STORE.add(targetId, entry);
			}
		}
		if (hasModifiers(targetId)) {
			TRACKED.put(targetId, entity);
		} else {
			TRACKED.remove(targetId);
			if (persistent.contains(PERSISTENT_KEY)) {
				persistent.remove(PERSISTENT_KEY);
			}
		}
	}

	private static void persist(LivingEntity entity) {
		CompoundTag persistent = entity.getPersistentData();
		if (hasModifiers(entity.getUUID())) {
			persistent.put(PERSISTENT_KEY, snapshotTag(entity));
		} else if (persistent.contains(PERSISTENT_KEY)) {
			persistent.remove(PERSISTENT_KEY);
		}
	}

	private static void syncNow(LivingEntity entity) {
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		SomaticsNetwork.sendModifierSnapshot(entity, snapshotTag(entity));
	}

	@SubscribeEvent
	// 服务端 tick 结束时推进到期计时并同步持久化变化.
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		ModifierStore.TickOutcome defense = DEFENSE_STORE.tickOutcome();
		ModifierStore.TickOutcome damage = DAMAGE_TAKEN_STORE.tickOutcome();
		Set<UUID> changed = new HashSet<>(defense.changedTargets());
		changed.addAll(damage.changedTargets());
		Set<UUID> removed = new HashSet<>(defense.removedTargets());
		removed.addAll(damage.removedTargets());
		for (UUID targetId : changed) {
			LivingEntity entity = TRACKED.get(targetId);
			if (entity == null || entity.isRemoved() || entity.level() == null || entity.level().isClientSide()) {
				if (!hasModifiers(targetId)) {
					TRACKED.remove(targetId);
				}
				continue;
			}
			if (!hasModifiers(targetId)) {
				TRACKED.remove(targetId);
			}
			persist(entity);
			if (removed.contains(targetId) || !hasModifiers(targetId)) {
				syncNow(entity);
			}
		}
	}

	@SubscribeEvent
	// 实体加入服务端世界时恢复修正器并发送完整快照.
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) {
			return;
		}
		ensureHydrated(entity);
		syncNow(entity);
	}

	@SubscribeEvent
	// 玩家开始追踪宿主时发送其修正器完整快照.
	public static void onStartTracking(PlayerEvent.StartTracking event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		Entity target = event.getTarget();
		if (!(target instanceof LivingEntity host) || host.level() == null || host.level().isClientSide()) {
			return;
		}
		ensureHydrated(host);
		SomaticsNetwork.sendModifierSnapshotTo(player, host, snapshotTag(host));
	}

	@SubscribeEvent
	// 玩家自身登录后补发其修正器快照.
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureHydrated(player);
			SomaticsNetwork.sendModifierSnapshotTo(player, player, snapshotTag(player));
		}
	}

	@SubscribeEvent
	// 玩家重生后补发当前或空修正器快照.
	public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureHydrated(player);
			SomaticsNetwork.sendModifierSnapshotTo(player, player, snapshotTag(player));
		}
	}

	@SubscribeEvent
	// 宿主死亡时立即静默清空其全部修正器并广播空快照.
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level().isClientSide) {
			return;
		}
		DEFENSE_STORE.clearTarget(entity.getUUID());
		DAMAGE_TAKEN_STORE.clearTarget(entity.getUUID());
		TRACKED.remove(entity.getUUID());
		entity.getPersistentData().remove(PERSISTENT_KEY);
		syncNow(entity);
	}

	@SubscribeEvent
	// 实体离开服务端世界时清除内存账本并保留持久化数据.
	public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide()) {
			return;
		}
		if (!(event.getEntity() instanceof LivingEntity living)) {
			return;
		}
		DEFENSE_STORE.clearTarget(living.getUUID());
		DAMAGE_TAKEN_STORE.clearTarget(living.getUUID());
		TRACKED.remove(living.getUUID());
	}

	@SubscribeEvent
	// 服务器停止时清空全部账本与跟踪表.
	public static void onServerStopped(ServerStoppedEvent event) {
		DEFENSE_STORE.clearAll();
		DAMAGE_TAKEN_STORE.clearAll();
		TRACKED.clear();
	}
}