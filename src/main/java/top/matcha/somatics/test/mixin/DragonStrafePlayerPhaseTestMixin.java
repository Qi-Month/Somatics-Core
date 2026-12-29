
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