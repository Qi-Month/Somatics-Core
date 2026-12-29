package top.matcha.somatics.api.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

public class PartBreakRewardRegistry {
	private static final Object LOCK = new Object();
	private static final Map<RewardKey, List<PartBreakReward>> REWARDS = new LinkedHashMap<>();

	// 禁止实例化注册表.
	private PartBreakRewardRegistry() {
	}

	// 为指定实体部位阶段注册完整奖励列表，重复键拒绝.
	public static void register(EntityType<?> type, ResourceLocation partId, int stageIndex,
			List<PartBreakReward> rewards) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(partId, "partId");
		Objects.requireNonNull(rewards, "rewards");
		if (stageIndex < 0) {
			throw new IllegalArgumentException("stageIndex must be >= 0, got " + stageIndex);
		}
		List<PartBreakReward> copy = copyRewards(rewards);
		synchronized (LOCK) {
			RewardKey key = new RewardKey(type, partId, stageIndex);
			if (REWARDS.containsKey(key)) {
				throw new IllegalStateException("Duplicate part break rewards for " + type + " " + partId + " stage " + stageIndex);
			}
			REWARDS.put(key, copy);
		}
	}

	// 向指定实体部位阶段追加奖励，不覆盖已有列表.
	public static void append(EntityType<?> type, ResourceLocation partId, int stageIndex,
			PartBreakReward reward) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(partId, "partId");
		Objects.requireNonNull(reward, "reward");
		if (stageIndex < 0) {
			throw new IllegalArgumentException("stageIndex must be >= 0, got " + stageIndex);
		}
		synchronized (LOCK) {
			RewardKey key = new RewardKey(type, partId, stageIndex);
			List<PartBreakReward> current = new ArrayList<>(REWARDS.getOrDefault(key, List.of()));
			current.add(reward);
			REWARDS.put(key, List.copyOf(current));
		}
	}

	// 查询指定实体部位阶段的不可变奖励列表.
	public static List<PartBreakReward> get(EntityType<?> type, ResourceLocation partId, int stageIndex) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(partId, "partId");
		synchronized (LOCK) {
			return REWARDS.getOrDefault(new RewardKey(type, partId, stageIndex), List.of());
		}
	}

	// 清空奖励注册，仅用于纯 Java 自检隔离.
	public static void clearForTests() {
		synchronized (LOCK) {
			REWARDS.clear();
		}
	}

	private static List<PartBreakReward> copyRewards(List<PartBreakReward> rewards) {
		List<PartBreakReward> copy = new ArrayList<>(rewards.size());
		for (PartBreakReward reward : rewards) {
			copy.add(Objects.requireNonNull(reward, "reward"));
		}
		return List.copyOf(copy);
	}

	@Getter
	@Accessors(fluent = true)
	@EqualsAndHashCode
	@ToString
	public static class RewardKey {
		private final EntityType<?> entityType;
		private final ResourceLocation partId;
		private final int stageIndex;

		// 奖励键由实体类型、部位 id 与阶段索引唯一确定.
		public RewardKey(EntityType<?> entityType, ResourceLocation partId, int stageIndex) {
			this.entityType = entityType;
			this.partId = partId;
			this.stageIndex = stageIndex;
		}
	}
}