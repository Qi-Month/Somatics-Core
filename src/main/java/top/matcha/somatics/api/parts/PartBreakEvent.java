package top.matcha.somatics.api.parts;

import java.util.Objects;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import top.matcha.somatics.common.parts.BodyPartEntity;

@Cancelable
public class PartBreakEvent extends Event {

	private final BodyPartEntity part;
	private final BreakStage stage;
	private float remainingDurability;
	private boolean remainingDurabilityOverridden;
	private final int boxIndex;
	private final DamageSource damageSource;

	public PartBreakEvent(BodyPartEntity part, BreakStage stage, float remainingDurability, int boxIndex, DamageSource damageSource) {
		this.part = Objects.requireNonNull(part, "part");
		this.stage = Objects.requireNonNull(stage, "stage");
		this.remainingDurability = Float.isFinite(remainingDurability) ? clamp(remainingDurability, stage) : 0.0F;
		this.boxIndex = boxIndex;
		this.damageSource = Objects.requireNonNull(damageSource, "damageSource");
	}

	// 命中的部位碰撞箱实体.
	public BodyPartEntity getPart() {
		return part;
	}

	// 宿主实体.
	public LivingEntity getHost() {
		return part.getParent();
	}

	// 正在被破坏的阶段定义.
	public BreakStage getStage() {
		return stage;
	}

	// 当前阶段剩余耐久（初始为 0, 监听者可通过 setter 改写）.
	public float getRemainingDurability() {
		return remainingDurability;
	}

	// 写入该部位当前阶段剩余耐久并立即生效（夹到 0..该阶段满值）.
	public void setRemainingDurability(float value) {
		if (!Float.isFinite(value)) {
			throw new IllegalArgumentException("Remaining durability must be finite, got " + value);
		}
		float clamped = clamp(value, stage);
		this.remainingDurability = clamped;
		this.remainingDurabilityOverridden = true;
		part.setRemainingDurabilityFromBreakEvent(clamped);
	}

	// 监听者是否调用过 #setRemainingDurability(float).
	public boolean isRemainingDurabilityOverridden() {
		return remainingDurabilityOverridden;
	}

	// 本次命中落在该部位的碰撞箱下标.
	public int getBoxIndex() {
		return boxIndex;
	}

	// 造成本次命中的伤害来源.
	public DamageSource getDamageSource() {
		return damageSource;
	}

	private static float clamp(float value, BreakStage stage) {
		return Math.max(0.0F, Math.min(stage.durability(), value));
	}
}