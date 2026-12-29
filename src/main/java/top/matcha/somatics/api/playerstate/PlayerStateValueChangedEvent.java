package top.matcha.somatics.api.playerstate;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

public class PlayerStateValueChangedEvent extends Event {
	private final UUID playerId;
	private final @Nullable Player player;
	private final ResourceLocation valueId;
	private final int oldValue;
	private final int newValue;
	private final int requestedDelta;
	private final int actualDelta;
	private final int effectiveMax;
	private final ResourceLocation sourceId;
	private final PlayerStateChangeCause cause;

	// 构造玩家状态值提交后的不可取消通知事件.
	public PlayerStateValueChangedEvent(UUID playerId, @Nullable Player player, ResourceLocation valueId,
			int oldValue, int newValue, int requestedDelta, int actualDelta, int effectiveMax,
			ResourceLocation sourceId, PlayerStateChangeCause cause) {
		this.playerId = Objects.requireNonNull(playerId, "playerId");
		this.player = player;
		this.valueId = Objects.requireNonNull(valueId, "valueId");
		this.oldValue = oldValue;
		this.newValue = newValue;
		this.requestedDelta = requestedDelta;
		this.actualDelta = actualDelta;
		this.effectiveMax = effectiveMax;
		this.sourceId = Objects.requireNonNull(sourceId, "sourceId");
		this.cause = Objects.requireNonNull(cause, "cause");
		if (oldValue < 0 || newValue < 0 || effectiveMax < 0 || newValue > effectiveMax) {
			throw new IllegalArgumentException("Player state value must be within 0..effectiveMax");
		}
		if (actualDelta != newValue - oldValue) {
			throw new IllegalArgumentException("actualDelta must equal newValue - oldValue");
		}
	}

	// 返回玩家 UUID.
	public UUID getPlayerId() {
		return playerId;
	}

	// 返回服务端玩家引用，可能为空.
	public @Nullable Player getPlayer() {
		return player;
	}

	// 返回玩家状态值 id.
	public ResourceLocation getValueId() {
		return valueId;
	}

	// 返回变更前值.
	public int getOldValue() {
		return oldValue;
	}

	// 返回变更后值.
	public int getNewValue() {
		return newValue;
	}

	// 返回调用方请求的有符号变化量.
	public int getRequestedDelta() {
		return requestedDelta;
	}

	// 返回夹取后的实际有符号变化量.
	public int getActualDelta() {
		return actualDelta;
	}

	// 返回本次变更后的有效上限.
	public int getEffectiveMax() {
		return effectiveMax;
	}

	// 返回变更来源 id.
	public ResourceLocation getSourceId() {
		return sourceId;
	}

	// 返回本次变更原因.
	public PlayerStateChangeCause getCause() {
		return cause;
	}
}