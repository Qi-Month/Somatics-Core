package top.matcha.somatics.mixin;

import java.util.Optional;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.entity.PartEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.matcha.somatics.api.parts.BodyPartRegistry;
import top.matcha.somatics.common.damage.VanillaDamageAdapter;
import top.matcha.somatics.common.parts.PartAttachment;
import top.matcha.somatics.common.parts.PartHost;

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

	// 覆写 IForgeEntity 默认实现：该实体类型注册了部位即视为多部位实体.
	public boolean isMultipartEntity() {
		if (this.somatics$attachment != null) {
			return this.somatics$attachment.partArray().length > 0;
		}
		LivingEntity self = (LivingEntity) (Object) this;
		return BodyPartRegistry.hasParts(self.getType());
	}

	@Nullable
	// 覆写 IForgeEntity 默认实现：首次调用时按注册定义创建并缓存部位实体数组.
	public PartEntity<?>[] getParts() {
		PartAttachment attachment = this.somatics$getOrCreateAttachment();
		return attachment == null ? null : attachment.partArray();
	}

	@Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
	// 接管有注册部位宿主的原版 LivingEntity.hurt 攻击类来源：按最近部位…
	private void somatics$interceptVanillaHurt(DamageSource source, float amount,
											   CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		Optional<Boolean> handled = VanillaDamageAdapter.interceptLivingHurt(self, source, amount);
		if (handled.isPresent()) {
			cir.setReturnValue(handled.get());
			cir.cancel();
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	// 宿主 tick 末尾刷新碰撞箱位置.
	private void somatics$tickParts(CallbackInfo ci) {
		PartAttachment attachment = this.somatics$getOrCreateAttachment();
		if (attachment != null) {
			attachment.tick();
		}
	}
}