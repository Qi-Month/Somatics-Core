package top.matcha.somatics.api.state;

/**
 * 实体状态退出原因, 仅在发布 {@link EntityStateExitedEvent} 时使用.
 *
 * <p>死亡、销毁、离开世界、停服、读档过滤等内部静默清理不发布退出事件, 因此不属于本枚举.</p>
 */
public enum StateExitReason {

    /**
     * 服务端 tick 末倒计时归零, 由本库自动移除.
     */
    DURATION_EXPIRED,

    /**
     * 通过公开 API remove/clear 移除.
     */
    REMOVED_BY_API
}