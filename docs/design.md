# Somatics-Core 设计方案

> 本文只记录已定稿的设计; 未决事项见 [open_issues.md](open_issues.md); 依赖的 Forge 机制见 [forge_multipart.md](forge_multipart.md).

## 项目定位

- Forge 1.20.1 库模组; 主创已豁免此前不依赖 GeckoLib 的限制, 允许使用 GeckoLib 编辑动作. 模型, 动画与渲染由使用方负责.
- 玩法参考怪物猎人: 实体有总血量与若干可破坏部位, 并可同时处于多种状态.
- 提供五件事: 部位注册, 部位破坏瞬间事件, 部位破坏后事件, 实体状态 tick 事件, 实体状态切换事件.
- 本库只提供 API 与机制, 不注册具体内容(具体怪物部位定义, 肉质数值, 具体状态等均由使用方注册).
- 同时提供玩家状态值(耐力, 翔虫等)的注册与管理 API; 具体状态值由使用方注册.
- 与 MotionValue 的分工见文末跨库衔接.
- 受击侧职责(2026-12-21 分工裁定): 对攻击方完成攻击判定并输出攻击力/伤害包之后的内容做受击结算; 包括部位肉质, 防御力, 属性耐性/吸收等受击减伤, 格挡与受击响应, 阶段耐久与总血, 受击硬直, 异常状态与积蓄值, 以及相应数据接口与结果回执. 具体待裁定细则见 open_issues.md 第19-28条.
- 拆分来源与复用原则(2026-12-21): 本库与 MotionValue 同由 [Dragon-Motion](https://github.com/Rotten-flower/Dragon-Motion) 的 HuntLib 拆分而来; 受击、部位与承伤相关设计优先复用 Dragon-Motion 既有接口与数据模型(Hitzone/HitzoneProvider, PartAnchorProvider, Impact, Combat, HitEvent/HitEventResult, PartBreakEventPre/Post, PartRuleProfile, Ailment/StatusProfile 等), 不重复造轮子; 可复用对照见 [open_issues.md](open_issues.md) 的「Dragon-Motion 复用对照」.

## 术语

- 部位: 宿主身上可被命中的一块区域, 有自己的按伤害类型索引的肉质, 耐久与破坏阶段.
- 碰撞箱: 一个 PartEntity 实例, 是命中判定的几何体. 一个部位可对应多个碰撞箱.
- 阶段: 部位的一段耐久, 带破坏行为, 部位按阶段顺序破坏.
- 状态: 挂在实体上的计时标签, 同一实体可同时存在多个. 状态类型由使用方通过注册 API 注册, 本库不预注册任何具体状态.
- 伤害包: 攻击方完成攻击判定后输出的各伤害通道原始数值, 伤害类型标签与攻击侧标志; 是本库受击结算的输入.
- 受击减伤: 伤害包到达受击方后, 按部位肉质, 防御力, 属性耐性/吸收, 格挡等受击侧规则进行的减免; 其规则细则由使用方注册或使用本库机制, 待裁定项见 open_issues.md.

## 部位系统

### 定义与注册

- 代码注册, 按 EntityType 登记部位定义.
- 宿主只限 LivingEntity.
- 每个部位定义包含: 部位 id, 按伤害类型索引的肉质, 阶段列表, 碰撞箱数量, 位置回调.
- 部位实体覆写 isPickable 返回 true (PartEntity 继承 Entity, 默认返回 false), 失活时返回 false.

### 肉质

- 肉质按伤害类型索引: 每个部位对每种伤害类型各有 1..100 的肉质, 是该类型伤害的百分比倍率.
- 伤害类型以 Minecraft 原版 DamageType 的标签标识; 肉质表的键是 DamageType 标签(ResourceLocation), 可由使用方扩展. MotionValue 的默认伤害类型标签为 motion_value:slash (斩), motion_value:blunt (打), motion_value:projectile (弹).
- 命中时从 DamageSource 的 DamageType 所带标签识别本次伤害类型并取对应肉质; 未匹配已知标签或该类型未配置肉质时使用默认肉质(取值见 open_issues.md).
- 部位受到的实际伤害 = 原始伤害 x 本次伤害类型对应肉质 / 100. 100 不减免, 75 造成 75% 伤害.
- 本库不内置具体肉质数值; 部位的各类型肉质由使用方在部位定义中提供.

### 命中结算

1. 伤害落在某个碰撞箱上, 由该碰撞箱所属部位结算.
2. 同一次伤害对同一部位只结算一次. 同一次伤害指同一 tick 内同一个 DamageSource 实例.
3. 实际伤害 = 原始伤害 x 本次伤害类型对应的肉质 / 100.
4. 实际伤害从当前阶段的耐久里扣.
5. 宿主总血扣实际伤害, 走原版伤害流程. 部位破坏瞬间事件被取消也照扣, 且只扣一次.
6. 当前阶段耐久归零时触发部位破坏瞬间事件, 可取消.
7. 未取消: 进入下一阶段, 耐久重置为该阶段满值, 触发部位破坏后事件, 不可取消.
8. 阶段耗尽为完全破坏. 完全破坏后命中照扣总血, 不再有阶段事件.
9. 瞬间事件被取消时 lib 不改耐久, 由使用方在事件里自行设置. 部位不推进阶段.

### 破坏行为

- 每个阶段带一个破坏行为, 取值 BREAK 或 SEVER.
- BREAK: 部位破坏, 碰撞箱保留, 后续命中照扣总血.
- SEVER: 部位失活, isPickable 置 false, 近战与投射物都不再命中. 碰撞箱不从 getParts() 里移除, 原因见 forge_multipart.md.
- SEVER 阶段可在定义里指定残肢实体类型, lib 负责生成残肢. 未指定时由使用方在事件里自行处理.

### 多碰撞箱

- 一个部位可挂多个碰撞箱, 实现为多个 PartEntity 实例共享同一部位 id. 耐久, 阶段, 破坏状态按部位共享, 碰撞箱只承担几何.
- 碰撞箱数量在注册时定死, 运行期只能改位置与尺寸. 原因见 forge_multipart.md.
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
- 状态类型由使用方通过注册 API 注册; 本库不预注册任何具体状态, 也不内置具体状态的效果.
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

### 状态类型注册与扩展 API

- 本库只提供状态系统的注册与管理 API, 不预注册任何具体状态.
- 使用方通过状态注册 API 登记状态 id, 通过 EntityStateApi 对任意 LivingEntity(玩家与怪物)添加, 移除与查询状态.
- 具体状态(例如异常状态与特殊硬直)的定义, 触发条件, 时长, 数值与效果由使用方提供; 本库只通过状态注册与状态事件暴露扩展点.
- 库负责状态计时, 进入/退出/tick 事件, 取消进入, 同步到客户端与写入宿主 PersistentData.

## 玩家状态值

- 玩家状态值是一类可注册的数值型状态, 例如耐力, 翔虫等; 本库不内置任何具体状态值, 具体状态值由使用方注册.
- 玩家状态值仅指玩家自身的数值型状态, 不包含弹药, 气刃, 属性瓶, 旋律等武器招式资源; 后者归 MotionValue 的武器招式资源 API.
- 每个状态值有唯一 id; 同一玩家的各状态值独立保存当前值. 数值类型, 初始值, 上限与恢复/消耗规则由使用方的注册定义或 API 调用决定(注册字段见 open_issues.md).
- 本库提供玩家状态值的注册, 查询, 设置, 增加, 消耗与上限管理 API, 以及变更事件; 玩家状态值作用于玩家.
- 玩家状态值与活跃状态一样同步到客户端, 并写入玩家 PersistentData 随存档保存.
- 本库不提供具体状态值的触发条件与效果; 消耗, 恢复与增加由使用方通过 API 调用或注册定义决定.

## API 草案

**类名与签名均为提案, 未定稿.**

```java
BodyPartRegistry.register(EntityType<? extends LivingEntity> type, BodyPartDefinition... parts);

record BodyPartDefinition(ResourceLocation id, Map<ResourceLocation, Integer> hitzones, List<BreakStage> stages, int boxCount, PartPositioner positioner) {}

record BreakStage(float durability, BreakBehavior behavior, @Nullable EntityType<?> severedEntity) {}

enum BreakBehavior { BREAK, SEVER }

@FunctionalInterface
interface PartPositioner {
    AABB[] resolve(LivingEntity host, BodyPartEntity part, float partialTick);
}

EntityStateRegistry.register(ResourceLocation id); // 使用方登记状态 id, 具体定义与效果由使用方提供

EntityStateApi.add(LivingEntity entity, ResourceLocation state, int durationTicks); // 返回 boolean
EntityStateApi.remove(LivingEntity entity, ResourceLocation state);
EntityStateApi.has(LivingEntity entity, ResourceLocation state);
EntityStateApi.getRemainingTicks(LivingEntity entity, ResourceLocation state);

PlayerStateValueRegistry.register(ResourceLocation id, PlayerStateValueDefinition definition); // 使用方登记状态值, 本库不预注册
PlayerStateValueApi.get(Player player, ResourceLocation id);
PlayerStateValueApi.set(Player player, ResourceLocation id, float value);
PlayerStateValueApi.add(Player player, ResourceLocation id, float delta);
PlayerStateValueApi.consume(Player player, ResourceLocation id, float amount); // 消耗, 返回是否成功
PlayerStateValueApi.getMax(Player player, ResourceLocation id);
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
- 状态系统: 通用计时与管理实现; 不预注册具体状态.
- 玩家状态值: 通用注册, 数值存储, 查询与修改, 事件与同步实现; 不预注册具体状态值.
- 网络同步使用一个 SimpleChannel.
- 残肢由 lib 生成.
- 伤害类型识别: 从 DamageSource 的 DamageType 标签读取伤害类型, 按类型索引部位肉质表.

## 跨库衔接

- 分工: MotionValue 为攻击方与动作库, 负责从输入到攻击判定完成并输出攻击力/伤害包的全部内容(招式数据, 攻击碰撞与命中检测, 伤害类型, 攻击侧伤害计算与攻击修正, 玩家侧动作状态与特殊判定); 本库为受击方库, 负责伤害包送达受击方之后的全部受击结算: 部位注册, 部位碰撞箱, 按伤害类型索引的肉质, 防御力, 属性耐性/吸收等受击减伤, 格挡与受击响应, 阶段耐久与破坏, 总血扣减, 受击硬直, 残肢, 实体状态系统 API(具体状态由使用方注册), 异常状态与积蓄值, 以及玩家状态值的注册与管理 API(耐力, 翔虫等具体状态值由使用方注册). 定界标准: 攻击判定完成并输出攻击力/伤害包为界, 此前归 MotionValue, 此后归本库.
- API 原则: 两库均只提供 API 与机制, 不注册具体内容; 具体武器, 招式, 怪物, 怪物攻击, 部位定义, 肉质数值, 状态定义与残肢实体等均由使用方注册.
- 依赖方向: MotionValue 单向依赖本库; 本库不依赖 MotionValue.
- 伤害交接: MotionValue 的一次命中对目标输出伤害包(各通道原始伤害与伤害类型标签及攻击侧标志), 由本库受击入口接收; 本库按 DamageType 标签识别伤害类型, 用对应肉质并叠加防御力, 属性耐性/吸收等受击减伤后得到实际伤害, 扣阶段耐久, 宿主总血扣实际伤害走原版伤害流程, 并把最终伤害与受击结果回执给 MotionValue; 攻击方不绕过部位直接扣宿主总血.
- 受击减伤: 肉质, 防御力, 属性耐性/吸收, 格挡与受击响应, 异常与积蓄值等均属本库; MotionValue 只输出攻击侧原始伤害与伤害通道标志, 不结算任何受击方减伤. 肉质与承伤数据接口的迁移条目见 open_issues.md 第19-28条.
- 事件顺序: MotionValue 命中检测 -> 输出伤害包 -> 本库受击接收, 去重与受击减伤结算 -> 本库扣耐久/总血并抛出受击侧事件 -> 结果回执 MotionValue 用于命中后事件与表现.
- 去重: MotionValue 以宿主为粒度, 同一段攻击对同一宿主只命中一个部位; 本库保留同一次伤害(同一 tick 同一个 DamageSource 实例)对同一部位只结算一次.
- 范围伤害: 范围伤害的部位判定属于 MotionValue 的攻击过程逻辑; MotionValue 对同一宿主同一次 AOE 只选定一个部位, 并把选中的部位碰撞箱作为普通部位命中交给本库 hurt 结算. 本库不选择范围伤害的目标部位, 也不在宿主本体入口做范围伤害分流.
- 玩家状态值: 耐力, 翔虫等玩家状态值由使用方注册到本库的玩家状态值 API; MotionValue 的招式, 派生条件与闪避通过该 API 读取, 消耗或恢复; 本库不内置具体状态值及其效果. 弹药, 气刃, 属性瓶, 旋律等武器招式资源由 MotionValue 的武器招式资源 API 提供, 不注册为本库的玩家状态值.
- 网络与事件: 本库的部位, 状态与玩家状态值事件只在服务端触发, 数据由本库 SimpleChannel 同步并写入宿主或玩家 PersistentData; MotionValue 的命中与伤害结算在服务端进行, 客户端只做表现.