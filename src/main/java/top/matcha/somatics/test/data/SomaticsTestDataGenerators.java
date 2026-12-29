package top.matcha.somatics.test.data;

import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraftforge.data.event.GatherDataEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import top.matcha.somatics.SomaticsCore;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class SomaticsTestDataGenerators {

	// 禁止实例化数据生成入口
	private SomaticsTestDataGenerators() {
	}

		@SubscribeEvent
	// 注册测试用斩击伤害类型标签
	public static void gatherData(GatherDataEvent event) {
		if (!event.includeServer()) {
			return;
		}
		DataGenerator generator = event.getGenerator();
		PackOutput output = generator.getPackOutput();
		generator.addProvider(true, new SomaticsTestDamageTypeTagsProvider(output, event.getLookupProvider(),
				event.getExistingFileHelper()));
	}
}