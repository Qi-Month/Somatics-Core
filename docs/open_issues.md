# Somatics-Core 待裁定事项

> 本文件只记录尚未裁定的内容; 已定稿设计见 [design.md](design.md); 依赖的 Forge 机制见 [forge_multipart.md](forge_multipart.md).

## 待裁定

- [ ] **2. 事件与类的最终命名**: 文档里的 PartBreakEvent, PartBrokenEvent, EntityStateTickEvent, EntityStateEnteredEvent, EntityStateExitedEvent, BodyPartEntity, PartPositioner 都是提案名.
- [ ] **6. EntityType 继承**: 父类型的部位定义是否适用于子类. 待补充信息后裁定: 同类怪物可能使用有差异的骨架设计(如海龙种的泡狐龙与波衣龙骨架不完全相同).
- [ ] **7. 残肢细节(剩余)**: 生成位置已定稿(在被破坏部位的原位置原地生成, 见 design.md); 仍待裁定: 残肢是否添加动量, 朝向, 是否继承原实体的状态与部位阶段.
- [ ] **9. 死亡或移除清理(剩余)**: 已定稿: 怪物死亡后清除所有部位数据并在原地生成遗体, 遗体不保留任何部位数据(见 design.md); 玩家右键怪物遗体可抽取战利品, 右键抽取次数受玩家技能影响(2026-12-22 裁定). 仍待裁定: 遗体实体类型的指定与注册方式, 状态数据在实体死亡或移除时的清理规则.
- [ ] **10. 客户端读取部位数据接口(备选待裁定)**: 渲染需要查询当前阶段与破坏状态, 已定同步到客户端, 未定读取接口形态. 备选: A) 通用只读查询 API: 客户端与服务端共用同一组只读方法(如 PartQueryApi.getStage/getDurabilityPercent/isBroken/isSevered), 客户端直接读取本库同步快照; B) 客户端快照对象: 本库提供不可变 PartSnapshot(阶段, 耐久, 破坏状态, 碰撞箱启用状态等), 客户端按需查询或缓存, 随同步刷新; C) 同步事件驱动: 每次同步向客户端触发 PartStateSyncEvent, 使用方在渲染器中自行缓存并读取; D) 渲染器专用 PartView: 仅在渲染时把部位只读视图传给使用方渲染器. 需裁定接口形态, 读取规则(客户端/服务端)与是否提供缓存.
- [ ] **11. 两端位置回调不一致(备选待裁定)**: 客户端拾取与服务端结算可能命中不同碰撞箱. 备选: A) 以服务端为准: 服务端判定为权威命中, 客户端表现以服务端回执/同步为准; B) 服务端不判定: 需主创进一步明确其语义与适用范围(哪一层判定不放在服务端, 如何保证一致性与防作弊). 待裁定.
- [ ] **14. 玩家状态值 API 细节(剩余)**: 已裁定(见 design.md): 玩家状态值以整数注册与存储; 支持临时上限修正(适配提高/降低上限的效果). 仍待裁定: 初始值, 上限, 消耗与恢复规则, 变更事件字段; 本库不预注册任何具体状态值.
- [ ] **19. 肉质剩余细节**: 已裁定(见 design.md): 物理肉质与属性肉质暂不分开, 同属按 DamageType 标签索引的部位受击数值表与同一 API, 结算时按通道类型调用不同算法(8 通道为斩/打/弹/火/水/雷/冰/龙, 通道可扩展). 仍待裁定: 部位破坏(BREAK)后是否修改肉质. 复用参考: Dragon-Motion `Hitzone` 的 cut/blunt/shot/fire/water/thunder/ice/dragon/stun 九项分法.
- [ ] **20. 角色防御力与属性耐性**: 玩家与怪物受击时物理伤害受防御力减伤, 属性伤害受各属性耐性/吸收影响; 防御力与耐性的数据来源(使用方注册或原版 Attribute), 是否提供默认减伤公式, 公式, 取整规则与事件扩展点. 复用参考: Dragon-Motion `Hitzone` 提供各属性项, 防御力/耐性由 `WeaponPlugin.defend(...)` 与 `HunterDefenseEvent` 侧处理.
- [ ] **21. 怪物/实体承伤数据**: 各部位肉质, 部位破坏积蓄, 气绝/减气/骑乘积蓄, 各状态异常阈值与抗性, 硬直(胆怯)阈值, 愤怒补正等承伤数据的接口, 字段, 数据类型与注册方式. 复用参考: Dragon-Motion `Combat`, `PartRuleProfile` 的 counters/thresholds/damage_rules, `HitzoneProvider.enraged()`.
- [ ] **22. 伤害包接收与受击侧伤害通道结算**: 接收攻击方输出的伤害包(物理斩/打/弹, 属性, 固定/无视肉质, 部位破坏补正等通道及标志); 属性通道按属性吸收/属性肉质/属性耐性减伤; 固定/无视肉质伤害对肉质与减伤的忽略规则; 各通道分别结算后相加; 最终伤害的取整, 舍入与最小伤害保底; 与 design.md「实际伤害 = 原始伤害 x 肉质 / 100」的关系. 复用参考: Dragon-Motion `Impact` 与 `ImpactKind`, `HunterDamageEventHit` 的 raw/element/elementDamage/affinityMultiplier 字段语义.

