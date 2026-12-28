package top.matcha.somatics.api.damage;

/**
 * 受击结算结果种类.
 */
public enum ResolutionOutcome {
    /** 正常结算（无世界提交的纯管线结果, 或耐久护盾命中）; 是否发生副作用见 invalidated 与 shield* 字段. */
    SETTLED,
    /** 预览：只返回若执行的预测结果, 不改状态, 不登记去重, 不发布事件. */
    PREVIEW,
    /** 被可取消事件取消. */
    CANCELLED,
    /** 同 tick 同去重键/目标/范围的重复提交. */
    DUPLICATE,
    /** 目标不存在, 已移除或已死亡等不可用情形. */
    TARGET_UNAVAILABLE,
    /** 免伤屏障整击无效（或全通道 IGNORE_SHIELD 的显式护盾命中不结算到护盾）. */
    INVALIDATED
}