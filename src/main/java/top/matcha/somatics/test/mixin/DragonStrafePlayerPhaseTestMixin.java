package top.matcha.somatics.test.mixin;

import net.minecraft.world.entity.boss.enderdragon.phases.DragonStrafePlayerPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.matcha.somatics.test.dragon.EnderDragonTestRules;
import top.matcha.somatics.test.support.DragonPhaseDragonAccess;

/**
 * 测试 Mixin：头部完全破坏后中止原版环绕火球阶段, 末影龙返回盘旋而不再蓄力/发射末影龙火球.
 */
@Mixin(DragonStrafePlayerPhase.class)
public abstract class DragonStrafePlayerPhaseTestMixin {

    @Inject(method = "doServerTick", at = @At("HEAD"), cancellable = true)
    private void somatics$testStopFireballPhase(CallbackInfo ci) {
        DragonPhaseDragonAccess access = (DragonPhaseDragonAccess) (Object) this;
        if (EnderDragonTestRules.isBreathDisabled(access.somatics$testGetDragon())) {
            access.somatics$testGetDragon().getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
            ci.cancel();
        }
    }
}