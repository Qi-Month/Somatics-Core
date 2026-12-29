package top.matcha.somatics.common.parts;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.parts.PartBreakReward;
import top.matcha.somatics.api.parts.PartBreakRewardType;

public class RewardDropRuntime {
	// 禁止实例化奖励掉落工具类.
	private RewardDropRuntime() {
	}

	// 发放一组奖励并返回实际生成的物品副本.
	public static List<ItemStack> grantAll(ServerLevel level, Vec3 origin, @Nullable LivingEntity target,
			@Nullable DamageSource source, List<PartBreakReward> rewards) {
		List<ItemStack> generated = new ArrayList<>();
		for (PartBreakReward reward : rewards) {
			List<ItemStack> drops = grant(level, origin, target, source, reward);
			for (ItemStack stack : drops) {
				generated.add(stack.copy());
			}
		}
		return List.copyOf(generated);
	}

	// 发放单条奖励并按偏移在世界中生成物品实体.
	public static List<ItemStack> grant(ServerLevel level, Vec3 origin, @Nullable LivingEntity target,
			@Nullable DamageSource source, PartBreakReward reward) {
		Vec3 dropPosition = origin.add(reward.offset());
		if (reward.type() == PartBreakRewardType.ITEM) {
			ItemStack stack = reward.itemStack().copy();
			spawnItem(level, dropPosition, stack);
			return List.of(stack);
		}
		ResourceLocation tableId = reward.lootTableId();
		if (tableId == null || level.getServer() == null) {
			return List.of();
		}
		try {
			LootTable table = level.getServer().getLootData().getLootTable(tableId);
			LootParams.Builder params = new LootParams.Builder(level)
					.withParameter(LootContextParams.ORIGIN, dropPosition)
					.withOptionalParameter(LootContextParams.THIS_ENTITY, target)
					.withOptionalParameter(LootContextParams.DAMAGE_SOURCE, source);
			Entity attacker = source == null ? null : source.getEntity();
			Entity direct = source == null ? null : source.getDirectEntity();
			ServerPlayer player = attacker instanceof ServerPlayer ? (ServerPlayer) attacker : null;
			params.withOptionalParameter(LootContextParams.KILLER_ENTITY, attacker)
					.withOptionalParameter(LootContextParams.DIRECT_KILLER_ENTITY, direct)
					.withOptionalParameter(LootContextParams.LAST_DAMAGE_PLAYER, player);
			if (player != null) {
				params.withLuck(player.getLuck());
			}
			List<ItemStack> drops = table.getRandomItems(params.create(LootContextParamSets.ENTITY));
			List<ItemStack> generated = new ArrayList<>(drops.size());
			for (ItemStack stack : drops) {
				if (stack.isEmpty()) {
					continue;
				}
				spawnItem(level, dropPosition, stack.copy());
				generated.add(stack.copy());
			}
			return List.copyOf(generated);
		} catch (RuntimeException exception) {
			SomaticsCore.LOGGER.warn("Failed to roll break reward loot table {}", tableId, exception);
			return List.of();
		}
	}

	// 在指定位置生成有轻微扩散速度的物品实体.
	private static void spawnItem(ServerLevel level, Vec3 position, ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}
		RandomSource random = level.getRandom();
		ItemEntity item = new ItemEntity(level, position.x, position.y, position.z, stack);
		item.setDeltaMovement((random.nextDouble() - 0.5D) * 0.2D, 0.15D,
				(random.nextDouble() - 0.5D) * 0.2D);
		level.addFreshEntity(item);
	}
}