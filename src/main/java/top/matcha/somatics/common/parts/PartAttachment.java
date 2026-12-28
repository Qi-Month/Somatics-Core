package top.matcha.somatics.common.parts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.entity.PartEntity;
import top.matcha.somatics.SomaticsCore;
import top.matcha.somatics.api.damage.DamagePacket;
import top.matcha.somatics.api.damage.DamageResolver;
import top.matcha.somatics.api.damage.HitReceipt;
import top.matcha.somatics.api.parts.BodyPartDefinition;
import top.matcha.somatics.api.parts.BodyPartRegistry;
import top.matcha.somatics.api.parts.BreakStage;
import top.matcha.somatics.api.parts.PartBreakEvent;
import top.matcha.somatics.api.parts.PartBrokenEvent;
import top.matcha.somatics.api.parts.PartSnapshot;
import top.matcha.somatics.common.damage.VanillaDamageAdapter;
import top.matcha.somatics.common.network.SomaticsNetwork;
import org.jetbrains.annotations.Nullable;

/**
 * 一个 LivingEntity 实例上的全部部位运行期附挂对象.
 *
 * <p>持有按注册定义创建的 BodyPartEntity 数组、每部位状态机、去重表与碰撞箱本 tick 启用表.
 * 服务端权威, 客户端由同步快照更新状态；位置在两端各自通过位置回调计算.</p>
 */
public final class PartAttachment {

    /** 宿主 PersistentData 中保存部位运行期状态的键. */
    public static final String PERSISTENT_KEY = "somatics_core:body_parts";
    private static final int DATA_VERSION = 1;

    private final LivingEntity host;
    private final Slot[] slots;
    private final Map<ResourceLocation, Slot> slotsById;
    private final PartEntity<?>[] allParts;
    private final boolean[] boxActive;

    /**
     * 一次管线部位耐久提交后的实际状态结果.
     *
     * @param stageAfter      提交后的阶段下标
     * @param broken          本次命中是否使部位首次进入完全破坏
     * @param severed         提交后是否处于 SEVER 失活
     * @param durabilityAfter 提交后的当前阶段剩余耐久
     */
    public record DamageCommit(int stageAfter, boolean broken, boolean severed, float durabilityAfter) {
    }

    private static final class Slot {
        private final BodyPartDefinition definition;
        private final PartState state;
        private final BodyPartEntity[] boxes;
        private boolean warned;

        private Slot(BodyPartDefinition definition, BodyPartEntity[] boxes) {
            this.definition = definition;
            this.state = new PartState(definition);
            this.boxes = boxes;
        }
    }

    /**
     * 为宿主创建部位附挂对象；该 EntityType 没有注册任何部位时返回 null.
     */
    @Nullable
    public static PartAttachment create(LivingEntity host) {
        Map<ResourceLocation, BodyPartDefinition> definitions = BodyPartRegistry.getAll(host.getType());
        if (definitions.isEmpty()) {
            return null;
        }
        return new PartAttachment(host, definitions);
    }

    private PartAttachment(LivingEntity host, Map<ResourceLocation, BodyPartDefinition> definitions) {
        this.host = host;
        this.slots = new Slot[definitions.size()];
        this.slotsById = new LinkedHashMap<>();
        List<PartEntity<?>> flat = new ArrayList<>();
        int flatIndex = 0;
        int slotIndex = 0;
        for (BodyPartDefinition definition : definitions.values()) {
            BodyPartEntity[] boxes = new BodyPartEntity[definition.boxCount()];
            for (int boxIndex = 0; boxIndex < boxes.length; boxIndex++) {
                boxes[boxIndex] = new BodyPartEntity(host, definition, slotIndex, boxIndex, flatIndex++);
                flat.add(boxes[boxIndex]);
            }
            Slot slot = new Slot(definition, boxes);
            slots[slotIndex++] = slot;
            slotsById.put(definition.id(), slot);
        }
        this.allParts = flat.toArray(new PartEntity<?>[0]);
        this.boxActive = new boolean[flatIndex];
        if (!host.level().isClientSide) {
            loadPersistent();
        }
        refreshPositions();
    }

    /**
     * 返回宿主 getParts() 使用的稳定数组（内容与顺序在创建后不变）.
     */
    public PartEntity<?>[] partArray() {
        return allParts;
    }

    /**
     * 宿主实体 ID 改变后, 按 partId = hostId + 1 + flatIndex 重算全部部位实体 ID.
     */
    public void refreshEntityIds(int hostId) {
        for (int i = 0; i < allParts.length; i++) {
            allParts[i].setId(hostId + 1 + i);
        }
    }

