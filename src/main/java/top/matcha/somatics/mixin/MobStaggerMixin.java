package top.matcha.somatics.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.matcha.somatics.common.stagger.StaggerRuntime;

@Mixin(Mob.class)
public abstract class MobStaggerMixin {

	@Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
	private void somatics$blockMeleeAttack(Entity target, CallbackInfoReturnable<Boolean> cir) {
		if (StaggerRuntime.blocksMobAttack((Mob) (Object) this)) {
			cir.setReturnValue(false);
		}
	}
}