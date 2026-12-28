package top.matcha.somatics.api.damage;

import java.util.Objects;
import java.util.UUID;
import net.minecraftforge.eventbus.api.Event;

/**
 * 受击结算完成事件（RECEIPT 阶段冻结回执后触发, 只读通知, 服务端）.
 */
public class DamageResolvedEvent extends Event {

    private final UUID targetId;
    private final HitReceipt receipt;

    public DamageResolvedEvent(UUID targetId, HitReceipt receipt) {
        this.targetId = Objects.requireNonNull(targetId, "targetId");
        this.receipt = Objects.requireNonNull(receipt, "receipt");
    }

    public UUID getTargetId() {
        return targetId;
    }

    public HitReceipt getReceipt() {
        return receipt;
    }
}