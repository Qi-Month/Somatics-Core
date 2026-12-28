package top.matcha.somatics.api.damage;

/**
 * 攻击方提供的弹刀输入数据（保留的跨库输入契约）.
 *
 * <p>弹刀后的攻击方反震硬直、动作与斩味消耗属于攻击动作, 归 MotionValue; 本库只保留 DEFLECTION 阶段、
 * 回执标志与事件接口, 不实现 DeflectionRuleRegistry 或攻击侧硬直表.</p>
 *
 * @param sharpnessTier    斩味等级, 必须 >= 0
 * @param ignoreDeflection 是否无视弹刀（心眼等攻击侧修正）
 */
public record DeflectionSpec(int sharpnessTier, boolean ignoreDeflection) {

    public DeflectionSpec {
        if (sharpnessTier < 0) {
            throw new IllegalArgumentException("Sharpness tier must be >= 0, got " + sharpnessTier);
        }
    }
}
