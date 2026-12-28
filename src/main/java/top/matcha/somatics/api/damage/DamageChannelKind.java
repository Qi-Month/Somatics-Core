package top.matcha.somatics.api.damage;

/**
 * 伤害通道的减伤算法类别.
 */
public enum DamageChannelKind {
    /**
     * 物理通道：受肉质与防御力影响, 不受属性耐性影响.
     */
    PHYSICAL,
    /**
     * 属性通道：受属性吸收与属性耐性影响, 不受防御力影响.
     */
    ELEMENTAL
}
