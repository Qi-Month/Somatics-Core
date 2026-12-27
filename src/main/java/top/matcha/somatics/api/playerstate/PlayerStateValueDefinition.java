package top.matcha.somatics.api.playerstate;

/**
 * 一个玩家状态值的不可变注册定义：初始值与基础上限（均为整数）.
 *
 * <p>约束：{@code baseMax >= 0} 且 {@code 0 <= initialValue <= baseMax}。
 * 消耗与恢复规则不属于注册定义, 由使用端在实际改变数值时通过运行期 API 填写；
 * 有效上限的临时固定值/百分比修正由后续的修正器统一结算, 此处只登记基础上限。</p>
 *
 * @param initialValue 初始值, 0..baseMax
 * @param baseMax      基础上限, >= 0
 */
public record PlayerStateValueDefinition(int initialValue, int baseMax) {

    public PlayerStateValueDefinition {
        if (baseMax < 0) {
            throw new IllegalArgumentException("Player state value baseMax must be >= 0, got " + baseMax);
        }
        if (initialValue < 0 || initialValue > baseMax) {
            throw new IllegalArgumentException("Player state value initialValue must be within 0.." + baseMax + ", got " + initialValue);
        }
    }
}
