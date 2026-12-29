package top.matcha.somatics.common.shield;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.shield.DurabilityShieldSpec;
import top.matcha.somatics.api.shield.DurabilityShieldState;
import top.matcha.somatics.api.shield.ImmunityShieldState;
import top.matcha.somatics.api.shield.ShieldExpiredEvent;
import top.matcha.somatics.api.shield.ShieldSpec;
import top.matcha.somatics.api.shield.ShieldState;
import top.matcha.somatics.api.shield.ShieldTemplate;
import top.matcha.somatics.api.shield.ShieldTemplateRegistry;
import top.matcha.somatics.common.network.SomaticsNetwork;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ShieldRuntime {
	public static final String PERSISTENT_KEY = "somatics_core:shield";
	private static final ShieldStore STORE = new ShieldStore();
	private static final Map<UUID, LivingEntity> TRACKED = new HashMap<>();

	// 返回护盾账本.
	public static ShieldStore store() {
		return STORE;
	}

	// 在修改账本前确保实体护盾已从存档恢复.
	public static void ensureHydrated(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (TRACKED.get(entity.getUUID()) != entity) {
			hydrateFromPersistent(entity);
		}
	}

	// 添加模板护盾并发布创建事件与同步.
	public static void addTemplateShield(LivingEntity target, ResourceLocation templateId,
			ResourceLocation sourceId, @Nullable Integer durationTicks) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(templateId, "templateId");
		Objects.requireNonNull(sourceId, "sourceId");
		ensureHydrated(target);
		ShieldTemplate template = ShieldTemplateRegistry.get(templateId).orElseThrow(() -> {
			return new IllegalArgumentException("Unregistered shield template id '" + templateId + "'");
		});
		ShieldSpec spec = durationTicks == null ? template.create(sourceId) : template.create(sourceId, durationTicks);
		STORE.add(target.getUUID(), spec, templateId);
		MinecraftForge.EVENT_BUS.post(new top.matcha.somatics.api.shield.ShieldCreatedEvent(target, spec));
		onChanged(target);
	}

	// 账本变化后刷新跟踪、持久化并发送完整快照.
	public static void onChanged(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		if (target.level() == null || target.level().isClientSide()) {
			return;
		}
		UUID targetId = target.getUUID();
		if (STORE.has(targetId)) {
			TRACKED.put(targetId, target);
		} else {
			TRACKED.remove(targetId);
		}
		persist(target);
		syncNow(target);
	}

	// 从宿主 PersistentData 恢复模板护盾，缺失模板或非法数据时丢弃.
	public static void onEntityLoadedFromNbt(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		hydrateFromPersistent(entity);
	}

	// 将持久化记录重建为只读护盾状态.
	public static @Nullable ShieldState restoreState(ShieldNbt.PersistedShield data) {
		ShieldTemplate template = ShieldTemplateRegistry.get(data.templateId()).orElse(null);
		if (template == null) {
			return null;
		}
		ShieldSpec spec = template.create(data.sourceId(), data.remainingTicks());
		if (spec instanceof DurabilityShieldSpec durability) {
			if (data.remainingDurability() <= 0.0D || data.remainingDurability() > durability.maxDurability()) {
				return null;
			}
			return new DurabilityShieldState(durability, data.remainingTicks(), data.remainingDurability());
		}
		return new ImmunityShieldState((top.matcha.somatics.api.shield.ImmunityShieldSpec) spec, data.remainingTicks());
	}

	// 构造当前护盾的持久化标签，无模板可持久化时返回空标签.
	public static CompoundTag snapshotTag(LivingEntity entity) {
		ShieldState state = STORE.get(entity.getUUID()).orElse(null);
		ResourceLocation templateId = STORE.getTemplateId(entity.getUUID());
		if (state == null || templateId == null) {
			return new CompoundTag();
		}
		double remaining = state instanceof DurabilityShieldState durability
				? durability.remainingDurability() : 0.0D;
		return ShieldNbt.write(templateId, state.sourceId(), state.remainingTicks(), remaining);
	}

	private static void hydrateFromPersistent(LivingEntity entity) {
		UUID targetId = entity.getUUID();
		STORE.clearTarget(targetId);
		CompoundTag persistent = entity.getPersistentData();
		CompoundTag root = persistent.getCompound(PERSISTENT_KEY);
		ShieldNbt.PersistedShield data = ShieldNbt.read(root);
		boolean restored = false;
		if (data != null) {
			ShieldTemplate template = ShieldTemplateRegistry.get(data.templateId()).orElse(null);
			ShieldState state = restoreState(data);
			if (template != null && state != null) {
				double remaining = state instanceof DurabilityShieldState durability
						? durability.remainingDurability() : 0.0D;
				ShieldSpec spec = template.create(data.sourceId(), data.remainingTicks());
				STORE.restore(targetId, spec, data.remainingTicks(), remaining, data.templateId());
				TRACKED.put(targetId, entity);
				restored = true;
			}
		}
		if (!restored) {
			TRACKED.remove(targetId);
			if (persistent.contains(PERSISTENT_KEY)) {
				persistent.remove(PERSISTENT_KEY);
			}
		}
	}

	private static void persist(LivingEntity entity) {
		CompoundTag persistent = entity.getPersistentData();
		CompoundTag tag = snapshotTag(entity);
		if (tag.isEmpty()) {
			if (persistent.contains(PERSISTENT_KEY)) {
				persistent.remove(PERSISTENT_KEY);
			}
		} else {
			persistent.put(PERSISTENT_KEY, tag);
		}
	}

	private static void syncNow(LivingEntity entity) {
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		SomaticsNetwork.sendShieldSnapshot(entity, snapshotTag(entity));
	}

	@SubscribeEvent
	// 服务端 tick 结束时推进护盾到期计时并持久化变化.
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		List<ShieldStore.ExpiredShield> expired = STORE.tick();
		for (ShieldStore.ExpiredShield record : expired) {
			MinecraftForge.EVENT_BUS.post(new ShieldExpiredEvent(record.targetId(), record.spec()));
			LivingEntity entity = TRACKED.remove(record.targetId());
			if (entity != null && entity.level() != null && !entity.level().isClientSide()) {
				persist(entity);
				syncNow(entity);
			}
		}
		for (LivingEntity entity : new ArrayList<>(TRACKED.values())) {
			if (entity == null || entity.isRemoved() || entity.level() == null || entity.level().isClientSide()) {
				continue;
			}
			if (STORE.has(entity.getUUID())) {
				persist(entity);
			} else {
				TRACKED.remove(entity.getUUID());
			}
		}
	}

	@SubscribeEvent
	// 实体加入世界时恢复护盾并发送完整快照.
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity entity)) {
			return;
		}
		ensureHydrated(entity);
		syncNow(entity);
	}

	@SubscribeEvent
	// 玩家开始追踪宿主时发送其护盾快照.
	public static void onStartTracking(PlayerEvent.StartTracking event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		Entity target = event.getTarget();
		if (!(target instanceof LivingEntity host) || host.level() == null || host.level().isClientSide()) {
			return;
		}
		ensureHydrated(host);
		SomaticsNetwork.sendShieldSnapshotTo(player, host, snapshotTag(host));
	}

	@SubscribeEvent
	// 玩家自身登录后补发护盾快照.
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureHydrated(player);
			SomaticsNetwork.sendShieldSnapshotTo(player, player, snapshotTag(player));
		}
	}

	@SubscribeEvent
	// 玩家重生后补发空或当前护盾快照.
	public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			ensureHydrated(player);
			SomaticsNetwork.sendShieldSnapshotTo(player, player, snapshotTag(player));
		}
	}

	@SubscribeEvent
	// 宿主死亡时立即静默清空其护盾（不发布到期/打碎事件）.
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		STORE.clearTarget(entity.getUUID());
		TRACKED.remove(entity.getUUID());
		entity.getPersistentData().remove(PERSISTENT_KEY);
		syncNow(entity);
	}

	@SubscribeEvent
	// 实体离开服务端世界时释放内存护盾并保留持久化数据.
	public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide()) {
			return;
		}
		if (!(event.getEntity() instanceof LivingEntity living)) {
			return;
		}
		STORE.clearTarget(living.getUUID());
		TRACKED.remove(living.getUUID());
	}

	@SubscribeEvent
	// 服务器停止时清空全部护盾与跟踪表.
	public static void onServerStopped(ServerStoppedEvent event) {
		STORE.clearAll();
		TRACKED.clear();
	}
}