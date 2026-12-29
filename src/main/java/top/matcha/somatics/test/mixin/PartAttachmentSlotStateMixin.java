package top.matcha.somatics.test.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import top.matcha.somatics.common.parts.PartState;
import top.matcha.somatics.test.support.SlotStateAccess;

@Mixin(targets = "top.matcha.somatics.common.parts.PartAttachment$Slot", remap = false)
public abstract class PartAttachmentSlotStateMixin implements SlotStateAccess {

	@Shadow
	@Final
	@Mutable
	private PartState state;

	@Override
	public PartState somatics$testGetSlotState() {
		return this.state;
	}

	@Override
	public void somatics$testSetSlotState(PartState state) {
		this.state = state;
	}
}