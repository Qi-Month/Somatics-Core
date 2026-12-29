package top.matcha.somatics.api.parts;

import lombok.Getter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import top.matcha.somatics.common.parts.BodyPartEntity;

import java.util.Objects;

@Getter
@Cancelable
public class PartBreakEvent extends Event {
	// 命中的部位碰撞箱实体.
	private final BodyPartEntity part;
	// 正在被破坏的阶段定义.
	private final BreakStage stage;
	// 当前阶段剩余耐久（初始为 0, 监听者可通过 setter 改写）.
	private float remainingDurability;
	// 监听者是否调用过 #setRemainingDurability(float).
	private boolean remainingDurabilityOverridden;
	// 本次命中落在该部位的碰撞箱下标.
	private final int boxIndex;
	// 造成本次命中的伤害来源.
	private final DamageSource damageSource;

	public PartBreakEvent(BodyPartEntity part, BreakStage stage, float remainingDurability, int boxIndex, DamageSource damageSource) {
		this.part = Objects.requireNonNull(part, "part");
		this.stage = Objects.requireNonNull(stage, "stage");
		this.remainingDurability = Float.isFinite(remainingDurability) ? clamp(remainingDurability, stage) : 0.0F;
		this.boxIndex = boxIndex;
		this.damageSource = Objects.requireNonNull(damageSource, "damageSource");
	}

	// 宿主实体.
	public LivingEntity getHost() {
		return part.getParent();
	}

	// 写入该部位当前阶段剩余耐久并立即生效（夹到 0..该阶段满值）.
	public void setRemainingDurability(float value) {
		if (!Float.isFinite(value)) {
			throw new IllegalArgumentException("Remaining durability must be finite, got " + value);
		}
		float clamped = clamp(value, stage);
		remainingDurability = clamped;
		remainingDurabilityOverridden = true;
		part.setRemainingDurabilityFromBreakEvent(clamped);
	}

	private static float clamp(float value, BreakStage stage) {
		return Math.max(0.0F, Math.min(stage.durability(), value));
	}
}