# 待裁定与待处理

## 待裁定

1. 范围伤害扫到宿主本体: 爆炸这类伤害通过 getEntities 同时命中宿主 LivingEntity 与部位碰撞箱. 宿主被直接扣一次血 (不走肉质), 部位再按肉质扣一次, 总血可能扣两次. 需要决定是否由 lib 处理, 还是使用方在宿主自己的伤害处理里挡.
2. 事件与类的最终命名. 文档里的 PartBreakEvent, PartBrokenEvent, EntityStateTickEvent, EntityStateEnteredEvent, EntityStateExitedEvent, BodyPartEntity, PartPositioner 都是提案名.
3. 状态定义与注册接口还需要哪些字段, 例如默认时长.
4. 进入事件里能否修改时长.
5. 部位 id 的作用域: 每个 EntityType 内部唯一, 还是全局唯一.
6. EntityType 继承: 父类型的部位定义是否适用于子类.
7. 残肢细节: 生成位置, 朝向, 是否继承原实体的状态与部位阶段.
8. 退出事件是否要带原因, 是否区分时长归零与 API 移除.
9. 实体死亡或移除时, 状态数据与部位数据的清理规则.
10. 客户端读取部位数据的接口. 渲染需要查询当前阶段与破坏状态, 目前只定了同步, 没定接口.
11. 两端位置回调结果不一致时如何处理: 客户端拾取与服务端结算可能命中不同的碰撞箱.

## 待处理 (实现阶段)

- mixin 接管 isMultipartEntity 与 getParts.
- 部位实体的 hurt 结算与去重表.
- 部位破坏瞬间事件与破坏后事件.
- 残肢生成.
- 状态计时 mixin 与状态事件.
- 网络同步.
- 存档持久化.