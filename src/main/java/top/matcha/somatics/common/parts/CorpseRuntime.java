package top.matcha.somatics.common.parts;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.parts.CarveApi;
import top.matcha.somatics.api.parts.CorpseRegistry;
import top.matcha.somatics.api.parts.CorpseSpawner;
import top.matcha.somatics.api.parts.TemporaryEntityApi;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CorpseRuntime {
	private static final Map<java.util.UUID, PendingCorpse> PENDING = new HashMap<>();

	// 禁止实例化遗体运行期.
	private CorpseRuntime() {
	}

	// 宿主死亡时延后登记遗体，等待 PART_BREAK 完成.
	public static void queueDeath(LivingEntity host, DamageSource source) {
		Objects.requireNonNull(host, "host");
		if (host.level() == null || host.level().isClientSide()) {
			return;
		}
		if (CorpseRegistry.get(host.getType()).isEmpty()) {
			return;
		}
		PENDING.put(host.getUUID(), new PendingCorpse(host, source, host.position()));
	}

	// 在破坏后处理结束时生成已登记的遗体.
	public static void flushDeferred(LivingEntity host) {
		PendingCorpse pending = PENDING.remove(host.getUUID());
		if (pending == null) {
			return;
		}
		spawn(pending);
	}

	// 服务端 tick 末兜底生成非管线路径登记的遗体.
	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		if (PENDING.isEmpty()) {
			return;
		}
		for (PendingCorpse pending : new java.util.ArrayList<>(PENDING.values())) {
			PENDING.remove(pending.host.getUUID());
			spawn(pending);
		}
	}

	// 调用使用方生成回调并初始化遗体剥取数据.
	private static void spawn(PendingCorpse pending) {
		LivingEntity host = pending.host;
		if (!(host.level() instanceof ServerLevel level)) {
			return;
		}
		CorpseSpawner spawner = CorpseRegistry.get(host.getType()).orElse(null);
		if (spawner == null) {
			return;
		}
		try {
			Entity corpse = spawner.spawn(level, host, pending.source, pending.position);
			if (corpse == null) {
				return;
			}
			if (!corpse.isAddedToWorld()) {
				corpse.moveTo(pending.position.x, pending.position.y, pending.position.z, host.getYRot(), host.getXRot());
				level.addFreshEntity(corpse);
			}
			initializeCorpse(corpse, host.getType());
			int lifetime = CorpseRegistry.getLifetimeTicks(host.getType()).orElse(CorpseRegistry.DEFAULT_LIFETIME_TICKS);
			TemporaryEntityApi.scheduleDespawn(corpse, lifetime);
		} catch (RuntimeException exception) {
			SomaticsCore.LOGGER.warn("Failed to spawn corpse for {}", host.getType(), exception);
		}
	}

	// 写入遗体原实体类型与初始已剥取次数.
	private static void initializeCorpse(Entity corpse, EntityType<?> sourceType) {
		ResourceLocation typeId = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(sourceType);
		if (typeId == null) {
			return;
		}
		CompoundTag data = corpse.getPersistentData();
		data.putString(CarveApi.CORPSE_SOURCE_KEY, typeId.toString());
		data.putInt(CarveApi.CARVES_USED_KEY, 0);
	}

	@SubscribeEvent
	// 服务器停止时清理待生成遗体记录.
	public static void onServerStopped(ServerStoppedEvent event) {
		PENDING.clear();
	}

	private static class PendingCorpse {
		private final LivingEntity host;
		private final DamageSource source;
		private final Vec3 position;

		private PendingCorpse(LivingEntity host, DamageSource source, Vec3 position) {
			this.host = host;
			this.source = source;
			this.position = position;
		}
	}
}