package top.matcha.somatics.api.damage;

public enum ImpactLevel {
	INTERRUPT,
	STAGGER,
	SIT_DOWN,
	KNOCKDOWN,
	LAUNCH;

	// 冲击等级刻度：INTERRUPT=1, STAGGER=2, SIT_DOWN=3,…
	public int rank() {
		return ordinal() + 1;
	}
}