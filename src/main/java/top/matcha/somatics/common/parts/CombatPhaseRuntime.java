package top.matcha.somatics.common.parts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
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
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.parts.CombatPhaseApi;
import top.matcha.somatics.api.parts.CombatPhaseChangedEvent;
import top.matcha.somatics.api.parts.CombatPhaseCondition;
import top.matcha.somatics.api.parts.CombatPhaseDefinition;
import top.matcha.somatics.api.parts.CombatPhaseModifier;
import top.matcha.somatics.api.parts.CombatPhaseRegistry;
import top.matcha.somatics.common.modifier.ModifierRuntime;
import top.matcha.somatics.common.network.SomaticsNetwork;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CombatPhaseRuntime {
	public static final String PERSISTENT_KEY = "somatics_core:combat_phase";
	private static final Map<UUID, ResourceLocation> ACTIVE = new HashMap<>();
	private static final Map<UUID, LivingEntity> TRACKED = new HashMap<>();

	// 禁止实例化战斗阶段运行期.
	private CombatPhaseRuntime() {
	}

	// 返回服务端实体当前阶段 id，无阶段时为空.
	public static @Nullable ResourceLocation activePhaseId(UUID targetId) {
		return ACTIVE.get(targetId);
	}

	// 在服务端即时求值并按优先级切换阶段.
	public static void evaluate(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		if (entity.isRemoved() || !entity.isAlive()) {
			return;
		}
		ensureTracked(entity);
		List<CombatPhaseDefinition> definitions = CombatPhaseRegistry.getDefinitions(entity.getType());
		if (definitions.isEmpty()) {
			if (ACTIVE.containsKey(entity.getUUID())) {
				switchPhase(entity, ACTIVE.get(entity.getUUID()), null, true);
			}
			return;
		}
		UUID targetId = entity.getUUID();
		ResourceLocation currentId = ACTIVE.get(targetId);
		CombatPhaseDefinition current = currentId == null ? null : CombatPhaseRegistry.get(entity.getType(), currentId).orElse(null);
		if (current != null && !testCondition(current.exitCondition(), entity)) {
			return;
		}
		ResourceLocation selected = null;
		for (CombatPhaseDefinition definition : definitions) {
			if (testCondition(definition.enterCondition(), entity)) {
				selected = definition.id();
				break;
			}
		}
		if (!Objects.equals(currentId, selected)) {
			switchPhase(entity, currentId, selected, true);
		}
	}

	// 手动切换阶段，空 id 表示退出当前阶段.
	public static void setPhase(LivingEntity entity, @Nullable ResourceLocation phaseId) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() == null || entity.level().isClientSide()) {
			throw new IllegalStateException("Combat phases are server-authoritative");
		}
		ensureTracked(entity);
		if (phaseId != null && CombatPhaseRegistry.get(entity.getType(), phaseId).isEmpty()) {
			throw new IllegalArgumentException("Unregistered combat phase '" + phaseId + "' for " + entity.getType());
		}
		ResourceLocation currentId = ACTIVE.get(entity.getUUID());
		if (!Objects.equals(currentId, phaseId)) {
			switchPhase(entity, currentId, phaseId, true);
		}
	}

	// 切换阶段、替换来源修正器并持久化同步.
	private static void switchPhase(LivingEntity entity, @Nullable ResourceLocation oldId,
			@Nullable ResourceLocation newId, boolean postEvent) {
		UUID targetId = entity.getUUID();
		if (oldId != null) {
			ModifierRuntime.removeSource(entity, CombatPhaseApi.modifierSourceId(oldId));
		}
		if (newId == null) {
			ACTIVE.remove(targetId);
		} else {
			CombatPhaseDefinition definition = CombatPhaseRegistry.get(entity.getType(), newId).orElse(null);
			if (definition == null) {
				ACTIVE.remove(targetId);
			} else {
				applyModifiers(entity, definition);
				ACTIVE.put(targetId, newId);
			}
		}
		persist(entity);
		ModifierRuntime.onChanged(entity);
		if (postEvent) {
			MinecraftForge.EVENT_BUS.post(new CombatPhaseChangedEvent(entity, oldId, newId));
		}
		syncNow(entity);
	}

	// 将阶段定义自带的修正器写入对应账本.
	private static void applyModifiers(LivingEntity entity, CombatPhaseDefinition definition) {
		ResourceLocation sourceId = CombatPhaseApi.modifierSourceId(definition.id());
		for (CombatPhaseModifier modifier : definition.modifiers()) {
			ModifierEntry entry = new ModifierEntry(sourceId, modifier.key(), modifier.operation(),
					modifier.value(), modifier.priority(), -1);
			switch (modifier.target()) {
				case DEFENSE:
					ModifierRuntime.defenseStore().add(entity.getUUID(), entry);
					break;
				case DAMAGE_TAKEN:
					ModifierRuntime.damageTakenStore().add(entity.getUUID(), entry);
					break;
				default:
					throw new IllegalStateException("Unknown phase modifier target " + modifier.target());
			}
		}
		ModifierRuntime.markTracked(entity);
	}

	// 安全求值阶段条件，异常时记录日志并视为不满足.
	private static boolean testCondition(CombatPhaseCondition condition, LivingEntity entity) {
		try {
			return condition.test(entity);
		} catch (RuntimeException exception) {
			SomaticsCore.LOGGER.warn("Combat phase condition threw for {}", entity.getType(), exception);
			return false;
		}
	}

	// 确保实体账本已从存档恢复并纳入 tick 跟踪.
	private static void ensureTracked(LivingEntity entity) {
		if (TRACKED.get(entity.getUUID()) != entity) {
			hydrateFromPersistent(entity);
		}
		if (!CombatPhaseRegistry.getDefinitions(entity.getType()).isEmpty() || ACTIVE.containsKey(entity.getUUID())) {
			TRACKED.put(entity.getUUID(), entity);
		}
	}

	// 从宿主 PersistentData 静默恢复阶段并重建修正器.
	public static void onEntityLoadedFromNbt(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		hydrateFromPersistent(entity);
	}

	private static void hydrateFromPersistent(LivingEntity entity) {
		UUID targetId = entity.getUUID();
		if (ACTIVE.containsKey(targetId)) {
			return;
		}
		Tag raw = entity.getPersistentData().get(PERSISTENT_KEY);
		ResourceLocation phaseId = null;
		if (raw != null && raw.getId() == Tag.TAG_STRING) {
			phaseId = ResourceLocation.tryParse(raw.getAsString());
		}
		if (phaseId == null || CombatPhaseRegistry.get(entity.getType(), phaseId).isEmpty()) {
			entity.getPersistentData().remove(PERSISTENT_KEY);
			return;
		}
		CombatPhaseDefinition definition = CombatPhaseRegistry.get(entity.getType(), phaseId).orElse(null);
		if (definition == null) {
			return;
		}
		ModifierRuntime.ensureHydrated(entity);
		ACTIVE.put(targetId, phaseId);
		TRACKED.put(targetId, entity);
		applyModifiers(entity, definition);
	}

	// 将当前阶段 id 写入宿主 PersistentData.
	private static void persist(LivingEntity entity) {
		ResourceLocation phaseId = ACTIVE.get(entity.getUUID());
		if (phaseId == null) {
			entity.getPersistentData().remove(PERSISTENT_KEY);
		} else {
			entity.getPersistentData().putString(PERSISTENT_KEY, phaseId.toString());
		}
	}

	// 向追踪客户端发送当前阶段完整快照.
	private static void syncNow(LivingEntity entity) {
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		SomaticsNetwork.sendCombatPhaseSnapshot(entity, ACTIVE.get(entity.getUUID()));
	}

	@SubscribeEvent
	// 实体加入世界时恢复阶段并发送快照.
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) {
			return;
		}
		ensureTracked(entity);
		syncNow(entity);
	}

	@SubscribeEvent
	// 玩家开始追踪时发送目标阶段快照.
	public static void onStartTracking(PlayerEvent.StartTracking event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		Entity target = event.getTarget();
		if (!(target instanceof LivingEntity host) || host.level() == null || host.level().isClientSide()) {
			return;
		}
		ensureTracked(host);
		SomaticsNetwork.sendCombatPhaseSnapshotTo(player, host, ACTIVE.get(host.getUUID()));
	}

	@SubscribeEvent
	// 玩家自身登录后补发阶段快照.
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureTracked(player);
			SomaticsNetwork.sendCombatPhaseSnapshotTo(player, player, ACTIVE.get(player.getUUID()));
		}
	}

	@SubscribeEvent
	// 玩家重生后补发空阶段快照.
	public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureTracked(player);
			SomaticsNetwork.sendCombatPhaseSnapshotTo(player, player, ACTIVE.get(player.getUUID()));
		}
	}

	@SubscribeEvent
	// 服务端 tick 末重新求值全部受跟踪实体的阶段.
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		for (LivingEntity entity : new ArrayList<>(TRACKED.values())) {
			if (entity != null && !entity.isRemoved() && entity.level() != null && !entity.level().isClientSide()) {
				evaluate(entity);
			} else if (entity != null) {
				TRACKED.remove(entity.getUUID());
			}
		}
	}

	@SubscribeEvent
	// 宿主死亡时静默清空阶段并广播空快照.
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		ResourceLocation old = ACTIVE.remove(entity.getUUID());
		if (old != null) {
			ModifierRuntime.removeSourceSilently(entity, CombatPhaseApi.modifierSourceId(old));
		}
		TRACKED.remove(entity.getUUID());
		entity.getPersistentData().remove(PERSISTENT_KEY);
		syncNow(entity);
	}

	@SubscribeEvent
	// 实体离开服务端世界时释放内存阶段账本.
	public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) {
			return;
		}
		ACTIVE.remove(entity.getUUID());
		TRACKED.remove(entity.getUUID());
	}

	@SubscribeEvent
	// 服务器停止时清空全部阶段内存账本.
	public static void onServerStopped(ServerStoppedEvent event) {
		ACTIVE.clear();
		TRACKED.clear();
	}
}