package top.matcha.somatics.api.damage;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 管线中单个伤害通道的可变工作状态（只读视图 + 受阶段权限约束的写入口）.
 *
 * <p>rawDamage 与 flags 可在 DamageCalculatingEvent 的窗口内改写（也允许在 SHIELD 阶段之前由阶段处理器增删标志）;
 * currentDamage 可在 HITZONE 至 FINAL_DAMAGE 的允许阶段由阶段处理器改写; 其它阶段或越界写入抛
 * {@link UnsupportedOperationException}. after* 与 finalDamage 由管线核心维护, 外部只能通过
 * DamageCalculatedEvent 改写最终整数.</p>
 */
public final class ResolutionChannel {

    private final ResolutionContext context;
    private final DamageChannelDefinition definition;
    private final ResourceLocation channelId;
    private final ResourceLocation damageTypeTag;
    private final @Nullable ResourceLocation elementId;
    private final EnumSet<DamageFlag> flags;
    private double rawDamage;
    private double currentDamage;
    private int hitzonePercent = 100;
    private double afterHitzone;
    private double afterDefense;
    private double afterResistance;
    private double afterModifiers;
    private int finalDamage;

    ResolutionChannel(ResolutionContext context, DamageChannelEntry entry, DamageChannelDefinition definition) {
        this.context = Objects.requireNonNull(context, "context");
        Objects.requireNonNull(entry, "entry");
        this.definition = Objects.requireNonNull(definition, "definition");
        this.channelId = entry.channelId();
        this.damageTypeTag = entry.damageTypeTag();
        this.elementId = entry.effectiveElementId();
        this.flags = EnumSet.noneOf(DamageFlag.class);
        this.flags.addAll(entry.flags());
        this.rawDamage = entry.rawDamage();
        this.currentDamage = entry.rawDamage();
    }

    public ResourceLocation channelId() {
        return channelId;
    }

    public DamageChannelKind kind() {
        return definition.kind();
    }

    public ResourceLocation damageTypeTag() {
        return damageTypeTag;
    }

    @Nullable
    public ResourceLocation elementId() {
        return elementId;
    }

    /** 当前原始伤害（float 载体）. */
    public float rawDamage() {
        return (float) rawDamage;
    }

    /** 当前工作伤害值（不是最终整数, 最终值见 {@link #finalDamage()}）. */
    public double currentDamage() {
        return currentDamage;
    }

    /** 当前标志的不可变快照. */
    public Set<DamageFlag> flags() {
        return Collections.unmodifiableSet(EnumSet.copyOf(flags));
    }

    public boolean hasFlag(DamageFlag flag) {
        return flags.contains(Objects.requireNonNull(flag, "flag"));
    }

    public int hitzonePercent() {
        return hitzonePercent;
    }

    public double afterHitzone() {
        return afterHitzone;
    }

    public double afterDefense() {
        return afterDefense;
    }

    public double afterResistance() {
        return afterResistance;
    }

    public double afterModifiers() {
        return afterModifiers;
    }

    public int finalDamage() {
        return finalDamage;
    }

    /**
     * 改写原始伤害（仅 DamageCalculatingEvent 窗口或 HITZONE 之前允许）.
     *
     * @param rawDamage 新的原始伤害, 有限且 >= 0
     */
    public void setRawDamage(float rawDamage) {
        if (!Float.isFinite(rawDamage) || rawDamage < 0.0F) {
            throw new IllegalArgumentException("rawDamage must be finite and >= 0, got " + rawDamage);
        }
        context.ensureRawMutable();
        this.rawDamage = rawDamage;
        this.currentDamage = rawDamage;
        this.finalDamage = 0;
    }

    /**
     * 改写当前工作伤害（仅 HITZONE 至 FINAL_DAMAGE 的允许阶段）.
     *
     * @param value 新的工作伤害, 有限且 >= 0
     */
    public void setCurrentDamage(double value) {
        if (!Double.isFinite(value) || value < 0.0D) {
            throw new IllegalArgumentException("currentDamage must be finite and >= 0, got " + value);
        }
        context.ensureCurrentMutable();
        this.currentDamage = value;
    }

    /**
     * 添加通道标志（DamageCalculatingEvent 窗口或 HITZONE 至 SHIELD 阶段）.
     *
     * @param flag 要添加的标志
     */
    public void addFlag(DamageFlag flag) {
        Objects.requireNonNull(flag, "flag");
        context.ensureFlagsMutable();
        this.flags.add(flag);
    }

    /**
     * 移除通道标志（DamageCalculatingEvent 窗口或 HITZONE 至 SHIELD 阶段）.
     *
     * @param flag 要移除的标志
     */
    public void removeFlag(DamageFlag flag) {
        Objects.requireNonNull(flag, "flag");
        context.ensureFlagsMutable();
        this.flags.remove(flag);
    }

    double rawDamageValue() {
        return rawDamage;
    }

    void setCurrentDamageCore(double value) {
        this.currentDamage = value;
    }

    void setHitzonePercent(int hitzonePercent) {
        this.hitzonePercent = hitzonePercent;
    }

    void setAfterHitzone(double value) {
        this.afterHitzone = value;
    }

    void setAfterDefense(double value) {
        this.afterDefense = value;
    }

    void setAfterResistance(double value) {
        this.afterResistance = value;
    }

    void setAfterModifiers(double value) {
        this.afterModifiers = value;
    }

    void setFinalDamageCore(int finalDamage) {
        this.finalDamage = finalDamage;
    }

    void setFinalDamageFromEvent(int finalDamage) {
        if (finalDamage < 0) {
            throw new IllegalArgumentException("finalDamage must be >= 0, got " + finalDamage);
        }
        context.ensureCalculatedWindow();
        this.finalDamage = finalDamage;
    }

    boolean hasFlagInternal(DamageFlag flag) {
        return flags.contains(flag);
    }

    ChannelReceipt toReceipt() {
        return new ChannelReceipt(channelId, (float) rawDamage, flags(), hitzonePercent,
                (float) afterHitzone, (float) afterDefense, (float) afterResistance, (float) afterModifiers,
                finalDamage);
    }
}