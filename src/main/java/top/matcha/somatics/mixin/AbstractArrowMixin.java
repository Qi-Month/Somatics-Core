package top.matcha.somatics.mixin;

import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.matcha.somatics.common.damage.VanillaProjectileAdapter;

/**
 * 原版箭矢护盾适配：移动前截获耐久护盾 AABB, 命中实体前处理免伤屏障及其 KILL/DROP 处置.
 */
@Mixin(AbstractArrow.class)
public abstract class AbstractArrowMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void somatics$interceptDurabilityShieldSweep(CallbackInfo ci) {
        if (VanillaProjectileAdapter.interceptArrowSweep((AbstractArrow) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
    private void somatics$interceptShieldOnHitEntity(EntityHitResult result, CallbackInfo ci) {
        if (VanillaProjectileAdapter.interceptArrowOnEntity((AbstractArrow) (Object) this, result)) {
            ci.cancel();
        }
    }
}