package top.matcha.somatics.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.entity.PartEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.matcha.somatics.api.parts.BodyPartRegistry;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.common.parts.PartHost;

/**
 * 为任意 LivingEntity 接入部位运行期：实现 Forge 多部位接口、每 tick 刷新位置并清理去重表.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityPartsMixin implements PartHost {

    @Unique
    private PartAttachment somatics$attachment;

    @Override
    @Nullable
    public PartAttachment somatics$getAttachment() {
        return this.somatics$attachment;
    }

    @Override
    @Nullable
    public PartAttachment somatics$getOrCreateAttachment() {
        if (this.somatics$attachment == null) {
            LivingEntity self = (LivingEntity) (Object) this;
            if (BodyPartRegistry.hasParts(self.getType())) {
                this.somatics$attachment = PartAttachment.create(self);
            }
        }
        return this.somatics$attachment;
    }

    @Override
    public void somatics$onHostIdChanged(int hostId) {
        if (this.somatics$attachment != null) {
            this.somatics$attachment.refreshEntityIds(hostId);
        }
    }

    /**
     * 覆写 IForgeEntity 默认实现：该实体类型注册了部位即视为多部位实体.
     */
    public boolean isMultipartEntity() {
        if (this.somatics$attachment != null) {
            return this.somatics$attachment.partArray().length > 0;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        return BodyPartRegistry.hasParts(self.getType());
    }

    /**
     * 覆写 IForgeEntity 默认实现：首次调用时按注册定义创建并缓存部位实体数组.
     */
    @Nullable
    public PartEntity<?>[] getParts() {
        PartAttachment attachment = this.somatics$getOrCreateAttachment();
        return attachment == null ? null : attachment.partArray();
    }

    /**
     * 宿主 tick 末尾刷新碰撞箱位置, 并清空本 tick 的受击去重表.
     */
    @Inject(method = "tick", at = @At("TAIL"))
    private void somatics$tickParts(CallbackInfo ci) {
        PartAttachment attachment = this.somatics$getOrCreateAttachment();
        if (attachment != null) {
            attachment.tick();
        }
    }
}
