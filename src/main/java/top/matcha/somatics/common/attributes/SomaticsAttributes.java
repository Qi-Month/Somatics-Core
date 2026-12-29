package top.matcha.somatics.common.attributes;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.attribute.AttributeIds;
import top.matcha.somatics.api.damage.DamageChannelRegistry;

@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class SomaticsAttributes {

	public static final DeferredRegister<Attribute> ATTRIBUTES =
			DeferredRegister.create(ForgeRegistries.ATTRIBUTES, SomaticsCore.MODID);

	public static final RegistryObject<Attribute> DEFENSE =
			// 把属性延迟注册器挂到模组事件总线；属性修改事件由自动订阅处理.
			register(AttributeIds.DEFENSE.getPath(), AttributeIds.DEFENSE_MIN, AttributeIds.DEFENSE_MAX);

	public static final RegistryObject<Attribute> FIRE_RESISTANCE =
			register(AttributeIds.FIRE_RESISTANCE.getPath(), AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);

	public static final RegistryObject<Attribute> WATER_RESISTANCE =
			register(AttributeIds.WATER_RESISTANCE.getPath(), AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);

	public static final RegistryObject<Attribute> THUNDER_RESISTANCE =
			register(AttributeIds.THUNDER_RESISTANCE.getPath(), AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);

	public static final RegistryObject<Attribute> ICE_RESISTANCE =
			register(AttributeIds.ICE_RESISTANCE.getPath(), AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);

	public static final RegistryObject<Attribute> DRAGON_RESISTANCE =
			register(AttributeIds.DRAGON_RESISTANCE.getPath(), AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);

	private static final Map<ResourceLocation, RegistryObject<Attribute>> RESISTANCE_ATTRIBUTES = buildResistanceAttributes();

	private SomaticsAttributes() {
	}

	private static RegistryObject<Attribute> register(String path, double minValue, double maxValue) {
		return ATTRIBUTES.register(path, () -> {
			return new RangedAttribute("attribute.somatics_core." + path, AttributeIds.DEFAULT_VALUE, minValue, maxValue)
					.setSyncable(true);
		});
	}

	private static Map<ResourceLocation, RegistryObject<Attribute>> buildResistanceAttributes() {
		Map<ResourceLocation, RegistryObject<Attribute>> map = new LinkedHashMap<>();
		map.put(DamageChannelRegistry.FIRE, FIRE_RESISTANCE);
		map.put(DamageChannelRegistry.WATER, WATER_RESISTANCE);
		map.put(DamageChannelRegistry.THUNDER, THUNDER_RESISTANCE);
		map.put(DamageChannelRegistry.ICE, ICE_RESISTANCE);
		map.put(DamageChannelRegistry.DRAGON, DRAGON_RESISTANCE);
		return Collections.unmodifiableMap(map);
	}

	public static void register(IEventBus modBus) {
		ATTRIBUTES.register(modBus);
	}

	@SubscribeEvent
	// 为全部拥有属性表的生物类型加上本库的六项属性, 默认值为 0.
	public static void onEntityAttributeModification(EntityAttributeModificationEvent event) {
		Attribute defense = DEFENSE.get();
		for (EntityType<? extends LivingEntity> type : event.getTypes()) {
			event.add(type, defense);
			for (RegistryObject<Attribute> resistance : RESISTANCE_ATTRIBUTES.values()) {
				event.add(type, resistance.get());
			}
		}
	}

	@Nullable
	// 查询内置元素对应的耐性属性对象；自定义元素没有内置属性, 返回 null.
	public static RegistryObject<Attribute> resistanceAttribute(ResourceLocation elementId) {
		Objects.requireNonNull(elementId, "elementId");
		return RESISTANCE_ATTRIBUTES.get(elementId);
	}
}