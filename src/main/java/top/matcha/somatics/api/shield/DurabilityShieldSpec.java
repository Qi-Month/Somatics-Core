package top.matcha.somatics.api.shield;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 耐久护盾部位规格：怪物在指定状态下额外生成的受击部位.
 *
 * <p>该部位拥有自己的碰撞箱, 肉质/属性吸收表与耐久池; 命中它只扣护盾耐久, 不扣本体血量与本体部位耐久,
 * 也不向本体传导冲击, 异常积蓄或部位耐久; 耐久归零即被打碎移除. 贯通投射物可沿轨迹先后/同时命中
 * 护盾碰撞箱与下方本体的碰撞箱, 对护盾造成若干次命中, 对本体另行结算——这属于攻击侧投射物的几何穿透,
 * 不需要护盾侧特性穿透规则.</p>
 *
 * <p>肉质键为伤害类型标签（与 {@code BodyPartDefinition.hitzones} 同口径）, 取值 0..100;
 * 未配置的伤害类型默认 100. 免伤屏障没有耐久与肉质表, 在语义上等价于全伤害肉质 0 与属性吸收 0.</p>
 *
 * @param sourceId      来源 id
 * @param durationTicks 持续时长：负数永久, 0 当前 tick 末到期, 正数 tick 数
 * @param maxDurability 满耐久, 有限且 > 0
 * @param boxCount      碰撞箱数量, >= 1
 * @param positioner    碰撞箱位置回调
 * @param hitzones      护盾自身的肉质/属性吸收表：伤害类型标签 -> 0..100
 */
public record DurabilityShieldSpec(ResourceLocation sourceId,
                                   int durationTicks,
                                   double maxDurability,
                                   int boxCount,
                                   ShieldPositioner positioner,
                                   Map<ResourceLocation, Integer> hitzones) implements ShieldSpec {

    /** 未配置的伤害类型使用的默认护盾肉质百分比. */
    public static final int DEFAULT_HITZONE = 100;
    /** 护盾肉质百分比下限；0 表示该伤害类型对护盾不造成耐久伤害. */
    public static final int MIN_HITZONE = 0;
    /** 护盾肉质百分比上限. */
    public static final int MAX_HITZONE = 100;

    public DurabilityShieldSpec {
        Objects.requireNonNull(sourceId, "sourceId");
        if (!Double.isFinite(maxDurability) || maxDurability <= 0.0D) {
            throw new IllegalArgumentException("maxDurability must be finite and > 0, got " + maxDurability);
        }
        if (boxCount < 1) {
            throw new IllegalArgumentException("Durability shield " + sourceId
                    + " must declare at least one collision box, got " + boxCount);
        }
        Objects.requireNonNull(positioner, "positioner");
        Objects.requireNonNull(hitzones, "hitzones");
        Map<ResourceLocation, Integer> hitzoneCopy = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Integer> entry : hitzones.entrySet()) {
            ResourceLocation damageTypeTag = Objects.requireNonNull(entry.getKey(), "shield hitzone damage type tag");
            Integer value = Objects.requireNonNull(entry.getValue(), "shield hitzone value for " + damageTypeTag);
            if (value < MIN_HITZONE || value > MAX_HITZONE) {
                throw new IllegalArgumentException("Hitzone for " + damageTypeTag + " on durability shield "
                        + sourceId + " must be within " + MIN_HITZONE + ".." + MAX_HITZONE + ", got " + value);
            }
            hitzoneCopy.put(damageTypeTag, value);
        }
        hitzones = Collections.unmodifiableMap(hitzoneCopy);
    }

    /**
     * 兼容旧构造：未配置护盾肉质表, 所有伤害类型按默认 100 处理.
     *
     * @param sourceId      来源 id
     * @param durationTicks 持续时长
     * @param maxDurability 满耐久
     * @param boxCount      碰撞箱数量
     * @param positioner    碰撞箱位置回调
     */
    public DurabilityShieldSpec(ResourceLocation sourceId, int durationTicks, double maxDurability,
                                int boxCount, ShieldPositioner positioner) {
        this(sourceId, durationTicks, maxDurability, boxCount, positioner, Map.of());
    }

    /**
     * 查询护盾自身对某伤害类型标签的肉质百分比.
     *
     * @param damageTypeTag 伤害类型标签；为 null 或未配置时返回 {@value #DEFAULT_HITZONE}
     * @return 0..100 的护盾肉质百分比, 0 表示该伤害类型不造成护盾耐久伤害
     */
    public int hitzoneFor(@Nullable ResourceLocation damageTypeTag) {
        if (damageTypeTag == null) {
            return DEFAULT_HITZONE;
        }
        return hitzones.getOrDefault(damageTypeTag, DEFAULT_HITZONE);
    }

    @Override
    public ShieldType type() {
        return ShieldType.DURABILITY;
    }
}