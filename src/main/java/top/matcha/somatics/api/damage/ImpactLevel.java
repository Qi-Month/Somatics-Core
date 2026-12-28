package top.matcha.somatics.api.damage;

/**
 * 冲击等级, 由低到高共五级；对外刻度为 1..5.
 */
public enum ImpactLevel {
    INTERRUPT,
    STAGGER,
    SIT_DOWN,
    KNOCKDOWN,
    LAUNCH;

    /**
     * 冲击等级刻度：INTERRUPT=1, STAGGER=2, SIT_DOWN=3, KNOCKDOWN=4, LAUNCH=5.
     *
     * @return 1..5 的等级数值
     */
    public int rank() {
        return ordinal() + 1;
    }
}