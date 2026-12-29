package top.matcha.somatics.api.damage;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class DeflectionSpec {
	private final int sharpnessTier;
	private final boolean ignoreDeflection;

	// 攻击方提供的弹刀输入数据（保留的跨库输入契约）.
	public DeflectionSpec(int sharpnessTier, boolean ignoreDeflection) {
		if (sharpnessTier < 0) {
			throw new IllegalArgumentException("Sharpness tier must be >= 0, got " + sharpnessTier);
		}

		this.sharpnessTier = sharpnessTier;
		this.ignoreDeflection = ignoreDeflection;
	}
}