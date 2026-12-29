package top.matcha.somatics.test.mixin;

import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.AbstractDragonPhaseInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import top.matcha.somatics.test.support.DragonPhaseDragonAccess;

/**
 * 测试 Mixin：暴露原版阶段基类的所属末影龙字段给测试阶段 Mixin.
 */
@Mixin(AbstractDragonPhaseInstance.class)
public abstract class AbstractDragonPhaseInstanceAccessMixin implements DragonPhaseDragonAccess {

    @Shadow
    @Final
    protected EnderDragon dragon;

    @Override
    public EnderDragon somatics$testGetDragon() {
        return this.dragon;
    }
}