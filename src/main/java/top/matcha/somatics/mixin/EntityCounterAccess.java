package top.matcha.somatics.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.atomic.AtomicInteger;

@Mixin(Entity.class)
public interface EntityCounterAccess {
	@Accessor("ENTITY_COUNTER")
	static AtomicInteger somatics$entityCounter() {
		throw new AssertionError("EntityCounterAccess mixin not applied");
	}

	@Accessor("id")
	void somatics$setEntityId(int id);
}