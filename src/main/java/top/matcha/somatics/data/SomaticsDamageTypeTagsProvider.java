package top.matcha.somatics.data;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.DamageTypeTagsProvider;
import net.minecraft.tags.DamageTypeTags;
import net.minecraftforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.common.damage.SomaticsDamageTypes;

/**
 * 生成内部已结算伤害类型所需的 minecraft:damage_type 标签, 避免本库结算后被原版再次减免.
 */
public final class SomaticsDamageTypeTagsProvider extends DamageTypeTagsProvider {

    public SomaticsDamageTypeTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
                                          @Nullable ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, SomaticsCore.MODID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        this.tag(DamageTypeTags.BYPASSES_ARMOR).add(SomaticsDamageTypes.SETTLED_DAMAGE);
        this.tag(DamageTypeTags.BYPASSES_COOLDOWN).add(SomaticsDamageTypes.SETTLED_DAMAGE);
        this.tag(DamageTypeTags.BYPASSES_EFFECTS).add(SomaticsDamageTypes.SETTLED_DAMAGE);
        this.tag(DamageTypeTags.BYPASSES_ENCHANTMENTS).add(SomaticsDamageTypes.SETTLED_DAMAGE);
        this.tag(DamageTypeTags.BYPASSES_INVULNERABILITY).add(SomaticsDamageTypes.SETTLED_DAMAGE);
        this.tag(DamageTypeTags.BYPASSES_RESISTANCE).add(SomaticsDamageTypes.SETTLED_DAMAGE);
        this.tag(DamageTypeTags.BYPASSES_SHIELD).add(SomaticsDamageTypes.SETTLED_DAMAGE);
    }
}