package top.matcha.somatics.test.mixin;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.matcha.somatics.api.parts.BodyPartRegistry;
import top.matcha.somatics.common.damage.SomaticsDamageTypes;
import top.matcha.somatics.common.parts.BodyPartEntity;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.common.parts.PartAttachments;
import top.matcha.somatics.mixin.EntityCounterAccess;
import top.matcha.somatics.test.dragon.EnderDragonTestParts;
import top.matcha.somatics.test.dragon.EnderDragonTestRules;

/**
 * 开发验证用测试 Mixin：把原版末影龙的多部件接口、实体 ID 块与受击入口接到本库 8 个测试部位上.
 *
 * <p>仅当本库已为 ENDER_DRAGON 注册部位时接管；后续随 test 包与测试 Mixin 配置整体移除/迁移到应用层.</p>
 */
@Mixin(EnderDragon.class)
public abstract class EnderDragonTestMixin {

    @Shadow
    protected abstract boolean reallyHurt(DamageSource source, float amount);

    @Inject(method = "<init>", at = @At("TAIL"))
    private void somatics$testReserveDragonPartIds(EntityType<? extends EnderDragon> type, Level level, CallbackInfo ci) {
        if (!BodyPartRegistry.hasParts(EntityType.ENDER_DRAGON)) {
            return;
        }
        int boxes = BodyPartRegistry.totalBoxCount(EntityType.ENDER_DRAGON);
        int hostId = EntityCounterAccess.somatics$entityCounter().getAndAdd(boxes + 1) + 1;
        ((EnderDragon) (Object) this).setId(hostId);
    }

    /**
     * 双翼完全破坏后降低原版飞行推进力；原版仅服务端分支调用 moveRelative, 客户端仍走位置插值.
     */
    @Redirect(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"))
    private void somatics$testSlowFlightOnBrokenWings(EnderDragon dragon, float amount, Vec3 relative) {
        dragon.moveRelative(amount * EnderDragonTestRules.flightThrustMultiplier(dragon), relative);
    }

    @Inject(method = "getParts", at = @At("HEAD"), cancellable = true, remap = false)
    private void somatics$testGetParts(CallbackInfoReturnable<PartEntity<?>[]> cir) {
        if (!BodyPartRegistry.hasParts(EntityType.ENDER_DRAGON)) {
            return;
        }
        EnderDragon self = (EnderDragon) (Object) this;
        PartAttachment attachment = PartAttachments.getOrCreate(self);
        if (attachment != null) {
            cir.setReturnValue(attachment.partArray());
        }
    }

    @Inject(method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", at = @At("HEAD"), cancellable = true)
    private void somatics$testSettledHurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (SomaticsDamageTypes.isSettledDamage(source)) {
            cir.setReturnValue(this.reallyHurt(source, amount));
        }
    }

    @Inject(method = "hurt(Lnet/minecraft/world/entity/boss/EnderDragonPart;Lnet/minecraft/world/damagesource/DamageSource;F)Z",
            at = @At("HEAD"), cancellable = true)
    private void somatics$testRoutePartHurt(EnderDragonPart vanillaPart, DamageSource source, float amount,
                                            CallbackInfoReturnable<Boolean> cir) {
        EnderDragon self = (EnderDragon) (Object) this;
        if (self.level().isClientSide || !BodyPartRegistry.hasParts(EntityType.ENDER_DRAGON)) {
            return;
        }
        if (!(source.getEntity() instanceof Player) && !source.is(DamageTypeTags.ALWAYS_HURTS_ENDER_DRAGONS)) {
            return;
        }
        BodyPartEntity target = EnderDragonTestParts.bodyPartFor(self, vanillaPart);
        if (target != null) {
            cir.setReturnValue(target.hurt(source, amount));
        }
    }
}