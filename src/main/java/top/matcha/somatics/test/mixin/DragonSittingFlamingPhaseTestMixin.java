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

	// 完全破头后中止坐地直接吐息阶段
	@Inject(method = "doServerTick", at = @At("HEAD"), cancellable = true)
	private void somatics$testStopFlameServerTick(CallbackInfo ci) {
		DragonPhaseDragonAccess access = (DragonPhaseDragonAccess) (Object) this;
		if (EnderDragonTestRules.shouldSuppressDirectBreathCloud(access.somatics$testGetDragon())) {
			access.somatics$testGetDragon().getPhaseManager().setPhase(EnderDragonPhase.TAKEOFF);
			ci.cancel();
		}
	}

	// 完全破头后停止客户端直接吐息粒子
	@Inject(method = "doClientTick", at = @At("HEAD"), cancellable = true)
	private void somatics$testStopFlameClientTick(CallbackInfo ci) {
		DragonPhaseDragonAccess access = (DragonPhaseDragonAccess) (Object) this;
		if (EnderDragonTestRules.shouldSuppressDirectBreathCloud(access.somatics$testGetDragon())) {
			ci.cancel();
		}
	}
}