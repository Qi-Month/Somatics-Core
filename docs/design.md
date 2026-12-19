# Somatics-Core 设计

本文只记录已定稿的规则. 未决事项见 [open-issues.md](open-issues.md), 依赖的 Forge 机制见 [forge-multipart.md](forge-multipart.md).

## 定位

- Forge 1.20.1 库模组, 不依赖 GeckoLib. 模型, 动画与渲染由使用方负责.
- 玩法参考怪物猎人: 实体有总血量与若干可破坏部位, 并可同时处于多种状态.
- 提供五件事: 部位注册, 部位破坏瞬间事件, 部位破坏后事件, 实体状态 tick 事件, 实体状态切换事件.

## 术语

- 部位: 宿主身上可被命中的一块区域, 有自己的肉质, 耐久与破坏阶段.
- 碰撞箱: 一个 PartEntity 实例, 是命中判定的几何体. 一个部位可对应多个碰撞箱.
- 阶段: 部位的一段耐久, 带破坏行为, 部位按阶段顺序破坏.
- 状态: 挂在实体上的计时标签, 同一实体可同时存在多个.

## 部位系统

### 定义与注册

- 代码注册, 按 EntityType 登记部位定义.
- 宿主只限 LivingEntity.
- 每个部位定义包含: 部位 id, 肉质, 阶段列表, 碰撞箱数量, 位置回调.
- 部位实体覆写 isPickable 返回 true (PartEntity 继承 Entity, 默认返回 false), 失活时返回 false.

### 肉质

- 肉质取值 1..100, 是伤害的百分比倍率.
- 部位受到的实际伤害 = 原始伤害 x 肉质 / 100. 100 不减免, 75 造成 75% 伤害.

### 命中结算

1. 伤害落在某个碰撞箱上, 由该碰撞箱所属部位结算.
2. 同一次伤害对同一部位只结算一次. 同一次伤害指同一 tick 内同一个 DamageSource 实例.
3. 实际伤害 = 原始伤害 x 肉质 / 100.
4. 实际伤害从当前阶段的耐久里扣.
5. 宿主总血扣实际伤害, 走原版伤害流程. 部位破坏瞬间事件被取消也照扣, 且只扣一次.
6. 当前阶段耐久归零时触发部位破坏瞬间事件, 可取消.
7. 未取消: 进入下一阶段, 耐久重置为该阶段满值, 触发部位破坏后事件, 不可取消.
8. 阶段耗尽为完全破坏. 完全破坏后命中照扣总血, 不再有阶段事件.
9. 瞬间事件被取消时 lib 不改耐久, 由使用方在事件里自行设置. 部位不推进阶段.

### 破坏行为

- 每个阶段带一个破坏行为, 取值 BREAK 或 SEVER.
- BREAK: 部位破坏, 碰撞箱保留, 后续命中照扣总血.
- SEVER: 部位失活, isPickable 置 false, 近战与投射物都不再命中. 碰撞箱不从 getParts() 里移除, 原因见 forge-multipart.md.
- SEVER 阶段可在定义里指定残肢实体类型, lib 负责生成残肢. 未指定时由使用方在事件里自行处理.

### 多碰撞箱

- 一个部位可挂多个碰撞箱, 实现为多个 PartEntity 实例共享同一部位 id. 耐久, 阶段, 破坏状态按部位共享, 碰撞箱只承担几何.
- 碰撞箱数量在注册时定死, 运行期只能改位置与尺寸. 原因见 forge-multipart.md.
- 本 tick 不用的碰撞箱把尺寸缩为 0 并置 isPickable 为 false.
- 事件里带命中的碰撞箱索引.

### 位置回调

- 部位位置由定义上的位置回调提供. 每 tick 客户端与服务端各调用一次, lib 把结果写回 PartEntity 的位置与尺寸.
- lib 不读取动画数据. 跟随骨骼或动画的部位由使用方在回调里用同一套参数自行计算. 服务端不跑动画, 计算须能在两端复现.
- 失活部位不再刷新位置.

### 同步与持久化

- 部位阶段, 耐久, 破坏状态同步到客户端.
- 数据写入宿主 PersistentData, 随存档保存.

### 事件

- 部位事件只在服务端触发.
- 破坏瞬间事件可取消, 带剩余耐久 setter.
- 破坏后事件不可取消.

## 状态系统

### 规则

- 一个实体可同时处于多个状态.
- 状态由 API 添加与移除, lib 不提供条件系统.
- 时长由 lib 计时: 添加时给出 durationTicks, -1 为永久, 倒计时归零自动移除.
- 对已存在的状态再次添加: 刷新时长, 不重发进入事件.

### 事件

- 状态事件只在服务端触发.
- 状态 tick 事件: 每个活跃状态每 tick 触发一次.
- 状态切换拆成进入事件与退出事件: 进入可取消, 退出不可取消.
- 进入事件被取消时状态不加入, 不参与 tick, 添加接口返回 false.
- 取消用于拦截: 例如怪物处于特殊阶段时, 取消进入事件让眩晕, 闪光等状态加不上.
- 退出事件在时长归零或 API 移除时触发.

### 同步与持久化

- 活跃状态集合与剩余时长同步到客户端.
- 数据写入宿主 PersistentData, 随存档保存.

## API 草案

类名与签名都是提案, 未定稿.

```java
BodyPartRegistry.register(EntityType<? extends LivingEntity> type, BodyPartDefinition... parts);

record BodyPartDefinition(ResourceLocation id, int hitzone, List<BreakStage> stages, int boxCount, PartPositioner positioner) {}

record BreakStage(float durability, BreakBehavior behavior, @Nullable EntityType<?> severedEntity) {}

enum BreakBehavior { BREAK, SEVER }

@FunctionalInterface
interface PartPositioner {
    AABB[] resolve(LivingEntity host, BodyPartEntity part, float partialTick);
}

EntityStateRegistry.register(ResourceLocation id);

EntityStateApi.add(LivingEntity entity, ResourceLocation state, int durationTicks); // 返回 boolean
EntityStateApi.remove(LivingEntity entity, ResourceLocation state);
EntityStateApi.has(LivingEntity entity, ResourceLocation state);
EntityStateApi.getRemainingTicks(LivingEntity entity, ResourceLocation state);
```

```java
PartBreakEvent implements ICancellableEvent {
    BodyPartEntity getPart();
    BreakStage getStage();
    float getRemainingDurability();
    void setRemainingDurability(float value);
    int getBoxIndex();
    DamageSource getDamageSource();
}

PartBrokenEvent ...

EntityStateTickEvent { 
	LivingEntity getEntity(); 
	ResourceLocation getState(); 
	int getRemainingTicks();
}

EntityStateEnteredEvent implements ICancellableEvent {
	LivingEntity getEntity();
	ResourceLocation getState();
	int getDurationTicks();
}

EntityStateExitedEvent { 
	LivingEntity getEntity();
	ResourceLocation getState();
}
```

## 实现要点

- 部位: mixin 接管 isMultipartEntity 与 getParts, 按注册的类型返回对应的部位实体.
- 命中入口: 部位实体的 hurt.
- 结算去重表挂在宿主上, 宿主 tick 结束时清空.
- 状态计时: mixin 挂在 LivingEntity.tick.
- 网络同步使用一个 SimpleChannel.
- 残肢由 lib 生成.