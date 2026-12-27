package top.matcha.somatics;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import top.matcha.somatics.client.ClientPartSync;
import top.matcha.somatics.common.network.SomaticsNetwork;
import top.matcha.somatics.common.parts.PartEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(SomaticsCore.MODID)
public class SomaticsCore {
	public static final String MODID = "somatics_core";
	public static final String NAME = "Somatics Core";
	public static final Logger LOGGER = LogManager.getLogger(NAME);

	public SomaticsCore(FMLJavaModLoadingContext context) {
		IEventBus bus = context.getModEventBus();
		SomaticsNetwork.register();
		MinecraftForge.EVENT_BUS.addListener(PartEvents::onStartTracking);
		MinecraftForge.EVENT_BUS.addListener(PartEvents::onLivingDeath);
		DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientPartSync::register);
	}

	public static ResourceLocation loadResource(String path) {
		return ResourceLocation.fromNamespaceAndPath(MODID, path);
	}
}
