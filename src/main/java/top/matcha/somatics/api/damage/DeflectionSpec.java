package top.matcha.somatics.api.damage;

/**
 * 攻击方提供的弹刀输入数据.
 *
 * @param sharpnessTier    斩味等级, 必须 >= 0；具体等级数与阈值由使用方注册到弹刀规则表
 * @param ignoreDeflection 是否无视弹刀（心眼等攻击侧修正）
 */
public record DeflectionSpec(int sharpnessTier, boolean ignoreDeflection) {

    public DeflectionSpec {
        if (sharpnessTier < 0) {
            throw new IllegalArgumentException("Sharpness tier must be >= 0, got " + sharpnessTier);
        }
    }
}
