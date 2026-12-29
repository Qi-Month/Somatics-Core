package top.matcha.somatics.test.support;

import top.matcha.somatics.common.parts.PartState;

public interface SlotStateAccess {

	PartState somatics$testGetSlotState();

	void somatics$testSetSlotState(PartState state);
}