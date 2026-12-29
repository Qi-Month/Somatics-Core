package top.matcha.somatics.api.shield;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class ShieldTemplate {
	private final ResourceLocation id;
	private final ShieldType type;
	private final @Nullable ShieldFilter filter;
	private final @Nullable ProjectileDisposition projectileDisposition;
	private final int defaultDurationTicks;
	private final double maxDurability;
	private final int boxCount;
	private final @Nullable ShieldPositioner positioner;
	private final Map<ResourceLocation, Integer> hitzones;
	private final boolean persistable;

	private ShieldTemplate(ResourceLocation id, ShieldType type, @Nullable ShieldFilter filter,
			@Nullable ProjectileDisposition projectileDisposition, int defaultDurationTicks,
			double maxDurability, int boxCount, @Nullable ShieldPositioner positioner,
			Map<ResourceLocation, Integer> hitzones, boolean persistable) {
		this.id = Objects.requireNonNull(id, "id");
		this.type = Objects.requireNonNull(type, "type");
		this.filter = filter;
		this.projectileDisposition = projectileDisposition;
		if (defaultDurationTicks < -1) {
			throw new IllegalArgumentException("defaultDurationTicks must be -1 or >= 0");
		}
		this.defaultDurationTicks = defaultDurationTicks;
		this.maxDurability = maxDurability;
		this.boxCount = boxCount;
		this.positioner = positioner;
		this.hitzones = hitzones;
		this.persistable = persistable;
	}

	// 创建可重建的免伤屏障模板.
	public static ShieldTemplate immunity(ResourceLocation id, ShieldFilter filter,
			ProjectileDisposition disposition, int defaultDurationTicks) {
		Objects.requireNonNull(filter, "filter");
		Objects.requireNonNull(disposition, "disposition");
		return new ShieldTemplate(id, ShieldType.IMMUNITY, filter, disposition, defaultDurationTicks,
				0.0D, 0, null, Map.of(), true);
	}

	// 创建可重建的耐久护盾部位模板.
	public static ShieldTemplate durability(ResourceLocation id, int defaultDurationTicks,
			double maxDurability, int boxCount, ShieldPositioner positioner,
			Map<ResourceLocation, Integer> hitzones) {
		Objects.requireNonNull(positioner, "positioner");
		Objects.requireNonNull(hitzones, "hitzones");
		if (!Double.isFinite(maxDurability) || maxDurability <= 0.0D) {
			throw new IllegalArgumentException("maxDurability must be finite and > 0");
		}
		if (boxCount < 1) {
			throw new IllegalArgumentException("boxCount must be >= 1");
		}
		Map<ResourceLocation, Integer> copy = new LinkedHashMap<>();
		for (Map.Entry<ResourceLocation, Integer> entry : hitzones.entrySet()) {
			copy.put(Objects.requireNonNull(entry.getKey(), "hitzone key"),
					Objects.requireNonNull(entry.getValue(), "hitzone value"));
		}
		return new ShieldTemplate(id, ShieldType.DURABILITY, null, null, defaultDurationTicks,
				maxDurability, boxCount, positioner, Collections.unmodifiableMap(copy), true);
	}

	// 使用模板默认时长创建指定来源的护盾规格.
	public ShieldSpec create(ResourceLocation sourceId) {
		return create(sourceId, defaultDurationTicks);
	}

	// 使用显式时长创建指定来源的护盾规格.
	public ShieldSpec create(ResourceLocation sourceId, int durationTicks) {
		if (type == ShieldType.IMMUNITY) {
			return new ImmunityShieldSpec(sourceId, Objects.requireNonNull(filter, "filter"),
					durationTicks, Objects.requireNonNull(projectileDisposition, "projectileDisposition"));
		}
		return new DurabilityShieldSpec(sourceId, durationTicks, maxDurability, boxCount,
				Objects.requireNonNull(positioner, "positioner"), hitzones);
	}
}