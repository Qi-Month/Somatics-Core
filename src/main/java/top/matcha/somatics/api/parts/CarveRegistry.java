package top.matcha.somatics.api.parts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

public class CarveRegistry {
	private static final Object LOCK = new Object();
	private static final Map<EntityType<?>, CarveDefinition> DEFINITIONS = new LinkedHashMap<>();
	private static final List<CarveCountModifier> COUNT_MODIFIERS = new ArrayList<>();

	// 禁止实例化剥取注册表.
	private CarveRegistry() {
	}

	// 为原实体类型登记基础剥取次数与奖励，重复类型拒绝.
	public static void register(EntityType<?> sourceType, int baseCount, List<PartBreakReward> rewards) {
		Objects.requireNonNull(sourceType, "sourceType");
		Objects.requireNonNull(rewards, "rewards");
		if (baseCount < 0) {
			throw new IllegalArgumentException("baseCount must be >= 0, got " + baseCount);
		}
		List<PartBreakReward> copy = new ArrayList<>(rewards.size());
		for (PartBreakReward reward : rewards) {
			copy.add(Objects.requireNonNull(reward, "reward"));
		}
		synchronized (LOCK) {
			if (DEFINITIONS.containsKey(sourceType)) {
				throw new IllegalStateException("Duplicate carve definition for " + sourceType);
			}
			DEFINITIONS.put(sourceType, new CarveDefinition(sourceType, baseCount, List.copyOf(copy)));
		}
	}

	// 查询原实体类型的剥取定义.
	public static Optional<CarveDefinition> get(EntityType<?> sourceType) {
		Objects.requireNonNull(sourceType, "sourceType");
		synchronized (LOCK) {
			return Optional.ofNullable(DEFINITIONS.get(sourceType));
		}
	}

	// 追加玩家剥取次数修正器，按登记顺序依次执行.
	public static void addCountModifier(CarveCountModifier modifier) {
		Objects.requireNonNull(modifier, "modifier");
		synchronized (LOCK) {
			COUNT_MODIFIERS.add(modifier);
		}
	}

	// 应用全部剥取次数修正器并将结果夹为非负值.
	public static int applyCountModifiers(ServerPlayer player, EntityType<?> sourceType, int baseCount, Entity corpse) {
		List<CarveCountModifier> snapshot;
		synchronized (LOCK) {
			snapshot = List.copyOf(COUNT_MODIFIERS);
		}
		int count = baseCount;
		for (CarveCountModifier modifier : snapshot) {
			count = modifier.modify(player, sourceType, count, corpse);
			if (count < 0) {
				count = 0;
			}
		}
		return count;
	}

	// 清空剥取注册，仅用于纯 Java 自检隔离.
	public static void clearForTests() {
		synchronized (LOCK) {
			DEFINITIONS.clear();
			COUNT_MODIFIERS.clear();
		}
	}
}