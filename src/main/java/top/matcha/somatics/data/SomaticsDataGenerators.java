package top.matcha.somatics.data;

import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.data.event.GatherDataEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;

/**
 * 本库服务端数据生成的统一入口：由模组事件总线自动订阅, 仅在 runData 时注册 Provider.
 */
@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SomaticsDataGenerators {

    private SomaticsDataGenerators() {
    }

    @SubscribeEvent
    public static void gatherData(GatherDataEvent event) {
        if (!event.includeServer()) {
            return;
        }
        DataGenerator generator = event.getGenerator();
        PackOutput output = generator.getPackOutput();
        ExistingFileHelper existingFileHelper = event.getExistingFileHelper();
        SomaticsDamageTypeProvider damageTypes = new SomaticsDamageTypeProvider(output, event.getLookupProvider());
        generator.addProvider(true, damageTypes);
        CompletableFuture<HolderLookup.Provider> lookupWithDamageTypes = damageTypes.getRegistryProvider();
        generator.addProvider(true, new SomaticsDamageTypeTagsProvider(output, lookupWithDamageTypes, existingFileHelper));
    }
}