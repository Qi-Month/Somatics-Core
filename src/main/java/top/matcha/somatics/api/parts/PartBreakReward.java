package top.matcha.somatics.api.parts;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class PartBreakReward {
	private final PartBreakRewardType type;
	private final @Nullable ItemStack itemStack;
	private final @Nullable ResourceLocation lootTableId;
	private final Vec3 offset;

	// 构造一条固定物品或战利品表奖励及相对偏移.
	private PartBreakReward(PartBreakRewardType type, @Nullable ItemStack itemStack,
			@Nullable ResourceLocation lootTableId, Vec3 offset) {
		this.type = Objects.requireNonNull(type, "type");
		this.itemStack = itemStack;
		this.lootTableId = lootTableId;
		this.offset = Objects.requireNonNull(offset, "offset");
		if (!Double.isFinite(offset.x) || !Double.isFinite(offset.y) || !Double.isFinite(offset.z)) {
			throw new IllegalArgumentException("Reward offset must be finite");
		}
	}

	// 创建零偏移的固定物品奖励.
	public static PartBreakReward item(ItemStack stack) {
		return item(stack, Vec3.ZERO);
	}

	// 创建带相对偏移的固定物品奖励.
	public static PartBreakReward item(ItemStack stack, Vec3 offset) {
		Objects.requireNonNull(stack, "stack");
		if (stack.isEmpty()) {
			throw new IllegalArgumentException("Reward item stack must not be empty");
		}
		return new PartBreakReward(PartBreakRewardType.ITEM, stack.copy(), null,
				Objects.requireNonNull(offset, "offset"));
	}

	// 创建零偏移的战利品表奖励.
	public static PartBreakReward lootTable(ResourceLocation tableId) {
		return lootTable(tableId, Vec3.ZERO);
	}

	// 创建带相对偏移的战利品表奖励.
	public static PartBreakReward lootTable(ResourceLocation tableId, Vec3 offset) {
		Objects.requireNonNull(tableId, "tableId");
		return new PartBreakReward(PartBreakRewardType.LOOT_TABLE, null, tableId,
				Objects.requireNonNull(offset, "offset"));
	}
}