package top.matcha.somatics;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import top.matcha.somatics.common.attributes.SomaticsAttributes;
import top.matcha.somatics.common.network.SomaticsNetwork;
import top.matcha.somatics.common.parts.PartEvents;
import top.matcha.somatics.test.SomaticsTestContent;

@Mod(SomaticsCore.MODID)
public class SomaticsCore {
	public static final String MODID = "somatics_core";
	public static final String NAME = "Somatics Core";
	public static final Logger LOGGER = LogManager.getLogger(NAME);

	public SomaticsCore(FMLJavaModLoadingContext context) {
		IEventBus bus = context.getModEventBus();
		SomaticsNetwork.register();
		SomaticsAttributes.register(bus);
		SomaticsTestContent.register();
	}

	public static ResourceLocation loadResource(String path) {
		return ResourceLocation.fromNamespaceAndPath(MODID, path);
	}
}