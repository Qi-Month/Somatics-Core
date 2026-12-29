package top.matcha.somatics.common.parts;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class TemporaryEntityRuntime {
	private static final String REMAINING_KEY = "somatics_core:temporary_remaining_ticks";
	private static final Map<UUID, WeakReference<Entity>> TRACKED = new HashMap<>();

	// 禁止实例化临时实体运行期.
	public TemporaryEntityRuntime() {
	}

	// 写入剩余时长并登记到服务端追踪表.
	public static void schedule(Entity entity, int lifetimeTicks) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() == null || entity.level().isClientSide()) {
			throw new IllegalStateException("Temporary despawn schedules are server-authoritative");
		}
		if (lifetimeTicks < 0) {
			throw new IllegalArgumentException("lifetimeTicks must be >= 0, got " + lifetimeTicks);
		}
		entity.getPersistentData().putInt(REMAINING_KEY, lifetimeTicks);
		synchronized (TRACKED) {
			TRACKED.put(entity.getUUID(), new WeakReference<>(entity));
		}
	}

	// 清除实体的自动移除计划与追踪记录.
	public static void cancel(Entity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() != null && !entity.level().isClientSide()) {
			entity.getPersistentData().remove(REMAINING_KEY);
		}
		synchronized (TRACKED) {
			TRACKED.remove(entity.getUUID());
		}
	}

	// 判断实体的持久数据是否包含移除计划.
	public static boolean hasSchedule(Entity entity) {
		return entity.getPersistentData().contains(REMAINING_KEY, Tag.TAG_INT);
	}

	// 读取实体剩余存活 tick，无有效计划时为空.
	public static OptionalInt getRemaining(Entity entity) {
		CompoundTag data = entity.getPersistentData();
		if (!data.contains(REMAINING_KEY, Tag.TAG_INT)) {
			return OptionalInt.empty();
		}
		return OptionalInt.of(Math.max(0, data.getInt(REMAINING_KEY)));
	}

	// 实体进入世界时恢复持久化中的移除计划.
	@SubscribeEvent
	public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
		if (event.getLevel().isClientSide()) {
			return;
		}
		Entity entity = event.getEntity();
		if (!hasSchedule(entity)) {
			return;
		}
		synchronized (TRACKED) {
			TRACKED.put(entity.getUUID(), new WeakReference<>(entity));
		}
	}

	// 实体离开世界时移除运行期追踪，保留持久化剩余时长.
	@SubscribeEvent
	public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide()) {
			return;
		}
		synchronized (TRACKED) {
			TRACKED.remove(event.getEntity().getUUID());
		}
	}

	// 每个服务端 tick 末递减已加载实体的剩余存活时长.
	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		ArrayList<Map.Entry<UUID, WeakReference<Entity>>> entries;
		synchronized (TRACKED) {
			entries = new ArrayList<>(TRACKED.entrySet());
		}
		for (Map.Entry<UUID, WeakReference<Entity>> entry : entries) {
			Entity entity = entry.getValue().get();
			if (entity == null || entity.isRemoved()) {
				removeTracked(entry.getKey(), entry.getValue());
				continue;
			}
			if (!(entity.level() instanceof ServerLevel) || !entity.isAddedToWorld()) {
				continue;
			}
			CompoundTag data = entity.getPersistentData();
			if (!data.contains(REMAINING_KEY, Tag.TAG_INT)) {
				removeTracked(entry.getKey(), entry.getValue());
				continue;
			}
			int remaining = data.getInt(REMAINING_KEY) - 1;
			if (remaining <= 0) {
				data.remove(REMAINING_KEY);
				removeTracked(entry.getKey(), entry.getValue());
				entity.discard();
			} else {
				data.putInt(REMAINING_KEY, remaining);
			}
		}
	}

	// 仅移除仍指向同一弱引用的追踪项.
	private static void removeTracked(UUID uuid, WeakReference<Entity> reference) {
		synchronized (TRACKED) {
			TRACKED.remove(uuid, reference);
		}
	}

	// 服务器停止时清空瞬态追踪表，数据保留在实体持久化中.
	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		synchronized (TRACKED) {
			TRACKED.clear();
		}
	}
}