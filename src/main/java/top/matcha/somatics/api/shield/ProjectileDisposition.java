package top.matcha.somatics.api.shield;

/**
 * 投射物被免伤屏障拦下后的处置方式.
 *
 * <p>两种方式都保证投射物判定为未击中, 并且之后不会再命中任何实体. 具体的实体操作
 * （移除实体或让其坠落）由后续接入的投射物执行层完成, 本库只给出处置决定.</p>
 */
public enum ProjectileDisposition {
    /** 直接移除（kill）投射物. */
    KILL,
    /** 让投射物失去命中效果并坠落至地面. */
    DROP
}