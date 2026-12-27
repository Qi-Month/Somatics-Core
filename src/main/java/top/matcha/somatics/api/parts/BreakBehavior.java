package top.matcha.somatics.api.parts;

/**
 * 部位阶段耗尽时的破坏行为。
 */
public enum BreakBehavior {
    /**
     * 部位破坏：碰撞箱保留, 后续命中照扣总血.
     */
    BREAK,
    /**
     * 部位切断：部位失活, 近战与投射物不再命中.
     */
    SEVER
}
