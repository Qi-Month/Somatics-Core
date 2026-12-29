package top.matcha.somatics.api.damage;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

public class AuthoritativeHitFeedbackEvent extends Event {
	private final int requestId;
	private final int targetEntityId;
	private final boolean hit;
	private final boolean shieldHit;
	private final @Nullable ResourceLocation partId;
	private final @Nullable ResourceLocation shieldSourceId;
	private final int boxIndex;
	private final @Nullable ResolutionOutcome outcome;
	private final float finalDamage;
	private final float totalHealthDamage;
	private final int stageAfter;
	private final boolean broken;
	private final boolean severed;
	private final boolean deflected;
	private final boolean shieldInvalidated;
	private final boolean shieldBroken;
	private final @Nullable ImpactLevel staggerLevel;

	// 构造客户端收到的服务端权威命中反馈事件.
	public AuthoritativeHitFeedbackEvent(int requestId, int targetEntityId, boolean hit, boolean shieldHit,
			@Nullable ResourceLocation partId, @Nullable ResourceLocation shieldSourceId, int boxIndex,
			@Nullable ResolutionOutcome outcome, float finalDamage, float totalHealthDamage, int stageAfter,
			boolean broken, boolean severed, boolean deflected, boolean shieldInvalidated, boolean shieldBroken,
			@Nullable ImpactLevel staggerLevel) {
		this.requestId = requestId;
		this.targetEntityId = targetEntityId;
		this.hit = hit;
		this.shieldHit = shieldHit;
		this.partId = partId;
		this.shieldSourceId = shieldSourceId;
		this.boxIndex = boxIndex;
		this.outcome = outcome;
		this.finalDamage = finalDamage;
		this.totalHealthDamage = totalHealthDamage;
		this.stageAfter = stageAfter;
		this.broken = broken;
		this.severed = severed;
		this.deflected = deflected;
		this.shieldInvalidated = shieldInvalidated;
		this.shieldBroken = shieldBroken;
		this.staggerLevel = staggerLevel;
	}

	// 返回攻击请求关联 id.
	public int getRequestId() {
		return requestId;
	}

	// 返回目标实体网络 id.
	public int getTargetEntityId() {
		return targetEntityId;
	}

	// 返回是否命中目标碰撞箱.
	public boolean isHit() {
		return hit;
	}

	// 返回是否命中耐久护盾.
	public boolean isShieldHit() {
		return shieldHit;
	}

	// 返回命中的逻辑部位 id，未命中部位时为空.
	public @Nullable ResourceLocation getPartId() {
		return partId;
	}

	// 返回护盾来源 id，非护盾命中时为空.
	public @Nullable ResourceLocation getShieldSourceId() {
		return shieldSourceId;
	}

	// 返回命中的碰撞箱下标.
	public int getBoxIndex() {
		return boxIndex;
	}

	// 返回服务端结算结果枚举，未命中时为空.
	public @Nullable ResolutionOutcome getOutcome() {
		return outcome;
	}

	// 返回最终伤害值.
	public float getFinalDamage() {
		return finalDamage;
	}

	// 返回实际生命伤害值.
	public float getTotalHealthDamage() {
		return totalHealthDamage;
	}

	// 返回结算后的部位阶段索引.
	public int getStageAfter() {
		return stageAfter;
	}

	// 返回本次是否触发部位完全破坏.
	public boolean isBroken() {
		return broken;
	}

	// 返回本次是否触发部位切断.
	public boolean isSevered() {
		return severed;
	}

	// 返回本次是否弹刀.
	public boolean isDeflected() {
		return deflected;
	}

	// 返回护盾是否整击无效.
	public boolean isShieldInvalidated() {
		return shieldInvalidated;
	}

	// 返回护盾是否被打碎.
	public boolean isShieldBroken() {
		return shieldBroken;
	}

	// 返回实际硬直等级，无硬直时为空.
	public @Nullable ImpactLevel getStaggerLevel() {
		return staggerLevel;
	}
}