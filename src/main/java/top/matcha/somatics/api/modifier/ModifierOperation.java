package top.matcha.somatics.api.modifier;

/**
 * 修正器对当前值 x 的运算方式.
 *
 * <p>{@link #FIXED} 为固定加减, {@link #PERCENT} 为按百分比缩放（value=20 表示 x 乘以 1.20）,
 * {@link #MULTIPLY} 为直接乘系数, {@link #OVERRIDE} 为直接改写为 value. 修正器数值本身只要求有限,
 * 允许负值；范围夹取由防御/耐性链或伤害链调用方负责.</p>
 */
public enum ModifierOperation {
    /** 固定值加减：x = x + value. */
    FIXED,
    /** 百分比加减：x = x * (1 + value / 100). */
    PERCENT,
    /** 乘算系数：x = x * value. */
    MULTIPLY,
    /** 覆盖：x = value. */
    OVERRIDE;

    /**
     * 对当前值应用本运算.
     *
     * @param currentValue  当前值
     * @param modifierValue 修正器携带的数值
     * @return 运算后的值（不做范围夹取）
     */
    public double apply(double currentValue, double modifierValue) {
        switch (this) {
            case FIXED:
                return currentValue + modifierValue;
            case PERCENT:
                return currentValue * (1.0D + modifierValue / 100.0D);
            case MULTIPLY:
                return currentValue * modifierValue;
            case OVERRIDE:
                return modifierValue;
            default:
                throw new IllegalStateException("Unsupported modifier operation: " + this);
        }
    }
}