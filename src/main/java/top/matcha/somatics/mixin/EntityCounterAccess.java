package top.matcha.somatics.mixin;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 访问 Entity 的静态实体 ID 计数器, 供多部位宿主预留连续的实体 ID 块.
 */
@Mixin(Entity.class)
public interface EntityCounterAccess {

    @Accessor("ENTITY_COUNTER")
    static AtomicInteger somatics$entityCounter() {
        throw new AssertionError("EntityCounterAccess mixin not applied");
    }

    @Accessor("id")
    void somatics$setEntityId(int id);
}
