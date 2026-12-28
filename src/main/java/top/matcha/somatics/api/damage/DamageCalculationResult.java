package top.matcha.somatics.api.damage;

import java.util.List;
import java.util.Objects;

/**
 * 一次多通道数值计算的只读结果.
 *
 * @param channels         各通道结果, 保持输入包中的通道顺序, 非空且不可变
 * @param totalFinalDamage 各通道 finalDamage 的整数和（饱和到 int 上限）
 */
public record DamageCalculationResult(List<ChannelDamageResult> channels, int totalFinalDamage) {

    public DamageCalculationResult {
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
    }
}