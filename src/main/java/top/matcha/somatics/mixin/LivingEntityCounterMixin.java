package top.matcha.somatics.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.matcha.somatics.common.counter.CombatCounterRuntime;
import top.matcha.somatics.common.modifier.ModifierRuntime;
import top.matcha.somatics.common.parts.CombatPhaseRuntime;
import top.matcha.somatics.common.playerstate.PlayerStateValueRuntime;
import top.matcha.somatics.common.shield.ShieldRuntime;

@Mixin(LivingEntity.class)
public abstract class LivingEntityCounterMixin {
	@Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
	private void somatics$readCombatCounters(CompoundTag tag, CallbackInfo ci) {
		LivingEntity entity = (LivingEntity) (Object) this;
		CombatCounterRuntime.onEntityLoadedFromNbt(entity);
		ModifierRuntime.onEntityLoadedFromNbt(entity);
		PlayerStateValueRuntime.onEntityLoadedFromNbt(entity);
		ShieldRuntime.onEntityLoadedFromNbt(entity);
		CombatPhaseRuntime.onEntityLoadedFromNbt(entity);
	}
}