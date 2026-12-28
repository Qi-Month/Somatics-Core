package top.matcha.somatics.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.matcha.somatics.common.stagger.StaggerRuntime;

/**
 * 硬直期间让原版 isImmobile 返回 true, 跳过生物 AI 控制并清零移动意图, 同时保留速度与重力.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityStaggerMixin {

    @Inject(method = "isImmobile", at = @At("HEAD"), cancellable = true)
    private void somatics$isImmobile(CallbackInfoReturnable<Boolean> cir) {
        if (StaggerRuntime.isImmobilized((LivingEntity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}