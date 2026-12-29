package top.matcha.somatics.common.shield;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public class ShieldNbt {
	public static final int VERSION = 1;
	public static final String VERSION_KEY = "version";
	public static final String TEMPLATE_KEY = "template";
	public static final String SOURCE_KEY = "sourceId";
	public static final String REMAINING_TICKS_KEY = "remainingTicks";
	public static final String REMAINING_DURABILITY_KEY = "remainingDurability";

	// 禁止实例化护盾编解码工具.
	private ShieldNbt() {
	}

	// 将护盾模板引用与运行态编码为带版本号的复合标签.
	public static CompoundTag write(ResourceLocation templateId, ResourceLocation sourceId,
			int remainingTicks, double remainingDurability) {
		CompoundTag root = new CompoundTag();
		root.putInt(VERSION_KEY, VERSION);
		root.putString(TEMPLATE_KEY, templateId.toString());
		root.putString(SOURCE_KEY, sourceId.toString());
		root.putInt(REMAINING_TICKS_KEY, remainingTicks);
		root.putDouble(REMAINING_DURABILITY_KEY, remainingDurability);
		return root;
	}

	// 解码护盾持久化标签，字段非法时返回空.
	public static @Nullable PersistedShield read(@Nullable CompoundTag root) {
		if (root == null || !root.contains(VERSION_KEY, Tag.TAG_INT) || root.getInt(VERSION_KEY) != VERSION) {
			return null;
		}
		if (!root.contains(TEMPLATE_KEY, Tag.TAG_STRING) || !root.contains(SOURCE_KEY, Tag.TAG_STRING)) {
			return null;
		}
		ResourceLocation templateId = ResourceLocation.tryParse(root.getString(TEMPLATE_KEY));
		ResourceLocation sourceId = ResourceLocation.tryParse(root.getString(SOURCE_KEY));
		int remainingTicks = root.getInt(REMAINING_TICKS_KEY);
		double remainingDurability = root.getDouble(REMAINING_DURABILITY_KEY);
		if (templateId == null || sourceId == null || remainingTicks < -1
				|| !Double.isFinite(remainingDurability) || remainingDurability < 0.0D) {
			return null;
		}
		return new PersistedShield(templateId, sourceId, remainingTicks, remainingDurability);
	}

	@Getter
	@Accessors(fluent = true)
	@EqualsAndHashCode
	@ToString
	public static class PersistedShield {
		private final ResourceLocation templateId;
		private final ResourceLocation sourceId;
		private final int remainingTicks;
		private final double remainingDurability;

		// 解码后的护盾持久化记录.
		public PersistedShield(ResourceLocation templateId, ResourceLocation sourceId,
				int remainingTicks, double remainingDurability) {
			this.templateId = Objects.requireNonNull(templateId, "templateId");
			this.sourceId = Objects.requireNonNull(sourceId, "sourceId");
			this.remainingTicks = remainingTicks;
			this.remainingDurability = remainingDurability;
		}
	}
}