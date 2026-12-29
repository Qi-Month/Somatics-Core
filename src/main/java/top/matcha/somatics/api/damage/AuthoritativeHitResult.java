package top.matcha.somatics.api.damage;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class AuthoritativeHitResult {
	private final boolean hit;
	private final int targetEntityId;
	private final @Nullable ResourceLocation partId;
	private final int boxIndex;
	private final boolean shieldHit;
	private final @Nullable ResourceLocation shieldSourceId;
	private final @Nullable HitReceipt receipt;

	// 构造服务端权威命中选择与结算结果.
	public AuthoritativeHitResult(boolean hit, int targetEntityId, @Nullable ResourceLocation partId, int boxIndex,
			boolean shieldHit, @Nullable ResourceLocation shieldSourceId, @Nullable HitReceipt receipt) {
		if (hit != (receipt != null)) {
			throw new IllegalArgumentException("hit must match receipt presence");
		}
		if (!hit && (partId != null || boxIndex >= 0 || shieldHit || shieldSourceId != null)) {
			throw new IllegalArgumentException("Miss result must not carry hit selection fields");
		}
		this.hit = hit;
		this.targetEntityId = targetEntityId;
		this.partId = partId;
		this.boxIndex = boxIndex;
		this.shieldHit = shieldHit;
		this.shieldSourceId = shieldSourceId;
		this.receipt = receipt;
	}

	// 构造未命中任何碰撞箱的权威结果.
	public static AuthoritativeHitResult miss(int targetEntityId) {
		return new AuthoritativeHitResult(false, targetEntityId, null, -1, false, null, null);
	}
}