package top.matcha.somatics.api.parts;

import java.util.Objects;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import top.matcha.somatics.common.parts.BodyPartEntity;

public class PartBrokenEvent extends Event {

	private final BodyPartEntity part;
	private final BreakStage stage;
	private final int boxIndex;
	private final DamageSource damageSource;
	private final boolean fullyBroken;
	private final boolean severed;

	public PartBrokenEvent(BodyPartEntity part, BreakStage stage, int boxIndex, DamageSource damageSource,
						   boolean fullyBroken, boolean severed) {
		this.part = Objects.requireNonNull(part, "part");
		this.stage = Objects.requireNonNull(stage, "stage");
		this.boxIndex = boxIndex;
		this.damageSource = Objects.requireNonNull(damageSource, "damageSource");
		this.fullyBroken = fullyBroken;
		this.severed = severed;
	}

	public BodyPartEntity getPart() {
		return part;
	}

	public LivingEntity getHost() {
		return part.getParent();
	}

	// 刚刚完成的阶段定义.
	public BreakStage getStage() {
		return stage;
	}

	// 本次命中落在该部位的碰撞箱下标.
	public int getBoxIndex() {
		return boxIndex;
	}

	public DamageSource getDamageSource() {
		return damageSource;
	}

	// 是否已进入完全破坏（阶段耗尽或已失活）.
	public boolean isFullyBroken() {
		return fullyBroken;
	}

	// 是否因 SEVER 阶段失活.
	public boolean isSevered() {
		return severed;
	}
}