package top.matcha.somatics.common.damage;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;

public class SomaticsDamageTypes {

	public static final ResourceLocation SETTLED_DAMAGE_ID =
			ResourceLocation.fromNamespaceAndPath(SomaticsCore.MODID, "settled_damage");

	public static final ResourceKey<DamageType> SETTLED_DAMAGE =
			ResourceKey.create(Registries.DAMAGE_TYPE, SETTLED_DAMAGE_ID);

	private SomaticsDamageTypes() {
	}

	// 判断伤害来源是否为本库内部已结算伤害类型.
	public static boolean isSettledDamage(DamageSource source) {
		return source != null && source.is(SETTLED_DAMAGE);
	}

	// 构造保留直接实体与攻击者的内部已结算伤害源.
	public static DamageSource settledSource(ServerLevel level, @Nullable Entity direct, @Nullable Entity causing) {
		Holder<DamageType> holder = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
				.getHolderOrThrow(SETTLED_DAMAGE);
		return new DamageSource(holder, direct, causing);
	}
}