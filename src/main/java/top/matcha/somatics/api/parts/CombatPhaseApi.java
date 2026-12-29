package top.matcha.somatics.api.parts;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.client.ClientCombatPhaseCache;
import top.matcha.somatics.common.parts.CombatPhaseRuntime;

public class CombatPhaseApi {
	// 禁止实例化战斗阶段 API.
	private CombatPhaseApi() {
	}

	// 为实体类型登记阶段定义.
	public static void register(EntityType<?> type, CombatPhaseDefinition... definitions) {
		CombatPhaseRegistry.register(type, definitions);
	}

	// 返回某实体类型的全部阶段定义，按优先级降序.
	public static List<CombatPhaseDefinition> getDefinitions(EntityType<?> type) {
		return CombatPhaseRegistry.getDefinitions(type);
	}

	// 查询实体当前阶段，客户端读取同步缓存、服务端读取权威账本.
	public static Optional<ResourceLocation> getPhase(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() != null && entity.level().isClientSide()) {
			return Optional.ofNullable(ClientCombatPhaseCache.get(entity.getId()));
		}
		return Optional.ofNullable(CombatPhaseRuntime.activePhaseId(entity.getUUID()));
	}

	// 判断实体当前是否处于指定阶段.
	public static boolean isInPhase(LivingEntity entity, ResourceLocation phaseId) {
		Objects.requireNonNull(phaseId, "phaseId");
		return getPhase(entity).map((current) -> {
			return current.equals(phaseId);
		}).orElse(false);
	}

	// 在服务端立即重新求值阶段条件.
	public static void refresh(LivingEntity entity) {
		CombatPhaseRuntime.evaluate(entity);
	}

	// 在服务端手动切换阶段，空 id 表示清除阶段.
	public static void setPhase(LivingEntity entity, @Nullable ResourceLocation phaseId) {
		CombatPhaseRuntime.setPhase(entity, phaseId);
	}

	// 返回某阶段写入修正器时使用的内部来源 id.
	public static ResourceLocation modifierSourceId(ResourceLocation phaseId) {
		Objects.requireNonNull(phaseId, "phaseId");
		return ResourceLocation.fromNamespaceAndPath(SomaticsCore.MODID,
				"combat_phase/" + phaseId.getNamespace() + "/" + phaseId.getPath());
	}
}