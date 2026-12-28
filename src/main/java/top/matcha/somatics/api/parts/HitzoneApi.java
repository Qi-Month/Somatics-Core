package top.matcha.somatics.api.parts;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * 部位受击数值表（肉质与属性吸收）的只读查询 API.
 *
 * <p>{@code getBase} 只读取部位定义的基础表；{@code getEffective}/{@code getProfile} 读取
 * 当前阶段与破坏状态生效后的表: 当前阶段的 {@link BreakStage#hitzoneOverrides()} 覆盖基础表,
 * 未覆盖的键回退基础表；完全破坏且最后阶段为 {@link BreakBehavior#BREAK} 时继续沿用最后阶段的覆盖表,
 * 失活（SEVER）或无阶段时只使用基础表. 未注册部位返回默认 100/空表. 不提供任意动态改表接口.</p>
 */
public final class HitzoneApi {

    private static final HitzoneProfile EMPTY = new HitzoneProfile(Map.of());

    private HitzoneApi() {
    }

    /**
     * 返回部位定义的基础肉质表.
     *
     * @param definition 部位定义
     * @return 基础表副本
     */
    public static HitzoneProfile getBaseProfile(BodyPartDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        return new HitzoneProfile(definition.hitzones());
    }

    /**
     * 纯计算入口：按阶段下标与破坏/失活标记解析有效肉质表.
     *
     * @param definition 部位定义
     * @param stageIndex 当前阶段下标；未破坏时夹到可用阶段范围
     * @param broken     是否完全破坏
     * @param severed    是否已失活（SEVER）；为 true 时忽略阶段覆盖
     * @return 覆盖基础表后的有效表
     */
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

    /**
     * 查询指定部位当前生效的肉质表（客户端读取同步快照后的状态；尚未挂载时按初始阶段处理）.
     *
     * @param entity 宿主实体
     * @param partId 部位 id
     * @return 当前有效表；未注册该部位时返回空表（查询任意通道均为默认 100）
     */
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

    /**
     * 查询指定部位对某伤害类型/通道的基础肉质百分比.
     *
     * @param entity     宿主实体
     * @param partId     部位 id
     * @param channelKey 伤害类型/通道标签
     * @return 基础表数值；未配置或部位未注册时返回默认 100
     */
    public static int getBase(LivingEntity entity, ResourceLocation partId, ResourceLocation channelKey) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(partId, "partId");
        Objects.requireNonNull(channelKey, "channelKey");
        BodyPartDefinition definition = BodyPartRegistry.get(entity.getType(), partId).orElse(null);
        return definition == null ? BodyPartDefinition.DEFAULT_HITZONE : definition.hitzoneFor(channelKey);
    }

    /**
     * 查询指定部位对某伤害类型/通道的当前有效肉质百分比（含阶段覆盖）.
     *
     * @param entity     宿主实体
     * @param partId     部位 id
     * @param channelKey 伤害类型/通道标签
     * @return 有效表数值；未配置或部位未注册时返回默认 100
     */
    public static int getEffective(LivingEntity entity, ResourceLocation partId, ResourceLocation channelKey) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(partId, "partId");
        Objects.requireNonNull(channelKey, "channelKey");
        return getProfile(entity, partId).get(channelKey);
    }
}
