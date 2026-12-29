package top.matcha.somatics.api.shield;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.Accessors;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
@ToString
public class ImmunityShieldSpec implements ShieldSpec {
	private final ResourceLocation sourceId;
	private final ShieldFilter filter;
	private final int durationTicks;
	private final ProjectileDisposition projectileDisposition;

	// 免伤屏障规格：匹配的整次受击无效, 无耐久池; 命中投射物时按处置方式处理弹射物.
	public ImmunityShieldSpec(ResourceLocation sourceId, ShieldFilter filter, int durationTicks, ProjectileDisposition projectileDisposition) {
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(filter, "filter");
		Objects.requireNonNull(projectileDisposition, "projectileDisposition");

		this.sourceId = sourceId;
		this.filter = filter;
		this.durationTicks = durationTicks;
		this.projectileDisposition = projectileDisposition;
	}

	@Override
	public ShieldType getShieldType() {
		return ShieldType.IMMUNITY;
	}
}