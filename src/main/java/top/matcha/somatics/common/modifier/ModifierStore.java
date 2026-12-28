package top.matcha.somatics.common.modifier;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import top.matcha.somatics.api.modifier.ModifierEntry;
import top.matcha.somatics.api.modifier.ModifierOperation;

/**
 * 按实体 UUID 存储修正器记录的内存账本, 与服务端 tick 的到期推进.
 *
 * <p>同一目标的同一 {@code (key, sourceId)} 只保留一条记录；再次添加覆盖旧记录的运算,
 * 数值, 优先级与剩余时长, 但保留该记录首次注册时在注册顺序中的位次（先移除再添加才会排到末尾）.
 * 读取按注册先后返回不可变快照, 供修正器链做同优先级排序.</p>
 *
 * <p>时长语义：剩余时长 {@code < 0} 永久；{@code 0} 在当前 tick 末的 {@link #tick()} 中移除；
 * 正数在每次 {@link #tick()} 时递减一, 降到 0 即移除. 因此时长 N（N>=1）的修正器在加入当 tick
 * 及之后共 N 个服务端 tick 内生效, 在第 N 个 tick 末移除.</p>
 *
 * <p>本类是纯内存账本, 不依赖 Forge 运行期, 可在纯 JVM 自检中直接驱动；持久化与网络同步由后续步骤补全.</p>
 */
public final class ModifierStore {

    private final Map<UUID, Map<RecordKey, Entry>> targets = new LinkedHashMap<>();

    /**
     * 添加或覆盖一条修正器.
     *
     * @param targetId 目标实体 UUID
     * @param modifier 修正器记录（durationTicks 为本次添加的期望时长）
     * @return 覆盖了已有记录返回 true, 新建返回 false
     */
    public synchronized boolean add(UUID targetId, ModifierEntry modifier) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(modifier, "modifier");
        Map<RecordKey, Entry> entries = targets.get(targetId);
        if (entries == null) {
            entries = new LinkedHashMap<>();
            targets.put(targetId, entries);
        }
        RecordKey recordKey = new RecordKey(modifier.key(), modifier.sourceId());
        Entry existing = entries.get(recordKey);
        if (existing != null) {
            existing.update(modifier);
            return true;
        }
        entries.put(recordKey, new Entry(modifier));
        return false;
    }

    /**
     * 移除指定目标、键与来源的修正器.
     *
     * @param targetId 目标实体 UUID
     * @param key      作用键
     * @param sourceId 来源 id
     * @return 确实移除返回 true
     */
    public synchronized boolean remove(UUID targetId, ResourceLocation key, ResourceLocation sourceId) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(sourceId, "sourceId");
        Map<RecordKey, Entry> entries = targets.get(targetId);
        if (entries == null) {
            return false;
        }
        boolean removed = entries.remove(new RecordKey(key, sourceId)) != null;
        if (entries.isEmpty()) {
            targets.remove(targetId);
        }
        return removed;
    }

    /**
     * 返回目标全部修正器的不可变快照（注册先后）.
     *
     * @param targetId 目标实体 UUID
     * @return 修正器列表；未知目标为空列表
     */
    public synchronized List<ModifierEntry> getModifiers(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        Map<RecordKey, Entry> entries = targets.get(targetId);
        if (entries == null) {
            return List.of();
        }
        List<ModifierEntry> snapshot = new ArrayList<>(entries.size());
        for (Entry entry : entries.values()) {
            snapshot.add(entry.snapshot());
        }
        return List.copyOf(snapshot);
    }

    /**
     * 返回目标在指定键下的修正器不可变快照（注册先后）.
     *
     * @param targetId 目标实体 UUID
     * @param key      作用键
     * @return 修正器列表；无记录为空列表
     */
    public synchronized List<ModifierEntry> getModifiers(UUID targetId, ResourceLocation key) {
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(key, "key");
        Map<RecordKey, Entry> entries = targets.get(targetId);
        if (entries == null) {
            return List.of();
        }
        List<ModifierEntry> snapshot = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (entry.key.equals(key)) {
                snapshot.add(entry.snapshot());
            }
        }
        return List.copyOf(snapshot);
    }

    /**
     * 服务端 tick 末推进全部到期计时：移除时长 0, 递减正时长, 永久记录保持不变.
     */
    public synchronized void tick() {
        Iterator<Map.Entry<UUID, Map<RecordKey, Entry>>> targetIterator = targets.entrySet().iterator();
        while (targetIterator.hasNext()) {
            Map<RecordKey, Entry> entries = targetIterator.next().getValue();
            Iterator<Entry> entryIterator = entries.values().iterator();
            while (entryIterator.hasNext()) {
                Entry entry = entryIterator.next();
                if (entry.remainingTicks < 0) {
                    continue;
                }
                if (entry.remainingTicks <= 1) {
                    entryIterator.remove();
                } else {
                    entry.remainingTicks--;
                }
            }
            if (entries.isEmpty()) {
                targetIterator.remove();
            }
        }
    }

    /**
     * 清除指定目标的全部修正器.
     *
     * @param targetId 目标实体 UUID
     */
    public synchronized void clearTarget(UUID targetId) {
        Objects.requireNonNull(targetId, "targetId");
        targets.remove(targetId);
    }

    /**
     * 清除全部目标的修正器.
     */
    public synchronized void clearAll() {
        targets.clear();
    }

    private record RecordKey(ResourceLocation key, ResourceLocation sourceId) {
    }

    private static final class Entry {

        private final ResourceLocation sourceId;
        private final ResourceLocation key;
        private ModifierOperation operation;
        private double value;
        private int priority;
        private int remainingTicks;

        private Entry(ModifierEntry modifier) {
            this.sourceId = modifier.sourceId();
            this.key = modifier.key();
            this.operation = modifier.operation();
            this.value = modifier.value();
            this.priority = modifier.priority();
            this.remainingTicks = modifier.durationTicks();
        }

        private void update(ModifierEntry modifier) {
            this.operation = modifier.operation();
            this.value = modifier.value();
            this.priority = modifier.priority();
            this.remainingTicks = modifier.durationTicks();
        }

        private ModifierEntry snapshot() {
            return new ModifierEntry(sourceId, key, operation, value, priority, remainingTicks);
        }
    }
}