package top.matcha.somatics.test.support;

import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

/**
 * 开发验证用阶段实例访问接口：由测试 Mixin 混入原版阶段基类, 供阶段子类测试 Mixin 读取所属末影龙.
 */
public interface DragonPhaseDragonAccess {
    /**
     * 返回该阶段实例所属的末影龙.
     */
    EnderDragon somatics$testGetDragon();
}