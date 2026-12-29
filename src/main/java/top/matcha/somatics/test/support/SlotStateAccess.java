package top.matcha.somatics.test.support;

import top.matcha.somatics.common.parts.PartState;

/**
 * 测试 Mixin 内部接口：让同一末影龙附挂对象的左右翼槽位共享同一个 PartState 对象.
 */
public interface SlotStateAccess {

    PartState somatics$testGetSlotState();

    void somatics$testSetSlotState(PartState state);
}
