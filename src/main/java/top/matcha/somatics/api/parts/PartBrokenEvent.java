package top.matcha.somatics.api.parts;

import lombok.Getter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Event;
import top.matcha.somatics.common.parts.BodyPartEntity;

import java.util.Objects;

@Getter
public class PartBrokenEvent extends Event {
	private final BodyPartEntity part;
	// 刚刚完成的阶段定义.
	private final BreakStage stage;
	// 本次命中落在该部位的碰撞箱下标.
	private final int boxIndex;
	private final DamageSource damageSource;
	// 是否已进入完全破坏（阶段耗尽或已失活）.
	private final boolean fullyBroken;
	// 是否因 SEVER 阶段失活.
	private final boolean severed;

	public PartBrokenEvent(BodyPartEntity part, BreakStage stage, int boxIndex, DamageSource damageSource, boolean fullyBroken, boolean severed) {
		this.part = Objects.requireNonNull(part, "part");
		this.stage = Objects.requireNonNull(stage, "stage");
		this.boxIndex = boxIndex;
		this.damageSource = Objects.requireNonNull(damageSource, "damageSource");
		this.fullyBroken = fullyBroken;
		this.severed = severed;
	}

	public LivingEntity getHost() {
		return part.getParent();
	}
}