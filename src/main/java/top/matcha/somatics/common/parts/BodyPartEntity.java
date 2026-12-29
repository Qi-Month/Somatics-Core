package top.matcha.somatics.common.parts;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.entity.PartEntity;
import top.matcha.somatics.api.parts.BodyPartDefinition;

/**
 * 部位碰撞箱实体: 一个实例代表某个部位的一个碰撞箱.
 *
 * <p>继承 Forge {@link PartEntity}, 由宿主每 tick 通过位置回调刷新包围盒；本身不被 tick、不单独保存。
 * 同一部位的多个碰撞箱实体共享同一个 {@link PartState}（阶段、耐久、破坏/失活状态）。
 * 失活或被判定为本 tick 不可用的碰撞箱缩小为零尺寸且 {@link #isPickable()} 为 false。</p>
 */
public class BodyPartEntity extends PartEntity<LivingEntity> {

    private final BodyPartDefinition definition;
    private final int slotIndex;
    private final int boxIndex;
    private final int flatIndex;
    private EntityDimensions size = EntityDimensions.fixed(0.0F, 0.0F);

    public BodyPartEntity(LivingEntity host, BodyPartDefinition definition, int slotIndex, int boxIndex, int flatIndex) {
        super(host);
        this.definition = definition;
        this.slotIndex = slotIndex;
        this.boxIndex = boxIndex;
        this.flatIndex = flatIndex;
        this.setId(host.getId() + 1 + flatIndex);
        this.applyInactiveBox();
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean isPickable() {
        PartAttachment attachment = PartAttachments.get(getParent());
        return attachment != null && attachment.isBoxPickable(this);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return PartAttachments.hurt(this, source, amount);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    public ResourceLocation getPartId() {
        return definition.id();
    }

    public BodyPartDefinition getDefinition() {
        return definition;
    }

    public Set<ResourceLocation> getPartTags() {
        return definition.tags();
    }

    /**
     * 该碰撞箱所属部位定义内的碰撞箱下标（0..boxCount-1）.
     */
    public int getBoxIndex() {
        return boxIndex;
    }

    /**
     * 该碰撞箱在宿主全部部位碰撞箱中的展开下标, 用于 partId = 宿主 id + 1 + flatIndex.
     */
    public int getFlatIndex() {
        return flatIndex;
    }

    public int getSlotIndex() {
        return slotIndex;
    }

    /**
     * 当前阶段下标（服务端权威状态, 客户端为同步快照）.
     */
    public int getStageIndex() {
        PartState state = state();
        return state == null ? 0 : state.stageIndex();
    }

    /**
     * 当前阶段剩余耐久.
     */
    public float getRemainingDurability() {
        PartState state = state();
        return state == null ? 0.0F : state.durability();
    }

    /**
     * 当前阶段满耐久.
     */
    public float getCurrentStageMaxDurability() {
        PartState state = state();
        return state == null ? 0.0F : state.currentStageMaxDurability();
    }

    /**
     * 当前阶段耐久百分比 0..1.
     */
    public float getDurabilityPercent() {
        PartState state = state();
        return state == null ? 0.0F : state.durabilityPercent();
    }

    public boolean isBroken() {
        PartState state = state();
        return state != null && state.broken();
    }

    public boolean isSevered() {
        PartState state = state();
        return state != null && state.severed();
    }

    /**
     * 供 {@link top.matcha.somatics.api.parts.PartBreakEvent#setRemainingDurability(float)} 使用.
     */
    public void setRemainingDurabilityFromBreakEvent(float value) {
        PartAttachment attachment = PartAttachments.get(getParent());
        if (attachment != null) {
            attachment.setRemainingDurabilityForEvent(this, value);
        }
    }

    /**
     * 写入本 tick 生效的包围盒并同步位置/尺寸.
     */
    void applyBox(AABB box) {
        this.capturePreviousPosition();
        float width = (float) (box.maxX - box.minX);
        float height = (float) (box.maxY - box.minY);
        this.size = EntityDimensions.fixed(width, height);
        double centerX = (box.minX + box.maxX) * 0.5D;
        double centerZ = (box.minZ + box.maxZ) * 0.5D;
        this.setPos(centerX, box.minY, centerZ);
        this.setBoundingBox(box);
    }

    /**
     * 收缩为零尺寸并把碰撞箱停在宿主当前位置; 失活后由运行期保证不再重复调用刷新.
     */
    void applyInactiveBox() {
        this.capturePreviousPosition();
        this.size = EntityDimensions.fixed(0.0F, 0.0F);
        double x = getParent().getX();
        double y = getParent().getY();
        double z = getParent().getZ();
        this.setPos(x, y, z);
        this.setBoundingBox(new AABB(x, y, z, x, y, z));
    }

    /**
     * 同时记录 vanilla 与 Forge 多部件渲染使用的两组旧位置；Forge F3+B 的 PartEntity 分支读取 xOld/yOld/zOld.
     */
    private void capturePreviousPosition() {
        double previousX = this.getX();
        double previousY = this.getY();
        double previousZ = this.getZ();
        this.xo = previousX;
        this.yo = previousY;
        this.zo = previousZ;
        this.xOld = previousX;
        this.yOld = previousY;
        this.zOld = previousZ;
    }

    private PartState state() {
        PartAttachment attachment = PartAttachments.get(getParent());
        return attachment == null ? null : attachment.stateForBox(this);
    }
}
