package top.matcha.somatics.api.damage;

/**
 * 受击结算管线的固定阶段顺序（名称与阶段划分已于 2026-12-28 定稿）.
 */
public enum ResolutionStage {
    /** 校验输入, 构造上下文, 触发可取消的 DamageReceiveEvent. */
    RECEIVE,
    /** 按 (tick, dedupeKey 身份, 目标 UUID, 目标范围) 查重并登记. */
    DEDUPLICATE,
    /** 肉质/属性吸收, 跳过固定/百分比与 IGNORE_HITZONE. */
    HITZONE,
    /** 物理通道防御力倍率. */
    DEFENSE,
    /** 属性通道耐性倍率. */
    ELEMENT_RESISTANCE,
    /** 受伤修正器链. */
    DAMAGE_MODIFIER,
    /** 弹刀阶段（规则表尚未接入, 本阶段接受外部处理器与 DamageDeflectedEvent）. */
    DEFLECTION,
    /** 护盾阶段：免伤屏障整击无效/弹开, 或耐久护盾命中路由. */
    SHIELD,
    /** 逐通道最终取整与汇总, DamageCalculatedEvent 可在提交前改写/取消. */
    FINAL_DAMAGE,
    /** 部位耐久与生命提交（第 4 步为占位, 第 5 步接入现有部位与生命）. */
    DURABILITY_HEALTH,
    /** 冲击与硬直处理（第 4 步占位）. */
    STAGGER,
    /** 异常/积蓄计数处理（第 4 步占位）. */
    ACCUMULATION,
    /** 部位破坏后处理（第 4 步占位）. */
    PART_BREAK,
    /** 冻结回执并发布 DamageResolvedEvent. */
    RECEIPT
}