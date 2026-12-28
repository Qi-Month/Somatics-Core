package top.matcha.somatics.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.matcha.somatics.common.state.EntityStateRuntime;

/**
 * 在 LivingEntity 读档附加数据末尾（ForgeData 已恢复且 UUID 已就绪）恢复本库持久化的实体状态.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityStateMixin {

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void somatics$readEntityStates(CompoundTag tag, CallbackInfo ci) {
        EntityStateRuntime.onEntityLoadedFromNbt((LivingEntity) (Object) this);
    }
}