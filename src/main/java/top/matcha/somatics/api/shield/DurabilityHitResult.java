package top.matcha.somatics.api.shield;

/**
 * 一次命中作用于耐久护盾部位后的结果.
 *
 * <p>伤害只作用于护盾耐久池：{@code damageApplied} 为实际扣除的耐久, 超额部分计入 {@code overkill}
 * 且不会转嫁到本体血量或本体部位（护盾是独立部位）; 耐久归零时 {@code broken=true} 且
 * {@code remainingDurability=0}.</p>
 *
 * @param damageApplied       实际扣除的护盾耐久
 * @param overkill            超出剩余耐久, 不转嫁给本体的过量伤害
 * @param remainingDurability 命中后的剩余耐久
 * @param broken              本次命中是否把护盾打碎（剩余耐久归零）
 */
public record DurabilityHitResult(double damageApplied,
                                  double overkill,
                                  double remainingDurability,
                                  boolean broken) {

    public DurabilityHitResult {
        requireNonNegativeFinite(damageApplied, "damageApplied");
        requireNonNegativeFinite(overkill, "overkill");
        requireNonNegativeFinite(remainingDurability, "remainingDurability");
        if (broken != (remainingDurability == 0.0D)) {
            throw new IllegalArgumentException("broken must be true exactly when remainingDurability is 0");
        }
        if (broken && damageApplied <= 0.0D) {
            throw new IllegalArgumentException("Broken result must have positive damageApplied");
        }
    }

    private static void requireNonNegativeFinite(double value, String name) {
        if (!Double.isFinite(value) || value < 0.0D) {
            throw new IllegalArgumentException(name + " must be finite and >= 0, got " + value);
        }
    }
}