package top.matcha.somatics.api.modifier;

public enum ModifierOperation {

	FIXED,

	PERCENT,

	MULTIPLY,

	OVERRIDE;

	// 对当前值应用本运算.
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