package top.matcha.somatics.api.shield;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.common.shield.ShieldClientCache;

public class ShieldQueryApi {
	// 禁止实例化只读护盾查询 API.
	private ShieldQueryApi() {
	}

	// 查询目标当前护盾，客户端读取同步缓存.
	public static Optional<ShieldState> getShield(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() != null && entity.level().isClientSide()) {
			return Optional.ofNullable(ShieldClientCache.get(entity.getId()));
		}
		return DamageShieldApi.getShield(entity);
	}

	// 查询目标全部护盾快照（单层模型下为 0 或 1 条）.
	public static List<ShieldState> getShields(LivingEntity entity) {
		return getShield(entity).map(List::of).orElseGet(List::of);
	}

	// 判断目标当前是否持有护盾.
	public static boolean hasShield(LivingEntity entity) {
		return getShield(entity).isPresent();
	}

	// 查询指定来源耐久护盾的剩余耐久，客户端仅返回缓存值.
	public static OptionalDouble getRemaining(LivingEntity entity, net.minecraft.resources.ResourceLocation sourceId) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(sourceId, "sourceId");
		if (entity.level() != null && entity.level().isClientSide()) {
			ShieldState state = ShieldClientCache.get(entity.getId());
			if (state instanceof DurabilityShieldState durability && state.sourceId().equals(sourceId)) {
				return OptionalDouble.of(durability.remainingDurability());
			}
			return OptionalDouble.empty();
		}
		return DamageShieldApi.getRemaining(entity, sourceId);
	}
}