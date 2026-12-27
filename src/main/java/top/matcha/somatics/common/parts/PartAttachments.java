package top.matcha.somatics.common.parts;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 访问宿主运行期附挂对象的内部工具.
 */
public final class PartAttachments {

    private PartAttachments() {
    }

    /**
     * 取得宿主已创建的部位附挂对象, 不触发创建.
     */
    @Nullable
    public static PartAttachment get(LivingEntity host) {
        if (host instanceof PartHost partHost) {
            return partHost.somatics$getAttachment();
        }
        return null;
    }

    /**
     * 取得宿主部位附挂对象, 未创建且该 EntityType 有注册部位时创建.
     */
    @Nullable
    public static PartAttachment getOrCreate(LivingEntity host) {
        if (host instanceof PartHost partHost) {
            return partHost.somatics$getOrCreateAttachment();
        }
        return null;
    }

    /**
     * 部位实体受击入口.
     */
    public static boolean hurt(BodyPartEntity part, DamageSource source, float amount) {
        PartAttachment attachment = get(part.getParent());
        if (attachment == null) {
            return false;
        }
        return attachment.hurt(part, source, amount);
    }
}
