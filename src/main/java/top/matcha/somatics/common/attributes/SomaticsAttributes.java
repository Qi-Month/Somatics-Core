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

/**
 * 本库独立实体属性（防御力与五种元素耐性）的 Forge 注册入口.
 *
 * <p>属性使用原版 {@link RangedAttribute} 承载基础值与数值夹取, 通过
 * {@link EntityAttributeModificationEvent} 挂到全部拥有属性表的原版/模组生物类型
 * （含玩家）. 本库不读取原版护甲属性, 也不修改原版 {@code Attributes} 的数值.</p>
 */
@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SomaticsAttributes {

    /** 本库属性延迟注册器, 命名空间为 somatics_core. */
    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(ForgeRegistries.ATTRIBUTES, SomaticsCore.MODID);
    /** 物理防御力属性 somatics_core:defense（默认 0, 0..9999）. */
    public static final RegistryObject<Attribute> DEFENSE =
            register(AttributeIds.DEFENSE.getPath(), AttributeIds.DEFENSE_MIN, AttributeIds.DEFENSE_MAX);
    /** 火耐性属性 somatics_core:fire_resistance（默认 0, -100..100）. */
    public static final RegistryObject<Attribute> FIRE_RESISTANCE =
            register(AttributeIds.FIRE_RESISTANCE.getPath(), AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);
    /** 水耐性属性 somatics_core:water_resistance（默认 0, -100..100）. */
    public static final RegistryObject<Attribute> WATER_RESISTANCE =
            register(AttributeIds.WATER_RESISTANCE.getPath(), AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);
    /** 雷耐性属性 somatics_core:thunder_resistance（默认 0, -100..100）. */
    public static final RegistryObject<Attribute> THUNDER_RESISTANCE =
            register(AttributeIds.THUNDER_RESISTANCE.getPath(), AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);
    /** 冰耐性属性 somatics_core:ice_resistance（默认 0, -100..100）. */
    public static final RegistryObject<Attribute> ICE_RESISTANCE =
            register(AttributeIds.ICE_RESISTANCE.getPath(), AttributeIds.RESISTANCE_MIN, AttributeIds.RESISTANCE_MAX);
    /** 龙耐性属性 somatics_core:dragon_resistance（默认 0, -100..100）. */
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

    /**
     * 把属性延迟注册器挂到模组事件总线；属性修改事件由自动订阅处理.
     *
     * @param modBus 模组事件总线
     */
    public static void register(IEventBus modBus) {
        ATTRIBUTES.register(modBus);
    }

    /**
     * 为全部拥有属性表的生物类型加上本库的六项属性, 默认值为 0.
     *
     * @param event Forge 属性修改事件
     */
    @SubscribeEvent
    public static void onEntityAttributeModification(EntityAttributeModificationEvent event) {
        Attribute defense = DEFENSE.get();
        for (EntityType<? extends LivingEntity> type : event.getTypes()) {
            event.add(type, defense);
            for (RegistryObject<Attribute> resistance : RESISTANCE_ATTRIBUTES.values()) {
                event.add(type, resistance.get());
            }
        }
    }

    /**
     * 查询内置元素对应的耐性属性对象；自定义元素没有内置属性, 返回 null.
     *
     * @param elementId 元素 id（如 {@code somatics_core:fire}）
     * @return 耐性属性注册对象；非内置元素为 null
     */
    @Nullable
    public static RegistryObject<Attribute> resistanceAttribute(ResourceLocation elementId) {
        Objects.requireNonNull(elementId, "elementId");
        return RESISTANCE_ATTRIBUTES.get(elementId);
    }
}