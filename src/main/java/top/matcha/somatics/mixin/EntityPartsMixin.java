package top.matcha.somatics.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.matcha.somatics.api.parts.BodyPartRegistry;
import top.matcha.somatics.common.parts.PartHost;

@Mixin(Entity.class)
public abstract class EntityPartsMixin {

	@Inject(method = "<init>", at = @At("TAIL"))
	// 在 Entity 构造完毕时为本库多部位宿主预留 ID；不触发虚方法 setId, …
	private void somatics$reservePartIds(EntityType<?> type, Level level, CallbackInfo ci) {
		if ((Object) this instanceof LivingEntity) {
			int boxes = BodyPartRegistry.totalBoxCount(type);
			if (boxes > 0) {
				int base = EntityCounterAccess.somatics$entityCounter().getAndAdd(boxes + 1) + 1;
				((EntityCounterAccess) (Object) this).somatics$setEntityId(base);
			}
		}
	}

	@Inject(method = "setId", at = @At("TAIL"))
	// 宿主 ID 变化（客户端生成包 setId/读档）时同步更新全部部位实体 ID.
	private void somatics$updatePartIds(int id, CallbackInfo ci) {
		if ((Object) this instanceof PartHost host) {
			host.somatics$onHostIdChanged(id);
		}
	}
}