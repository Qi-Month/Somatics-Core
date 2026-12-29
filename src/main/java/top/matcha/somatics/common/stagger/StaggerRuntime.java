package top.matcha.somatics.common.stagger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.stagger.StaggerResolution;
import top.matcha.somatics.api.stagger.StaggerState;
import top.matcha.somatics.common.network.SomaticsNetwork;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class StaggerRuntime {

	public static final ResourceLocation DAMAGE_SOURCE = SomaticsCore.loadResource("damage");

	private static final StaggerStore STORE = new StaggerStore();
	private static final Map<UUID, LivingEntity> TRACKED = new HashMap<>();

	private StaggerRuntime() {
	}

	// 返回服务端硬直账本.
	public static StaggerStore store() {
		return STORE;
	}

	// 提交一个已计算硬直结果：有效击退冲量叠加一次到当前速度, 硬直条目写入账本并同步.
	public static Optional<StaggerState> commit(LivingEntity target, ResourceLocation sourceId,
												StaggerResolution resolution) {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(resolution, "resolution");
		if (target.level() == null || target.level().isClientSide() || target.isRemoved() || !target.isAlive()) {
			return Optional.empty();
		}
		if (!resolution.applied()) {
			return Optional.empty();
		}
		if (resolution.knockbackEffective()) {
			target.setDeltaMovement(target.getDeltaMovement().add(resolution.knockback()));
			target.hasImpulse = true;
			target.hurtMarked = true;
		}
		if (!resolution.hardStagger()) {
			return Optional.empty();
		}
		Optional<StaggerState> submitted = STORE.submit(target.getUUID(), sourceId, resolution);
		if (submitted.isPresent()) {
			TRACKED.put(target.getUUID(), target);
			if (target.isUsingItem()) {
				target.stopUsingItem();
			}
			syncNow(target);
		}
		return submitted;
	}

	// 目标是否存在任何生效硬直（仅服务端权威账本）.
	public static boolean isStaggered(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		return STORE.has(target.getUUID());
	}

	// 硬直期间是否应阻止该生物的基线 AI 与移动输入.
	public static boolean isImmobilized(LivingEntity entity) {
		if (entity == null || entity.level() == null || entity.level().isClientSide()) {
			return false;
		}
		return STORE.has(entity.getUUID());
	}

	// 硬直期间是否阻止生物通过原版近战发起新的伤害攻击.
	public static boolean blocksMobAttack(Mob mob) {
		return isImmobilized(mob);
	}

	// 查询目标当前全部活跃硬直的不可变有序快照（服务端）.
	public static List<StaggerState> active(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		return STORE.snapshot(target.getUUID());
	}

	// 查询目标当前主导硬直（服务端）.
	public static Optional<StaggerState> dominant(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		return STORE.dominant(target.getUUID());
	}

	// 清除目标全部硬直并同步空快照；返回移除数量.
	public static int clearTarget(LivingEntity target) {
		Objects.requireNonNull(target, "target");
		int removed = STORE.clearTarget(target.getUUID());
		TRACKED.remove(target.getUUID());
		syncNow(target);
		return removed;
	}

	// 清除目标上指定来源的全部硬直并同步；返回移除数量.
	public static int clearBySource(LivingEntity target, ResourceLocation sourceId) {
		Objects.requireNonNull(target, "sourceId");
		int removed = STORE.clearBySource(target.getUUID(), sourceId);
		if (STORE.has(target.getUUID())) {
			TRACKED.put(target.getUUID(), target);
		} else {
			TRACKED.remove(target.getUUID());
		}
		if (removed > 0) {
			syncNow(target);
		}
		return removed;
	}

	@SubscribeEvent
	// 服务端 tick 末推进所有硬直计时：到 0 的条目移除, 有变化的实体发送完整快照.
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		List<UUID> changed = STORE.tick();
		for (UUID targetId : changed) {
			LivingEntity entity = TRACKED.get(targetId);
			if (entity == null || entity.isRemoved() || !entity.isAlive()) {
				STORE.clearTarget(targetId);
				TRACKED.remove(targetId);
				continue;
			}
			syncNow(entity);
			if (!STORE.has(targetId)) {
				TRACKED.remove(targetId);
			}
		}
	}

	@SubscribeEvent
	// 宿主死亡时立即静默清空硬直并广播空快照.
	public static void onLivingDeath(LivingDeathEvent event) {
		LivingEntity entity = event.getEntity();
		if (entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		if (STORE.clearTarget(entity.getUUID()) > 0) {
			TRACKED.remove(entity.getUUID());
			syncNow(entity);
		}
	}

	@SubscribeEvent
	// 实体离开服务端世界时清理内存硬直记录.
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
	// 服务器停止时清空全部硬直与跟踪.
	public static void onServerStopped(ServerStoppedEvent event) {
		STORE.clearAll();
		TRACKED.clear();
	}

	@SubscribeEvent
	// 客户端开始追踪目标时发送完整硬直快照（含空快照以覆盖旧缓存）.
	public static void onStartTracking(PlayerEvent.StartTracking event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) {
			return;
		}
		Entity target = event.getTarget();
		if (!(target instanceof LivingEntity host) || host.level() == null || host.level().isClientSide()) {
			return;
		}
		SomaticsNetwork.sendStaggerSnapshotTo(player, host, STORE.snapshot(host.getUUID()));
	}

	@SubscribeEvent
	// 玩家自身登录后补发完整硬直快照.
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			SomaticsNetwork.sendStaggerSnapshotTo(player, player, STORE.snapshot(player.getUUID()));
		}
	}

	@SubscribeEvent
	// 玩家重生后向自身补发空/当前快照.
	public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) {
			SomaticsNetwork.sendStaggerSnapshotTo(player, player, STORE.snapshot(player.getUUID()));
		}
	}

	@SubscribeEvent
	// 硬直期间阻止玩家/生物开始新的原版物品使用.
	public static void onItemUseStart(LivingEntityUseItemEvent.Start event) {
		if (isImmobilized(event.getEntity())) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent
	// 硬直期间阻止玩家发起原版近战攻击.
	public static void onAttackEntity(AttackEntityEvent event) {
		Player player = event.getEntity();
		if (isImmobilized(player)) {
			event.setCanceled(true);
		}
	}

	private static void syncNow(LivingEntity entity) {
		if (entity == null || entity.level() == null || entity.level().isClientSide()) {
			return;
		}
		SomaticsNetwork.sendStaggerSnapshot(entity, STORE.snapshot(entity.getUUID()));
	}
}