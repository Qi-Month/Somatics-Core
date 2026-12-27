package top.matcha.somatics.common.parts;

import java.util.Objects;
import top.matcha.somatics.api.parts.BodyPartDefinition;
import top.matcha.somatics.api.parts.BreakBehavior;
import top.matcha.somatics.api.parts.BreakStage;

/**
 * 单个部位的运行期状态机（纯 Java, 不依赖 Minecraft 类, 便于离线自检）.
 *
 * <p>状态字段：当前阶段下标 stageIndex（完全破坏或切断时为阶段总数）、当前阶段剩余耐久 durability、
 * 是否完全破坏 broken、是否失活切断 severed, 以及 enabled / pickable / breakable 开关（可由 PartStateApi 手动控制）.
 * 未配置任何阶段的部位视为不可破坏：broken 恒为 false, durability 恒为 0。</p>
 */
public final class PartState {

    private final BodyPartDefinition definition;
    private int stageIndex;
    private float durability;
    private boolean broken;
    private boolean severed;
    private boolean enabled = true;
    private boolean pickable = true;
    private boolean breakable = true;

    public PartState(BodyPartDefinition definition) {
        this.definition = Objects.requireNonNull(definition, "definition");
        reset();
    }

    /**
     * 恢复到初始状态：第一阶段满耐久, 未破坏、未切断、启用且可命中.
     */
    public void reset() {
        this.enabled = true;
        this.pickable = true;
        this.breakable = true;
        resetStage();
    }

    /**
     * 仅重置阶段进度与破坏状态, 保留 enabled / pickable / breakable 开关.
     */
    public void resetStage() {
        this.broken = false;
        this.severed = false;
        if (definition.stages().isEmpty()) {
            this.stageIndex = 0;
            this.durability = 0.0F;
        } else {
            this.stageIndex = 0;
            this.durability = definition.stages().get(0).durability();
        }
    }

    public BodyPartDefinition definition() {
        return definition;
    }

    public int stageIndex() {
        return stageIndex;
    }

    public int stageCount() {
        return definition.stages().size();
    }

    public float durability() {
        return durability;
    }

    public boolean broken() {
        return broken;
    }

    public boolean severed() {
        return severed;
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean pickable() {
        return pickable;
    }

    public boolean breakable() {
        return breakable;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void setPickable(boolean pickable) {
        this.pickable = pickable;
    }

    public void setBreakable(boolean breakable) {
        this.breakable = breakable;
    }

    /**
     * 写入三项运行期开关（用于按快照恢复）.
     */
    public void applyControls(boolean enabled, boolean pickable, boolean breakable) {
        this.enabled = enabled;
        this.pickable = pickable;
        this.breakable = breakable;
    }

    /**
     * 当前是否存在可扣耐久的阶段（未完全破坏、未切断且有阶段）.
     */
    public boolean canTakeStageDamage() {
        return enabled && breakable && !broken && !severed && stageIndex >= 0 && stageIndex < definition.stages().size();
    }

    /**
     * 当前阶段定义；不可破坏、已完全破坏或已切断时返回 null.
     */
    public BreakStage currentStage() {
        if (broken || severed || stageIndex < 0 || stageIndex >= definition.stages().size()) {
            return null;
        }
        return definition.stages().get(stageIndex);
    }

    /**
     * 当前阶段满耐久；无当前阶段时为 0.
     */
    public float currentStageMaxDurability() {
        BreakStage stage = currentStage();
        return stage == null ? 0.0F : stage.durability();
    }

    /**
     * 当前阶段耐久百分比（0..1）；已破坏、已切断为 0, 不可破坏部位为 1.
     */
    public float durabilityPercent() {
        if (broken || severed) {
            return 0.0F;
        }
        BreakStage stage = currentStage();
        if (stage == null) {
            return 1.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, durability / stage.durability()));
    }

    /**
     * 写入当前阶段耐久并夹到 0..当前阶段满值.
     *
     * @throws IllegalArgumentException value 非有限数
     */
    public void setDurability(float value) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("Durability must be finite, got " + value);
        }
        BreakStage stage = currentStage();
        if (stage == null) {
            this.durability = 0.0F;
            return;
        }
        this.durability = Math.max(0.0F, Math.min(stage.durability(), value));
    }

    /**
     * 完成当前阶段并推进状态机.
     *
     * <p>当前阶段行为为 SEVER 或已是最后一个阶段：进入完全破坏, stageIndex 置为阶段总数；
     * SEVER 时同时置 severed。否则进入下一阶段并把耐久重置为该阶段满值。
     * 返回刚刚完成的阶段定义；当前没有可完成阶段时返回 null。</p>
     */
    public BreakStage completeCurrentStage() {
        BreakStage current = currentStage();
        if (current == null) {
            return null;
        }
        if (current.behavior() == BreakBehavior.SEVER || stageIndex >= definition.stages().size() - 1) {
            this.broken = true;
            this.severed = current.behavior() == BreakBehavior.SEVER;
            this.stageIndex = definition.stages().size();
            this.durability = 0.0F;
        } else {
            this.stageIndex++;
            this.durability = definition.stages().get(this.stageIndex).durability();
        }
        return current;
    }

    /**
     * 从持久化/同步快照恢复状态；非法或不一致的字段会被规范化.
     *
     * @param loadedStageIndex 存档中的阶段下标, 等于阶段总数表示完全破坏
     * @param loadedDurability 存档中的当前阶段耐久
     * @param loadedSevered    存档中的失活标记
     */
    public void load(int loadedStageIndex, float loadedDurability, boolean loadedSevered) {
        this.enabled = true;
        this.pickable = true;
        this.breakable = true;
        int count = definition.stages().size();
        if (count == 0) {
            this.stageIndex = 0;
            this.durability = 0.0F;
            this.broken = false;
            this.severed = false;
            return;
        }
        int clampedStage = Math.max(0, Math.min(count, loadedStageIndex));
        if (clampedStage >= count) {
            this.stageIndex = count;
            this.durability = 0.0F;
            this.broken = true;
            this.severed = loadedSevered && maySever();
            return;
        }
        this.stageIndex = clampedStage;
        this.broken = false;
        this.severed = false;
        float max = definition.stages().get(clampedStage).durability();
        this.durability = Float.isFinite(loadedDurability) ? Math.max(0.0F, Math.min(max, loadedDurability)) : max;
    }

    private boolean maySever() {
        for (BreakStage stage : definition.stages()) {
            if (stage.behavior() == BreakBehavior.SEVER) {
                return true;
            }
        }
        return false;
    }
}