    /**
     * 宿主 tick 末尾调用：刷新位置与包围盒, 并清空本 tick 的受击去重表.
     */
    public void tick() {
        if (!host.isAlive() || host.isRemoved()) {
            deactivateAllBoxes();
            return;
        }
        refreshPositions();
    }

    /**
     * 清空全部部位运行期数据与 PersistentData 条目, 停用碰撞箱并同步默认状态（死亡清理）.
     */
    public void clearForDeath() {
        if (host.level().isClientSide) {
            return;
        }
        for (Slot slot : slots) {
            slot.state.reset();
        }
        host.getPersistentData().remove(PERSISTENT_KEY);
        deactivateAllBoxes();
        SomaticsNetwork.sendPartSnapshot(host, writeStateTag());
    }

    /**
     * 向指定玩家发送完整状态快照（玩家开始追踪宿主时调用）.
     */
    public void sendSnapshotTo(ServerPlayer player) {
        if (host.level() instanceof ServerLevel) {
            SomaticsNetwork.sendPartSnapshotTo(player, host, writeStateTag());
        }
    }

    /**
     * 由网络包在客户端主线程调用：把快照应用到运行期状态（不写 PersistentData）.
     */
    public void applySnapshot(@Nullable CompoundTag tag) {
        for (Slot slot : slots) {
            slot.state.reset();
        }
        if (tag == null || !tag.contains("version", Tag.TAG_INT) || tag.getInt("version") != DATA_VERSION) {
            return;
        }
        ListTag list = tag.getList("parts", Tag.TAG_COMPOUND);
        Map<String, CompoundTag> entries = new HashMap<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            String id = entry.getString("id");
            if (!id.isEmpty()) {
                entries.putIfAbsent(id, entry);
            }
        }
        for (Slot slot : slots) {
            CompoundTag entry = entries.get(slot.definition.id().toString());
            if (entry == null) {
                continue;
            }
            slot.state.load(entry.getInt("stage"), entry.getFloat("durability"), entry.getBoolean("severed"));
            slot.state.applyControls(readBooleanControl(entry, "enabled"), readBooleanControl(entry, "pickable"),
                    readBooleanControl(entry, "breakable"));
        }
    }

    /**
     * 序列化当前全部部位状态（持久化与网络共用）.
     */
    public CompoundTag writeStateTag() {
        CompoundTag root = new CompoundTag();
        root.putInt("version", DATA_VERSION);
        ListTag list = new ListTag();
        for (Slot slot : slots) {
            CompoundTag entry = new CompoundTag();
            entry.putString("id", slot.definition.id().toString());
            entry.putInt("stage", slot.state.stageIndex());
            entry.putFloat("durability", slot.state.durability());
            entry.putBoolean("severed", slot.state.severed());
            entry.putBoolean("enabled", slot.state.enabled());
            entry.putBoolean("pickable", slot.state.pickable());
            entry.putBoolean("breakable", slot.state.breakable());
            list.add(entry);
        }
        root.put("parts", list);
        return root;
    }

    /**
     * 查询单个部位状态快照.
     */
    public Optional<PartSnapshot> snapshot(ResourceLocation partId) {
        Slot slot = slotsById.get(partId);
        return slot == null ? Optional.empty() : Optional.of(snapshot(slot));
    }

    /**
     * 查询全部部位状态快照（不可变有序 Map）.
     */
    public Map<ResourceLocation, PartSnapshot> snapshotAll() {
        Map<ResourceLocation, PartSnapshot> result = new LinkedHashMap<>();
        for (Slot slot : slots) {
            result.put(slot.definition.id(), snapshot(slot));
        }
        return Collections.unmodifiableMap(result);
    }

    /**
     * 返回全部部位碰撞箱实体的不可变列表.
     */
    public List<BodyPartEntity> partList() {
        List<BodyPartEntity> result = new ArrayList<>(allParts.length);
        for (Slot slot : slots) {
            Collections.addAll(result, slot.boxes);
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * 返回指定部位的全部碰撞箱实体.
     */
    public List<BodyPartEntity> partList(ResourceLocation partId) {
        Slot slot = slotsById.get(partId);
        if (slot == null) {
            return List.of();
        }
        return List.of(slot.boxes);
    }

    /**
     * 手动启用或隐藏部位（仅服务端）；隐藏期间碰撞箱失活且不再刷新位置.
     */
    public void setPartEnabled(ResourceLocation partId, boolean enabled) {
        if (host.level().isClientSide) {
            return;
        }
        Slot slot = slotsById.get(partId);
        if (slot == null) {
            return;
        }
        slot.state.setEnabled(enabled);
        refreshPositions();
        saveAndSync();
    }

    /**
     * 手动开关部位是否可被命中（仅服务端）；不改变启用与阶段状态.
     */
    public void setPartPickable(ResourceLocation partId, boolean pickable) {
        if (host.level().isClientSide) {
            return;
        }
        Slot slot = slotsById.get(partId);
        if (slot == null) {
            return;
        }
        slot.state.setPickable(pickable);
        saveAndSync();
    }

    /**
     * 手动开关部位可破坏性（仅服务端）；关闭后命中只扣宿主总血, 不扣阶段耐久也不触发破坏事件.
     */
    public void setPartBreakable(ResourceLocation partId, boolean breakable) {
        if (host.level().isClientSide) {
            return;
        }
        Slot slot = slotsById.get(partId);
        if (slot == null) {
            return;
        }
        slot.state.setBreakable(breakable);
        saveAndSync();
    }

    /**
     * 手动推进一个阶段（仅服务端）；不触发破坏事件, 不受 breakable 开关限制, 无阶段或已破坏时无效果.
     */
    public void advancePartStage(ResourceLocation partId) {
        if (host.level().isClientSide) {
            return;
        }
        Slot slot = slotsById.get(partId);
        if (slot == null) {
            return;
        }
        BreakStage completed = slot.state.completeCurrentStage();
        if (completed == null) {
            return;
        }
        if (slot.state.severed()) {
            deactivateSlot(slot);
        }
        saveAndSync();
    }

    /**
     * 手动把阶段回退到初始阶段并回满耐久（仅服务端）；保留 enabled / pickable / breakable 开关, 解除破坏与失活.
     */
    public void resetPartStage(ResourceLocation partId) {
        if (host.level().isClientSide) {
            return;
        }
        Slot slot = slotsById.get(partId);
        if (slot == null) {
            return;
        }
        slot.state.resetStage();
        refreshPositions();
        saveAndSync();
    }

    /**
     * 手动修复当前阶段耐久（仅服务端）；amount 须有限且非负, 结果夹到当前阶段满值, 不可破坏或已破坏时无效果.
     */
    public void repairPartDurability(ResourceLocation partId, float amount) {
        if (host.level().isClientSide) {
            return;
        }
        if (!Float.isFinite(amount) || amount < 0.0F) {
            throw new IllegalArgumentException("Repair amount must be finite and >= 0, got " + amount);
        }
        Slot slot = slotsById.get(partId);
        if (slot == null) {
            return;
        }
        BreakStage current = slot.state.currentStage();
        if (current == null || amount == 0.0F) {
            return;
        }
        double target = (double) slot.state.durability() + (double) amount;
        float repaired = target >= (double) current.durability() ? current.durability() : (float) target;
        if (repaired == slot.state.durability()) {
            return;
        }
        slot.state.setDurability(repaired);
        saveAndSync();
    }

    /**
     * 手动完整恢复部位到初始状态（仅服务端）；三项开关恢复为 true, 解除破坏与失活并在宿主存活时重新定位.
     */
    public void restorePart(ResourceLocation partId) {
        if (host.level().isClientSide) {
            return;
        }
        Slot slot = slotsById.get(partId);
        if (slot == null) {
            return;
        }
        slot.state.reset();
        refreshPositions();
        saveAndSync();
    }

    /**
     * 部位碰撞箱当前是否可被命中.
     */
    boolean isBoxPickable(BodyPartEntity box) {
        PartState state = stateForBox(box);
        if (state == null) {
            return false;
        }
        if (!host.isAlive() || host.isRemoved()) {
            return false;
        }
        if (!state.enabled() || !state.pickable() || state.severed()) {
            return false;
        }
        return boxActive[box.getFlatIndex()];
    }

    /**
     * 返回碰撞箱对应的部位状态；碰撞箱不属于本附挂对象时返回 null.
     */
    @Nullable
    PartState stateForBox(BodyPartEntity box) {
        if (box == null) {
            return null;
        }
        int slotIndex = box.getSlotIndex();
        if (slotIndex < 0 || slotIndex >= slots.length) {
            return null;
        }
        Slot slot = slots[slotIndex];
        if (slot.definition != box.getDefinition()) {
            return null;
        }
        int boxIndex = box.getBoxIndex();
        if (boxIndex < 0 || boxIndex >= slot.boxes.length || slot.boxes[boxIndex] != box) {
            return null;
        }
        return slot.state;
    }

    /**
     * 供 PartBreakEvent.setRemainingDurability 回调：写入当前阶段耐久并夹到合法范围.
     */
    void setRemainingDurabilityForEvent(BodyPartEntity box, float value) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("Remaining durability must be finite, got " + value);
        }
        PartState state = stateForBox(box);
        if (state == null || !state.canTakeStageDamage()) {
            return;
        }
        state.setDurability(value);
    }

    /**
     * 服务端原版部位受击入口：转换为单通道伤害包后交给统一管线；由管线去重、肉质/减伤、耐久提交与生命提交.
     */
    boolean hurt(BodyPartEntity part, @Nullable DamageSource source, float amount) {
        if (host.level().isClientSide || source == null) {
            return false;
        }
        if (!Float.isFinite(amount) || amount <= 0.0F) {
            return false;
        }
        if (!host.isAlive() || host.isRemoved() || part.getParent() != host) {
            return false;
        }
        if (!isBoxPickable(part)) {
            return false;
        }
        PartState state = stateForBox(part);
        if (state == null) {
            return false;
        }
        ServerLevel level = (ServerLevel) host.level();
        DamagePacket packet = VanillaDamageAdapter.fromVanillaSource(source, amount, host, part);
        HitReceipt receipt = DamageResolver.resolve(level, packet, host, part, part.getBoxIndex());
        return VanillaDamageAdapter.isHurtHandled(receipt);
    }

    /**
     * 由受击管线在 DURABILITY_HEALTH 阶段调用：扣除当前阶段耐久并触发破坏事件.
     *
     * <p>取消语义与原实现一致：{@link PartBreakEvent} 被取消时若监听者调用过 setter 则写入该值（由事件 setter 立即生效），
     * 否则恢复命中前耐久；未取消时推进阶段/完全破坏并发出 {@link PartBrokenEvent}. 只有实际状态变化才保存并同步.</p>
     *
     * @param hitBox 命中的部位碰撞箱（必须属于本附挂宿主）
     * @param damage 本击对部位耐久的伤害，有限且 >= 0
     * @param source 供部位破坏事件读取的伤害源
     * @return 提交后的实际阶段/破坏/失活/耐久
     */
    public DamageCommit commitDamage(BodyPartEntity hitBox, float damage, DamageSource source) {
        Objects.requireNonNull(hitBox, "hitBox");
        Objects.requireNonNull(source, "source");
        if (hitBox.getParent() != host) {
            throw new IllegalArgumentException("Body part does not belong to attachment host");
        }
        if (!Float.isFinite(damage) || damage < 0.0F) {
            throw new IllegalArgumentException("Part durability damage must be finite and >= 0, got " + damage);
        }
        PartState state = stateForBox(hitBox);
        if (state == null) {
            throw new IllegalArgumentException("Body part box is not part of this attachment");
        }
        if (!state.canTakeStageDamage() || damage <= 0.0F) {
            return new DamageCommit(state.stageIndex(), false, state.severed(), state.durability());
        }
        float previous = state.durability();
        float after = previous - damage;
        if (after > 0.0F && Float.isFinite(after)) {
            state.setDurability(after);
            saveAndSync();
            return new DamageCommit(state.stageIndex(), false, state.severed(), state.durability());
        }
        BreakStage stage = state.currentStage();
        if (stage == null) {
            return new DamageCommit(state.stageIndex(), false, state.severed(), state.durability());
        }
        state.setDurability(0.0F);
        PartBreakEvent breakEvent = new PartBreakEvent(hitBox, stage, 0.0F, hitBox.getBoxIndex(), source);
        MinecraftForge.EVENT_BUS.post(breakEvent);
        if (breakEvent.isCanceled()) {
            if (!breakEvent.isRemainingDurabilityOverridden()) {
                state.setDurability(previous);
            }
            saveAndSync();
            return new DamageCommit(state.stageIndex(), false, state.severed(), state.durability());
        }
        state.completeCurrentStage();
        boolean firstFullyBroken = state.broken();
        PartBrokenEvent brokenEvent = new PartBrokenEvent(hitBox, stage, hitBox.getBoxIndex(), source,
                state.broken(), state.severed());
        MinecraftForge.EVENT_BUS.post(brokenEvent);
        if (state.severed()) {
            deactivateSlot(slots[hitBox.getSlotIndex()]);
        }
        saveAndSync();
        return new DamageCommit(state.stageIndex(), firstFullyBroken, state.severed(), state.durability());
    }

    private PartSnapshot snapshot(Slot slot) {
        PartState state = slot.state;
        boolean alive = host.isAlive() && !host.isRemoved();
        boolean enabled = alive && state.enabled() && !state.severed();
        boolean pickable = enabled && state.pickable() && isSlotPositioned(slot);
        return new PartSnapshot(slot.definition.id(), state.stageIndex(), state.stageCount(), state.durability(),
                state.currentStageMaxDurability(), state.durabilityPercent(), state.broken(), state.severed(),
                enabled, pickable, state.breakable(), slot.boxes.length, slot.definition.tags());
    }

    private boolean isSlotPositioned(Slot slot) {
        for (BodyPartEntity box : slot.boxes) {
            if (boxActive[box.getFlatIndex()]) {
                return true;
            }
        }
        return false;
    }

    private void refreshPositions() {
        if (!host.isAlive() || host.isRemoved()) {
            deactivateAllBoxes();
            return;
        }
        for (Slot slot : slots) {
            if (!slot.state.enabled() || slot.state.severed()) {
                deactivateSlot(slot);
                continue;
            }
            AABB[] resolved;
            try {
                resolved = slot.definition.positioner().resolve(host, 1.0F);
            } catch (RuntimeException exception) {
                warnOnce(slot, "Positioner threw for body part " + slot.definition.id() + " on " + host, exception);
                deactivateSlot(slot);
                continue;
            }
            if (resolved == null || resolved.length != slot.boxes.length) {
                String actual = resolved == null ? "null" : Integer.toString(resolved.length);
                warnOnce(slot, "Positioner for body part " + slot.definition.id() + " returned " + actual
                        + " boxes, expected " + slot.boxes.length + " on " + host, null);
                deactivateSlot(slot);
                continue;
            }
            boolean invalid = false;
            for (int boxIndex = 0; boxIndex < slot.boxes.length; boxIndex++) {
                AABB box = resolved[boxIndex];
                BodyPartEntity partBox = slot.boxes[boxIndex];
                if (!isUsableBox(box)) {
                    invalid = true;
                    deactivateBox(partBox);
                    continue;
                }
                boxActive[partBox.getFlatIndex()] = true;
                partBox.applyBox(box);
            }
            if (invalid) {
                warnOnce(slot, "Positioner for body part " + slot.definition.id()
                        + " returned a non-finite or non-positive box on " + host, null);
            } else {
                slot.warned = false;
            }
        }
    }

    private static boolean isUsableBox(@Nullable AABB box) {
        if (box == null) {
            return false;
        }
        if (!Double.isFinite(box.minX) || !Double.isFinite(box.minY) || !Double.isFinite(box.minZ)
                || !Double.isFinite(box.maxX) || !Double.isFinite(box.maxY) || !Double.isFinite(box.maxZ)) {
            return false;
        }
        return box.maxX - box.minX > 0.0D && box.maxY - box.minY > 0.0D && box.maxZ - box.minZ > 0.0D;
    }

    private void deactivateAllBoxes() {
        for (Slot slot : slots) {
            deactivateSlot(slot);
        }
    }

    private void deactivateSlot(Slot slot) {
        for (BodyPartEntity box : slot.boxes) {
            deactivateBox(box);
        }
    }

    private void deactivateBox(BodyPartEntity box) {
        int flatIndex = box.getFlatIndex();
        if (flatIndex < 0 || flatIndex >= boxActive.length) {
            return;
        }
        if (boxActive[flatIndex]) {
            boxActive[flatIndex] = false;
            box.applyInactiveBox();
        }
    }

    private void warnOnce(Slot slot, String message, @Nullable Throwable error) {
        if (slot.warned) {
            return;
        }
        slot.warned = true;
        if (error == null) {
            SomaticsCore.LOGGER.error("[somatics_core] {}", message);
        } else {
            SomaticsCore.LOGGER.error("[somatics_core] {}", message, error);
        }
    }

    private void loadPersistent() {
        CompoundTag persisted = host.getPersistentData().getCompound(PERSISTENT_KEY);
        if (!persisted.isEmpty()) {
            applySnapshot(persisted);
        }
    }

    private void saveAndSync() {
        if (host.level().isClientSide) {
            return;
        }
        CompoundTag tag = writeStateTag();
        host.getPersistentData().put(PERSISTENT_KEY, tag);
        SomaticsNetwork.sendPartSnapshot(host, tag);
    }

    private static boolean readBooleanControl(CompoundTag entry, String key) {
        if (!entry.contains(key, Tag.TAG_BYTE)) {
            return true;
        }
        return entry.getBoolean(key);
    }

}
