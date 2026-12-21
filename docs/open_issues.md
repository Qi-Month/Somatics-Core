# Somatics-Core 待裁定事项

> 本文件只记录尚未裁定的内容; 已定稿设计见 [design.md](design.md); 依赖的 Forge 机制见 [forge_multipart.md](forge_multipart.md).

## 待裁定

- [ ] **1. 肉质剩余细节**: 默认肉质取值: 未匹配已知 DamageType 标签或该伤害类型未配置肉质时使用的默认值(建议 100).
- [ ] **2. 事件与类的最终命名**: 文档里的 PartBreakEvent, PartBrokenEvent, EntityStateTickEvent, EntityStateEnteredEvent, EntityStateExitedEvent, BodyPartEntity, PartPositioner 都是提案名.
- [ ] **3. 状态定义与注册接口字段**: 状态定义与注册接口还需要哪些字段, 例如默认时长.
- [ ] **4. 进入事件时长**: 进入事件里能否修改时长.
- [ ] **5. 部位 id 作用域**: 每个 EntityType 内部唯一, 还是全局唯一.
- [ ] **6. EntityType 继承**: 父类型的部位定义是否适用于子类.
- [ ] **7. 残肢细节**: 残肢的生成位置, 朝向, 是否继承原实体的状态与部位阶段.
- [ ] **8. 退出事件原因**: 退出事件是否要带原因, 是否区分时长归零与 API 移除.
- [ ] **9. 死亡或移除清理**: 实体死亡或移除时, 状态数据与部位数据的清理规则.
- [ ] **10. 客户端读取部位数据接口**: 渲染需要查询当前阶段与破坏状态, 目前只定了同步, 没定读取接口.
- [ ] **11. 两端位置回调不一致**: 客户端拾取与服务端结算可能命中不同碰撞箱时如何处理.
- [ ] **12. 状态注册与管理 API 扩展点**: 状态定义需要承载哪些使用方数据或回调(例如默认时长, 进入/退出/tick 回调), 以及如何与状态事件配合. 本库不预注册任何具体状态.
- [ ] **13. 非 MotionValue 来源的范围伤害**: 如原版爆炸经 getEntities 同时扫到宿主本体与部位时如何处理; 本库不做范围伤害部位判定, 可由使用方适配, 按原版处理, 或由本库对宿主本体入口做防御性去重.
- [ ] **14. 玩家状态值 API 细节**: 注册定义与运行时接口的数值类型(整数或浮点), 初始值, 上限, 消耗与恢复规则, 是否支持临时上限修正, 变更事件字段; 本库不预注册任何具体状态值.
- [ ] **15. 技能系统与跨库数值修正接口**: MotionValue 的技能系统可能需要修改玩家状态值(耐力上限/消耗/恢复, 翔虫数量/充能等); 当前玩家状态值 API 只设计了直接读写消耗与上限查询, 是否需要提供固定值/百分比修正器接口由本库统一结算, 以及技能状态与本库状态/玩家状态值事件的衔接.
- [ ] **18. 部位标签与采集数据接口**: 操虫棍精华采集等武器机制需要按命中部位返回使用方注册的数据或标签; 当前部位定义只有部位 id, 肉质, 阶段列表, 碰撞箱数量与位置回调, 是否增加部位标签/附加数据字段.
- [ ] **19. 肉质扩展**: 物理肉质与属性肉质是否分开(按斩/打/弹与火/水/雷/冰/龙分别索引); 属性吸收是并入肉质表还是另设属性耐性表; 部位破坏(BREAK)后是否修改肉质; 与按 DamageType 标签索引的肉质模型如何并存. 复用参考: Dragon-Motion `Hitzone` 的 cut/blunt/shot/fire/water/thunder/ice/dragon/stun 九项分法.
- [ ] **20. 角色防御力与属性耐性**: 玩家与怪物受击时物理伤害受防御力减伤, 属性伤害受各属性耐性/吸收影响; 防御力与耐性的数据来源(使用方注册或原版 Attribute), 是否提供默认减伤公式, 公式, 取整规则与事件扩展点. 复用参考: Dragon-Motion `Hitzone` 提供各属性项, 防御力/耐性由 `WeaponPlugin.defend(...)` 与 `HunterDefenseEvent` 侧处理.
- [ ] **21. 怪物/实体承伤数据**: 各部位肉质, 部位破坏积蓄, 气绝/减气/骑乘积蓄, 各状态异常阈值与抗性, 硬直(胆怯)阈值, 愤怒补正等承伤数据的接口, 字段, 数据类型与注册方式. 复用参考: Dragon-Motion `Combat`, `PartRuleProfile` 的 counters/thresholds/damage_rules, `HitzoneProvider.enraged()`.
- [ ] **22. 伤害包接收与受击侧伤害通道结算**: 接收攻击方输出的伤害包(物理斩/打/弹, 属性, 固定/无视肉质, 部位破坏补正等通道及标志); 属性通道按属性吸收/属性肉质/属性耐性减伤; 固定/无视肉质伤害对肉质与减伤的忽略规则; 各通道分别结算后相加; 最终伤害的取整, 舍入与最小伤害保底; 与 design.md「实际伤害 = 原始伤害 x 肉质 / 100」的关系. 复用参考: Dragon-Motion `Impact` 与 `ImpactKind`, `HunterDamageEventHit` 的 raw/element/elementDamage/affinityMultiplier 字段语义.
- [ ] **23. 异常状态与积蓄值系统**: 受击侧积蓄槽(当前值, 阈值, 抗性层数, 到期时间), 自然衰减, 触发后阈值提高/抗性递增, 触发异常状态与具体效果(具体状态由使用方注册); 攻击侧只提供异常/气绝/减气/骑乘/部位破坏的积蓄贡献值. 复用参考: Dragon-Motion `Ailment`, `StatusProfile`/`StatusState` 与 `PartRuleProfile` counters/thresholds; 其同击先结算独立效果再依次尝试晕/麻/眠, 受阻异种控制保留积累的规则.
- [ ] **24. 弹刀判定与结果回执**: 由攻击方斩味与受击方肉质比较触发的弹刀判定, 弹刀时的伤害减少与硬直结果, 以及把弹刀结果回执给攻击方; 心眼等攻击方修正留在 MotionValue.
- [ ] **25. 格挡/防御体系**: 普通格挡, 精准防御, 自动格挡等受击响应的减伤公式, 格挡耐力消耗(经玩家状态值 API), 削血, 防御性能/防御强化等级, 无法格挡攻击, 格挡击退硬直; 防御动作的判定窗口与动作数据如何与 MotionValue 动作系统衔接. 复用参考: Dragon-Motion `WeaponPlugin.defend(...)` 与 `HunterDefenseEventPre/Post/Triggered/Outcome` 生命周期.
- [ ] **26. 受击硬直, 抗性与霸体/无敌帧**: 冲击5级(打断/后仰/坐倒/击倒/击飞)的攻击源参数由攻击方输出, 受击侧的硬直执行, 硬直位移, 气绝/睡眠/麻痹等特殊硬直与异常状态, 咆哮/风压/震击的抗性判定与抗性修正, 霸体等级比较, 受身/起身无敌帧等受击响应; 特殊硬直与异常状态接入本库状态系统. 复用参考: Dragon-Motion `ReactionSet`, `ImpactProfile`, `Knockdown`, `KnockdownHold`, `ReactionEffects`.
- [ ] **27. 受击事件与最终伤害回执**: 受击接收, 减伤计算前后可取消/可改写事件, 最终伤害, 部位命中与破坏, 弹刀/格挡等受击响应结果的事件; 受击结果回执攻击方的数据结构; 受击侧客户端同步仍走本库 SimpleChannel. 复用参考: Dragon-Motion `HitEvent`/`HitEventResult`, `PartBreakEventPre`/`PartBreakEventPost`, `HunterDefenseEvent*`.
- [ ] **28. 弱点判定所需肉质查询接口**: 攻击方的弱点特效/范围伤害弱点优先等需要读取受击方肉质, 本库提供按部位与 DamageType 标签查询肉质的只读接口(客户端/服务端读取规则见第10条); 技能判定本身留在使用方或 MotionValue. 复用参考: Dragon-Motion `HitzoneProvider.hitzone(Entity part, Vec3 origin)` 与 `Hitzone`.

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
- `Ailment`(POISON/PARALYSIS/SLEEP/BLAST/STUN/EXHAUST) 与 `StatusProfile`(数值化运行数据: damageScale/thresholdScale/stamina/fatigueTicks/recoveryTicks 等)/`StatusState`: 已有同击先结算独立效果再依次尝试晕/麻/眠, 受阻异种控制保留积累的规则; 对应第3, 12, 23条.
- `Impact(source, point, region, part, kind, damage, rates, buildup, hitzoneApplied, suppliesResolved)` 与 `ImpactKind`(CUT/BLUNT/SHOT/OTHER): 每段实际接触单独提交, region 是碰撞区, part 是计数部位, 伤害与异常积累各自计量; 对应第22, 24, 27条.

#### 武器与防御侧(拆分边界参考)
- `WeaponPlugin.defend(ServerPlayer, DamageSource, float): double` 与 `HunterDefenseEventPre/Post/Triggered/Outcome`: Dragon-Motion 中防御/受击响应挂在 Hunter 武器插件侧; 第25, 26条与 S7-R 需评估复用其事件生命周期和减伤入口, 将受击侧减免与结果结算留在本库.
- `HunterDamageEventHit(player, target, source, contact, raw, element, elementDamage, affinityMultiplier)` 与 `HunterDamageEventPre/Post`: 攻击侧伤害包与事件模板; 第22, 27条接收伤害包时沿用其字段语义(raw/element/elementDamage/affinityMultiplier 由攻击方给出, 受击侧只做减免与最终结算).

#### 使用原则
- 第2, 19-28条及相关受击条目设计前先对照上述接口; 能复用且不越过拆分边界的设计默认沿用, 必须扩展的差异仍待裁定.