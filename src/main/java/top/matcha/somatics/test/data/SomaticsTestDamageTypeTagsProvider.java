package top.matcha.somatics.test.data;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.DamageTypeTagsProvider;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraftforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.damage.DamageChannelRegistry;

public class SomaticsTestDamageTypeTagsProvider extends DamageTypeTagsProvider {
	// 斩击伤害类型标签
	public static final TagKey<DamageType> SLASH = TagKey.create(Registries.DAMAGE_TYPE, DamageChannelRegistry.SLASH);

	// 创建斩击伤害类型标签生成器
	public SomaticsTestDamageTypeTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
											@Nullable ExistingFileHelper existingFileHelper) {
		super(output, lookupProvider, SomaticsCore.MODID, existingFileHelper);
	}

	// 返回数据生成器显示名
	@Override
	public String getName() {
		return "Somatics test damage type tags";
	}

	// 为原版直接近战伤害类型附加斩击标签
	@Override
	protected void addTags(HolderLookup.Provider provider) {
		this.tag(SLASH).add(DamageTypes.PLAYER_ATTACK, DamageTypes.MOB_ATTACK, DamageTypes.MOB_ATTACK_NO_AGGRO);
	}
}