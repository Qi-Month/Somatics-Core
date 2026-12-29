package top.matcha.somatics.api.damage;

import java.util.List;
import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class DamageCalculationResult {
	private final List<ChannelDamageResult> channels;
	private final int totalFinalDamage;

	// 一次多通道数值计算的只读结果.
	public DamageCalculationResult(List<ChannelDamageResult> channels, int totalFinalDamage) {
		Objects.requireNonNull(channels, "channels");
		if (channels.isEmpty()) {
			throw new IllegalArgumentException("DamageCalculationResult must contain at least one channel");
		}
		channels = List.copyOf(channels);
		long sum = 0L;
		for (ChannelDamageResult channel : channels) {
			Objects.requireNonNull(channel, "channel result");
			sum += channel.finalDamage();
		}
		int expectedTotal = sum >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
		if (totalFinalDamage != expectedTotal) {
			throw new IllegalArgumentException("totalFinalDamage mismatch: expected " + expectedTotal
					+ " but got " + totalFinalDamage);
		}

		this.channels = channels;
		this.totalFinalDamage = totalFinalDamage;
	}
}