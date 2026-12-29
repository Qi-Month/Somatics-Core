package top.matcha.somatics.common.parts;

import lombok.Getter;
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

import java.util.Set;

public class BodyPartEntity extends PartEntity<LivingEntity> {
	@Getter
	private final BodyPartDefinition definition;
	@Getter
	private final int slotIndex;
	// 该碰撞箱所属部位定义内的碰撞箱下标（0..boxCount-1）.
	@Getter
	private final int boxIndex;
	// 该碰撞箱在宿主全部部位碰撞箱中的展开下标, 用于 partId = 宿主 id + …
	@Getter
	private final int flatIndex;
	private EntityDimensions size = EntityDimensions.fixed(0.0F, 0.0F);

	public BodyPartEntity(LivingEntity host, BodyPartDefinition definition, int slotIndex, int boxIndex, int flatIndex) {
		super(host);
		this.definition = definition;
		this.slotIndex = slotIndex;
		this.boxIndex = boxIndex;
		this.flatIndex = flatIndex;
		setId(host.getId() + 1 + flatIndex);
		applyInactiveBox();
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

	public Set<ResourceLocation> getPartTags() {
		return definition.tags();
	}

	// 当前阶段下标（服务端权威状态, 客户端为同步快照）.
	public int getStageIndex() {
		PartState state = state();
		return state == null ? 0 : state.stageIndex();
	}

	// 当前阶段剩余耐久.
	public float getRemainingDurability() {
		PartState state = state();
		return state == null ? 0.0F : state.durability();
	}

	// 当前阶段满耐久.
	public float getCurrentStageMaxDurability() {
		PartState state = state();
		return state == null ? 0.0F : state.currentStageMaxDurability();
	}

	// 当前阶段耐久百分比 0..1.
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

	// 供 top.matcha.somatics.api.parts.PartBreakE…
	public void setRemainingDurabilityFromBreakEvent(float value) {
		PartAttachment attachment = PartAttachments.get(getParent());
		if (attachment != null) {
			attachment.setRemainingDurabilityForEvent(this, value);
		}
	}

	// 写入本 tick 生效的包围盒并同步位置/尺寸.
	void applyBox(AABB box) {
		capturePreviousPosition();
		float width = (float) (box.maxX - box.minX);
		float height = (float) (box.maxY - box.minY);
		size = EntityDimensions.fixed(width, height);
		double centerX = (box.minX + box.maxX) * 0.5D;
		double centerZ = (box.minZ + box.maxZ) * 0.5D;
		setPos(centerX, box.minY, centerZ);
		setBoundingBox(box);
	}

	// 收缩为零尺寸并把碰撞箱停在宿主当前位置; 失活后由运行期保证不再重复调用刷新.
	void applyInactiveBox() {
		capturePreviousPosition();
		size = EntityDimensions.fixed(0.0F, 0.0F);
		double x = getParent().getX();
		double y = getParent().getY();
		double z = getParent().getZ();
		setPos(x, y, z);
		setBoundingBox(new AABB(x, y, z, x, y, z));
	}

	// 同时记录 vanilla 与 Forge 多部件渲染使用的两组旧位置；Forge F…
	private void capturePreviousPosition() {
		double previousX = getX();
		double previousY = getY();
		double previousZ = getZ();
		xo = previousX;
		yo = previousY;
		zo = previousZ;
		xOld = previousX;
		yOld = previousY;
		zOld = previousZ;
	}

	private PartState state() {
		PartAttachment attachment = PartAttachments.get(getParent());
		return attachment == null ? null : attachment.stateForBox(this);
	}
}