## 待处理

- [ ] mixin 接管 isMultipartEntity 与 getParts.
- [ ] 部位实体的 hurt 结算与去重表.
- [ ] 部位破坏瞬间事件与破坏后事件.
- [ ] 残肢生成.
- [ ] 状态计时 mixin 与状态事件.
- [ ] 网络同步.
- [ ] 存档持久化.
- [ ] 按 DamageType 标签识别伤害类型与按类型索引肉质.
- [ ] 状态注册与管理通用 API 的实现(不预注册具体状态).
- [ ] 玩家状态值注册与管理通用 API 的实现(不预注册具体状态值).

## 参考资料

### Dragon-Motion 复用对照

**来源**: [Rotten-flower/Dragon-Motion](https://github.com/Rotten-flower/Dragon-Motion) `master` 的 `README.md`, `AGENTS.md`, `CONTRIBUTING.md`(该仓库无独立 `docs` 目录, `README.md` 即当前开发与扩展说明), 以及 `lib/` 与 `addition/hunter/` 的关键公开接口.

**原则**: 本库与 MotionValue 由 Dragon-Motion 的 HuntLib 拆分而来. 拆分不改变原设计语义时优先复用原有接口与数据模型; 只有跨越拆分边界或依赖方向不允许时才另设接口.

#### 怪物注册与受击承伤(本库优先复用)
- `Hitzone`(cut/blunt/shot/fire/water/thunder/ice/dragon/stun 九项) + `HitzoneProvider.hitzone(Entity part, Vec3 origin)` + `enraged()`: 对应第19, 20, 21, 28条; 复用为肉质, 属性吸收与愤怒补正的基线.
- `PartAnchorProvider`/`PartAnchor`: 相对宿主原点的部位锚点, 部位消失返回 null; 对应第7, 10, 11条与部位位置回调.
- `Combat`: 每只怪物一个服务端实例, 逐 tick 推进并随宿主 save/load; `hit` 的回调只执行实际扣血并返回扣血量; 部位, 异常与剥取物统一结算; 对应第21, 22, 23, 27条.
- `HitEvent`/`HitEventResult(damage, stages, statuses)`: 每个造成实际扣血的命中只发布一次, 携带伤害, 阈值阶段结果与异常状态结果; `PartBreakEventPre`(@Cancelable)与 `PartBreakEventPost`(带 dropped): 对应第2, 27条.
- `PartRuleProfile`: schema=1 的不可变 JSON 规则, 含 `counters`(`part`, `id`, `label`, `initial`, `max`, `gain.source` 为 accepted_damage/base_damage/effective_damage/fixed, `scale`, `fixed`, `round_size`, `decay.delay_ticks/per_tick`, `thresholds` 的 `id/value/mode/reset/states`) 与 `damage_rules`; 对应第21, 23条.
- `Ailment`(POISON/PARALYSIS/SLEEP/BLAST/STUN/EXHAUST) 与 `StatusProfile`(数值化运行数据: damageScale/thresholdScale/stamina/fatigueTicks/recoveryTicks 等)/`StatusState`: 已有同击先结算独立效果再依次尝试晕/麻/眠, 受阻异种控制保留积累的规则; 对应第23条.
- `Impact(source, point, region, part, kind, damage, rates, buildup, hitzoneApplied, suppliesResolved)` 与 `ImpactKind`(CUT/BLUNT/SHOT/OTHER): 每段实际接触单独提交, region 是碰撞区, part 是计数部位, 伤害与异常积累各自计量; 对应第22, 24, 27条.

#### 武器与防御侧(拆分边界参考)
- `WeaponPlugin.defend(ServerPlayer, DamageSource, float): double` 与 `HunterDefenseEventPre/Post/Triggered/Outcome`: Dragon-Motion 中防御/受击响应挂在 Hunter 武器插件侧. 格挡/防御体系已归 MotionValue(2026-12-22 分工裁定); 第 26 条与 S7-R 中其余受击响应仍按待裁定处理.
- `HunterDamageEventHit(player, target, source, contact, raw, element, elementDamage, affinityMultiplier)` 与 `HunterDamageEventPre/Post`: 攻击侧伤害包与事件模板; 第22, 27条接收伤害包时沿用其字段语义(raw/element/elementDamage/affinityMultiplier 由攻击方给出, 受击侧只做减免与最终结算).

#### 使用原则
- 第2, 19-28条及相关受击条目设计前先对照上述接口; 能复用且不越过拆分边界的设计默认沿用, 必须扩展的差异仍待裁定.
