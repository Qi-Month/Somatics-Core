package top.matcha.somatics.api.damage;

/**
 * 伤害通道标志, 控制该通道参与哪些减伤/护盾步骤.
 */
public enum DamageFlag {
    /**
     * 跳过该通道的肉质/属性吸收倍率.
     */
    IGNORE_HITZONE,
    /**
     * 跳过防御力倍率（仅对物理通道有意义）.
     */
    IGNORE_DEFENSE,
    /**
     * 跳过属性耐性倍率（仅对属性通道有意义）.
     */
    IGNORE_RESISTANCE,
    /**
     * 跳过护盾吸收.
     */
    IGNORE_SHIELD,
    /**
     * 固定伤害：rawDamage 即基数, 跳过肉质, 防御与耐性.
     */
    FIXED,
    /**
     * 百分比总血伤害：rawDamage 为百分比点数, 基数=目标最大生命×rawDamage/100, 跳过肉质, 防御与耐性.
     */
    PERCENT_MAX_HEALTH
}
