package top.matcha.somatics.api.parts;

import java.util.Objects;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;
import top.matcha.somatics.common.parts.BodyPartEntity;

/**
 * 部位破坏瞬间事件（Pre）: 当前阶段耐久即将归零时在服务端触发, 可取消.
 *
 * <p>取消语义：取消后本库不推进阶段、不触发 {@link PartBrokenEvent}；
 * 若监听者调用过 {@link #setRemainingDurability(float)}, 当前阶段耐久采用监听者写入的值（限定 0..该阶段满值）；
 * 未调用时耐久保持命中前值。事件未被取消时, 本库忽略 setter 并正常推进阶段/进入完全破坏。
 * 宿主总血仍按本次命中扣减一次, 不因事件被取消而免除。</p>
 *
 * <p>本库只在服务端触发该事件。宿主死亡导致的部位数据清空不会触发本事件。</p>
 */
@Cancelable
public class PartBreakEvent extends Event {

    private final BodyPartEntity part;
    private final BreakStage stage;
    private float remainingDurability;
    private boolean remainingDurabilityOverridden;
    private final int boxIndex;
    private final DamageSource damageSource;

    public PartBreakEvent(BodyPartEntity part, BreakStage stage, float remainingDurability, int boxIndex, DamageSource damageSource) {
        this.part = Objects.requireNonNull(part, "part");
        this.stage = Objects.requireNonNull(stage, "stage");
        this.remainingDurability = Float.isFinite(remainingDurability) ? clamp(remainingDurability, stage) : 0.0F;
        this.boxIndex = boxIndex;
        this.damageSource = Objects.requireNonNull(damageSource, "damageSource");
    }

    /**
     * 命中的部位碰撞箱实体.
     */
    public BodyPartEntity getPart() {
        return part;
    }

    /**
     * 宿主实体.
     */
    public LivingEntity getHost() {
        return part.getParent();
    }

    /**
     * 正在被破坏的阶段定义.
     */
    public BreakStage getStage() {
        return stage;
    }

    /**
     * 当前阶段剩余耐久（初始为 0, 监听者可通过 setter 改写）.
     */
    public float getRemainingDurability() {
        return remainingDurability;
    }

    /**
     * 写入该部位当前阶段剩余耐久并立即生效（夹到 0..该阶段满值）.
     *
     * @throws IllegalArgumentException value 为 NaN 或无穷大
     */
    public void setRemainingDurability(float value) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("Remaining durability must be finite, got " + value);
        }
        float clamped = clamp(value, stage);
        this.remainingDurability = clamped;
        this.remainingDurabilityOverridden = true;
        part.setRemainingDurabilityFromBreakEvent(clamped);
    }

    /**
     * 监听者是否调用过 {@link #setRemainingDurability(float)}.
     */
    public boolean isRemainingDurabilityOverridden() {
        return remainingDurabilityOverridden;
    }

    /**
     * 本次命中落在该部位的碰撞箱下标.
     */
    public int getBoxIndex() {
        return boxIndex;
    }

    /**
     * 造成本次命中的伤害来源.
     */
    public DamageSource getDamageSource() {
        return damageSource;
    }

    private static float clamp(float value, BreakStage stage) {
        return Math.max(0.0F, Math.min(stage.durability(), value));
    }
}
