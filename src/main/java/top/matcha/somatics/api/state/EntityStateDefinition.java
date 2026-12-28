package top.matcha.somatics.api.state;

/**
 * 一个实体状态的不可变注册定义：只登记默认持续时长, 不承载激活/退出/tick 回调或其他使用方逻辑.
 *
 * <p>时长取值规则：{@code -1} 表示永久, {@code 0} 与 {@code 1} 都在当前服务端 tick 末到期,
 * {@code N >= 1} 共生效 N 个服务端 tick；小于 {@code -1} 的值非法.</p>
 *
 * @param defaultDurationTicks 未显式给出时长时使用的默认时长（-1 或非负整数）
 */
public record EntityStateDefinition(int defaultDurationTicks) {

    public EntityStateDefinition {
        validateDuration(defaultDurationTicks);
    }

    /**
     * 校验并返回一个合法时长.
     *
     * @param durationTicks -1（永久）或非负整数
     * @return 原样返回的 durationTicks
     * @throws IllegalArgumentException durationTicks 小于 -1
     */
    public static int validateDuration(int durationTicks) {
        if (durationTicks < -1) {
            throw new IllegalArgumentException("Entity state duration must be -1 (permanent) or >= 0, got " + durationTicks);
        }
        return durationTicks;
    }

    /**
     * 判断该定义是否为永久状态.
     *
     * @return 默认时长为 -1 时返回 true
     */
    public boolean isPermanent() {
        return defaultDurationTicks == -1;
    }
}