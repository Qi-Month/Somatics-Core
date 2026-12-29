package top.matcha.somatics.test.mixin;

import net.minecraft.world.entity.boss.enderdragon.phases.DragonSittingFlamingPhase;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.matcha.somatics.test.dragon.EnderDragonTestRules;
import top.matcha.somatics.test.support.DragonPhaseDragonAccess;

@Mixin(DragonSittingFlamingPhase.class)
public abstract class DragonSittingFlamingPhaseTestMixin {

	@Inject(method = "doServerTick", at = @At("HEAD"), cancellable = true)
	private void somatics$testStopFlameServerTick(CallbackInfo ci) {
		DragonPhaseDragonAccess access = (DragonPhaseDragonAccess) (Object) this;
		if (EnderDragonTestRules.isBreathDisabled(access.somatics$testGetDragon())) {
			access.somatics$testGetDragon().getPhaseManager().setPhase(EnderDragonPhase.TAKEOFF);
			ci.cancel();
		}
	}

	@Inject(method = "doClientTick", at = @At("HEAD"), cancellable = true)
	private void somatics$testStopFlameClientTick(CallbackInfo ci) {
		DragonPhaseDragonAccess access = (DragonPhaseDragonAccess) (Object) this;
		if (EnderDragonTestRules.isBreathDisabled(access.somatics$testGetDragon())) {
			ci.cancel();
		}
	}
}