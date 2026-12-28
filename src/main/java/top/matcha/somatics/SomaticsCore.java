package top.matcha.somatics;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import top.matcha.somatics.common.attributes.SomaticsAttributes;
import top.matcha.somatics.common.modifier.ModifierRuntime;
import top.matcha.somatics.common.network.SomaticsNetwork;
import top.matcha.somatics.common.parts.PartEvents;
import top.matcha.somatics.common.shield.ShieldRuntime;

@Mod(SomaticsCore.MODID)
@Mod.EventBusSubscriber(modid = SomaticsCore.MODID)
public class SomaticsCore {
	public static final String MODID = "somatics_core";
	public static final String NAME = "Somatics Core";
	public static final Logger LOGGER = LogManager.getLogger(NAME);

	public SomaticsCore(FMLJavaModLoadingContext context) {
		IEventBus bus = context.getModEventBus();
		SomaticsNetwork.register();
		SomaticsAttributes.register(bus);
	}

	public static ResourceLocation loadResource(String path) {
		return ResourceLocation.fromNamespaceAndPath(MODID, path);
	}
}