package top.matcha.somatics.api.modifier;

import java.util.List;
import java.util.Objects;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.common.modifier.ModifierClientCache;

public class ModifierQueryApi {
	// 禁止实例化只读修正器查询 API.
	private ModifierQueryApi() {
	}

	// 查询实体全部防御/耐性修正器，两端均可只读调用.
	public static List<ModifierEntry> getDefenseModifiers(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() != null && entity.level().isClientSide()) {
			return ModifierClientCache.defense(entity.getId());
		}
		return DefenseModifierApi.getModifiers(entity);
	}

	// 查询实体全部受伤修正器，两端均可只读调用.
	public static List<ModifierEntry> getDamageTakenModifiers(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		if (entity.level() != null && entity.level().isClientSide()) {
			return ModifierClientCache.damage(entity.getId());
		}
		return DamageTakenModifierApi.getModifiers(entity);
	}
}