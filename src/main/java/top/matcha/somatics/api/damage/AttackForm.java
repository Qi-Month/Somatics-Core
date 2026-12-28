package top.matcha.somatics.api.damage;

/**
 * 攻击的投递形态, 供护盾等按攻击形态筛选的受击侧机制使用.
 *
 * <p>由攻击方（MotionValue）或原版伤害适配器在构造伤害包时填写. 旧构造与纯数值自检
 * 未指定形态时使用 {@link #UNSPECIFIED}; 该值不会匹配任何显式要求某形态的筛选条件.</p>
 */
public enum AttackForm {
    /** 近战判定命中. */
    MELEE,
    /** 飞行投射物命中（箭矢, 子弹等）. */
    PROJECTILE,
    /** 范围或环境效果命中. */
    AREA,
    /** 其它形态. */
    OTHER,
    /** 未指定形态（旧构造与纯数值自检的缺省值）. */
    UNSPECIFIED
}