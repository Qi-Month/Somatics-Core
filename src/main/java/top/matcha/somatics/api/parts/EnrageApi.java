package top.matcha.somatics.api.parts;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import top.matcha.somatics.SomaticsCore;

public class EnrageApi {
	public static final ResourceLocation ENRAGED_PHASE = SomaticsCore.loadResource("enraged");

	// 禁止实例化愤怒查询封装.
	private EnrageApi() {
	}

	// 判断实体当前是否处于登记的愤怒阶段.
	public static boolean isEnraged(LivingEntity entity) {
		Objects.requireNonNull(entity, "entity");
		return CombatPhaseApi.isInPhase(entity, ENRAGED_PHASE);
	}

	// 返回实体当前阶段 id，未处于任何阶段时为空.
	public static Optional<ResourceLocation> getPhase(LivingEntity entity) {
		return CombatPhaseApi.getPhase(entity);
	}

	// 在服务端立即重新求值阶段条件.
	public static void refresh(LivingEntity entity) {
		CombatPhaseApi.refresh(entity);
	}
}