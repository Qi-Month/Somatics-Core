package top.matcha.somatics.api.parts;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public class HitzoneApi {

	private static final HitzoneProfile EMPTY = new HitzoneProfile(Map.of());

	private HitzoneApi() {
	}

	// 返回部位定义的基础肉质表.
	public static HitzoneProfile getBaseProfile(BodyPartDefinition definition) {
		Objects.requireNonNull(definition, "definition");
		return new HitzoneProfile(definition.hitzones());
	}

	// 纯计算入口：按阶段下标与破坏/失活标记解析有效肉质表.
	public static HitzoneProfile getEffectiveProfile(BodyPartDefinition definition, int stageIndex,
													 boolean broken, boolean severed) {
		Objects.requireNonNull(definition, "definition");
		Map<ResourceLocation, Integer> merged = new LinkedHashMap<>(definition.hitzones());
		if (!severed && !definition.stages().isEmpty()) {
			int lastIndex = definition.stages().size() - 1;
			BreakStage overrideStage = null;
			if (broken) {
				BreakStage last = definition.stages().get(lastIndex);
				if (last.behavior() == BreakBehavior.BREAK) {
					overrideStage = last;
				}
			} else {
				int activeIndex = Math.max(0, Math.min(stageIndex, lastIndex));
				overrideStage = definition.stages().get(activeIndex);
			}
			if (overrideStage != null) {
				merged.putAll(overrideStage.hitzoneOverrides());
			}
		}
		return new HitzoneProfile(merged);
	}

	// 查询指定部位当前生效的肉质表（客户端读取同步快照后的状态；尚未挂载时按初始阶段处理）.
	public static HitzoneProfile getProfile(LivingEntity entity, ResourceLocation partId) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(partId, "partId");
		BodyPartDefinition definition = BodyPartRegistry.get(entity.getType(), partId).orElse(null);
		if (definition == null) {
			return EMPTY;
		}
		PartSnapshot snapshot = PartQueryApi.getState(entity, partId).orElse(null);
		if (snapshot == null) {
			return getEffectiveProfile(definition, 0, false, false);
		}
		return getEffectiveProfile(definition, snapshot.stageIndex(), snapshot.broken(), snapshot.severed());
	}

	// 查询指定部位对某伤害类型/通道的基础肉质百分比.
	public static int getBase(LivingEntity entity, ResourceLocation partId, ResourceLocation channelKey) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(partId, "partId");
		Objects.requireNonNull(channelKey, "channelKey");
		BodyPartDefinition definition = BodyPartRegistry.get(entity.getType(), partId).orElse(null);
		return definition == null ? BodyPartDefinition.DEFAULT_HITZONE : definition.hitzoneFor(channelKey);
	}

	// 查询指定部位对某伤害类型/通道的当前有效肉质百分比（含阶段覆盖）.
	public static int getEffective(LivingEntity entity, ResourceLocation partId, ResourceLocation channelKey) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(partId, "partId");
		Objects.requireNonNull(channelKey, "channelKey");
		return getProfile(entity, partId).get(channelKey);
	}
}