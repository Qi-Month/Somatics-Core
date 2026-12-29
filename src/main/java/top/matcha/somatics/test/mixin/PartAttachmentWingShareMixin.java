package top.matcha.somatics.test.mixin;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.matcha.somatics.api.parts.BodyPartDefinition;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.test.dragon.EnderDragonTestParts;
import top.matcha.somatics.test.support.SlotStateAccess;

/**
 * 开发验证用测试 Mixin：末影龙左右翼槽位在构造后共用同一份 PartState, 使两翼共享破坏计量与阶段.
 */
@Mixin(value = PartAttachment.class, remap = false)
public abstract class PartAttachmentWingShareMixin {

    @Shadow
    @Final
    private Map<ResourceLocation, SlotStateAccess> slotsById;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void somatics$testShareWingState(LivingEntity host, Map<ResourceLocation, BodyPartDefinition> definitions,
                                             CallbackInfo ci) {
        if (host.getType() != EntityType.ENDER_DRAGON) {
            return;
        }
        SlotStateAccess left = this.slotsById.get(EnderDragonTestParts.WING_LEFT);
        SlotStateAccess right = this.slotsById.get(EnderDragonTestParts.WING_RIGHT);
        if (left == null || right == null) {
            return;
        }
        right.somatics$testSetSlotState(left.somatics$testGetSlotState());
    }
}
