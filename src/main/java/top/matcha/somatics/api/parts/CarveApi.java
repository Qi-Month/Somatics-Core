package top.matcha.somatics.api.parts;

import java.util.List;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import top.matcha.somatics.common.parts.RewardDropRuntime;

public class CarveApi {
	public static final String CORPSE_SOURCE_KEY = "somatics_core:corpse_source";
	public static final String CARVES_USED_KEY = "somatics_core:carves_used";

	// 禁止实例化剥取 API.
	private CarveApi() {
	}

	// 判断实体是否带有遗体来源标记.
	public static boolean isCorpse(Entity entity) {
		return entity != null && entity.getPersistentData().contains(CORPSE_SOURCE_KEY, 8);
	}

	// 读取遗体记录的原实体类型.
	public static EntityType<?> getSourceType(Entity corpse) {
		Objects.requireNonNull(corpse, "corpse");
		String raw = corpse.getPersistentData().getString(CORPSE_SOURCE_KEY);
		if (raw.isEmpty()) {
			return null;
		}
		try {
			ResourceLocation id = ResourceLocation.tryParse(raw);
			return id == null ? null : ForgeRegistries.ENTITY_TYPES.getValue(id);
		} catch (RuntimeException exception) {
			return null;
		}
	}

	// 返回遗体未经玩家技能修正的剩余可剥取次数.
	public static int getRemaining(Entity corpse) {
		EntityType<?> sourceType = getSourceType(corpse);
		if (sourceType == null) {
			return 0;
		}
		CarveDefinition definition = CarveRegistry.get(sourceType).orElse(null);
		if (definition == null) {
			return 0;
		}
		int used = corpse.getPersistentData().getInt(CARVES_USED_KEY);
		return Math.max(0, definition.baseCount() - used);
	}

	// 返回经指定玩家技能修正后的剩余可剥取次数.
	public static int getRemaining(ServerPlayer player, Entity corpse) {
		Objects.requireNonNull(player, "player");
		Objects.requireNonNull(corpse, "corpse");
		EntityType<?> sourceType = getSourceType(corpse);
		if (sourceType == null) {
			return 0;
		}
		CarveDefinition definition = CarveRegistry.get(sourceType).orElse(null);
		if (definition == null) {
			return 0;
		}
		int used = corpse.getPersistentData().getInt(CARVES_USED_KEY);
		int total = CarveRegistry.applyCountModifiers(player, sourceType, definition.baseCount(), corpse);
		return Math.max(0, total - used);
	}

	// 服务端执行一次剥取并生成奖励物品.
	public static boolean carve(ServerPlayer player, Entity corpse) {
		Objects.requireNonNull(player, "player");
		Objects.requireNonNull(corpse, "corpse");
		if (!(corpse.level() instanceof ServerLevel level) || corpse.isRemoved()) {
			return false;
		}
		EntityType<?> sourceType = getSourceType(corpse);
		if (sourceType == null) {
			return false;
		}
		CarveDefinition definition = CarveRegistry.get(sourceType).orElse(null);
		if (definition == null) {
			return false;
		}
		CompoundTag data = corpse.getPersistentData();
		int used = data.getInt(CARVES_USED_KEY);
		int total = CarveRegistry.applyCountModifiers(player, sourceType, definition.baseCount(), corpse);
		if (used >= total) {
			return false;
		}
		Vec3 origin = corpse.position().add(0.0D, corpse.getBbHeight() * 0.5D, 0.0D);
		RewardDropRuntime.grantAll(level, origin, corpse instanceof LivingEntity living ? living : null,
				player.damageSources().playerAttack(player), definition.rewards());
		used++;
		data.putInt(CARVES_USED_KEY, used);
		if (used >= total) {
			TemporaryEntityApi.cancelDespawn(corpse);
			corpse.discard();
		}
		return true;
	}
}