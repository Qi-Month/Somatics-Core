package top.matcha.somatics.api.shield;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class DurabilityShieldSpec implements ShieldSpec {
	private final ResourceLocation sourceId;
	private final int durationTicks;
	private final double maxDurability;
	private final int boxCount;
	private final ShieldPositioner positioner;
	private final Map<ResourceLocation, Integer> hitzones;

	public static final int DEFAULT_HITZONE = 100;

	public static final int MIN_HITZONE = 0;

	public static final int MAX_HITZONE = 100;

	// 耐久护盾部位规格：怪物在指定状态下额外生成的受击部位.
	public DurabilityShieldSpec(ResourceLocation sourceId, int durationTicks, double maxDurability, int boxCount, ShieldPositioner positioner, Map<ResourceLocation, Integer> hitzones) {
		Objects.requireNonNull(sourceId, "sourceId");
		if (!Double.isFinite(maxDurability) || maxDurability <= 0.0D) {
			throw new IllegalArgumentException("maxDurability must be finite and > 0, got " + maxDurability);
		}
		if (boxCount < 1) {
			throw new IllegalArgumentException("Durability shield " + sourceId
					+ " must declare at least one collision box, got " + boxCount);
		}
		Objects.requireNonNull(positioner, "positioner");
		Objects.requireNonNull(hitzones, "hitzones");
		Map<ResourceLocation, Integer> hitzoneCopy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Integer> entry : hitzones.entrySet()) {
			ResourceLocation damageTypeTag = Objects.requireNonNull(entry.getKey(), "shield hitzone damage type tag");
			Integer value = Objects.requireNonNull(entry.getValue(), "shield hitzone value for " + damageTypeTag);
			if (value < MIN_HITZONE || value > MAX_HITZONE) {
				throw new IllegalArgumentException("Hitzone for " + damageTypeTag + " on durability shield "
						+ sourceId + " must be within " + MIN_HITZONE + ".." + MAX_HITZONE + ", got " + value);
			}
			hitzoneCopy.put(damageTypeTag, value);
		}
		hitzones = Collections.unmodifiableMap(hitzoneCopy);

		this.sourceId = sourceId;
		this.durationTicks = durationTicks;
		this.maxDurability = maxDurability;
		this.boxCount = boxCount;
		this.positioner = positioner;
		this.hitzones = hitzones;
	}

	// 兼容旧构造：未配置护盾肉质表, 所有伤害类型按默认 100 处理.
	public DurabilityShieldSpec(ResourceLocation sourceId, int durationTicks, double maxDurability,
								int boxCount, ShieldPositioner positioner) {
		this(sourceId, durationTicks, maxDurability, boxCount, positioner, Map.of());
	}

	// 查询护盾自身对某伤害类型标签的肉质百分比.
	public int hitzoneFor(@Nullable ResourceLocation damageTypeTag) {
		if (damageTypeTag == null) {
			return DEFAULT_HITZONE;
		}
		return hitzones.getOrDefault(damageTypeTag, DEFAULT_HITZONE);
	}

	@Override
	public ShieldType getShieldType() {
		return ShieldType.DURABILITY;
	}
}