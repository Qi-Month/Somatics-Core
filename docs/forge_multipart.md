# Forge 1.20.1 multipart 机制

基于 Forge 1.20.1-47.4.20 源码核查. 源码取自 Gradle 缓存里的 forge-1.20.1-47.4.20-sources.jar: patches 目录是 Forge 对原版类的补丁, net/minecraftforge 是 Forge 自有源码. 反编译 jar 里原版类为 srg 名.

## Forge 提供的东西

- net.minecraftforge.entity.PartEntity<T extends Entity> extends Entity. 构造参数是宿主, getParent() 取宿主, packet() 抛 UnsupportedOperationException.
- PartEntity 没有覆写 isPickable, 沿用 Entity 的默认 false; 部位实体需要自己覆写.
- IForgeEntity 提供默认实现: isMultipartEntity() 返回 false, getParts() 返回 null. 宿主覆写这两个方法即把部位挂到自己身上.

## 服务端

- ServerLevel 的 part 表 f_143247_ (Int2ObjectMap<PartEntity<?>>) 在实体开始被跟踪时填充: isMultipartEntity() 为真就遍历 getParts(), 按 part.getId() 入表; 结束跟踪时移除.
- getPartEntities() 返回这张表的全部值.
- ServerLevel.getEntity(int) 只查实体表; 按 id 取部位实体应使用 ServerLevel.getEntityOrPart(int) (先查实体表, 查不到再查 part 表). 2026-12-27 按映射后的 47.4.20 源码与运行期探针复核.
- 服务端 tick 循环跳过 PartEntity, 部位实体不被 tick.
- Level.getEntities 的两个重载在返回前追加部位: 遍历 getPartEntities(), 取 AABB 相交且通过谓词的 part 加入结果. 原版对末影龙的单独处理被禁用.
- 因此命中查询与射线拾取 (ProjectileUtil.getEntityHitResult 等) 也会返回部位实体.

## 客户端

- ClientLevel 同样维护 part 表, 跟踪开始填充, 结束移除, 提供 getPartEntities().
- EntityRenderDispatcher 渲染时遍历 getParts().
- Player 的补丁在命中 PartEntity 时改取其宿主; ServerPlayer 骑乘 PartEntity 时向上取宿主.
- 客户端拾取 predicate 是 !isSpectator() && isPickable().

## 其他补丁

- ChunkMap 排除 PartEntity.
- Projectile.canHitEntity 要求 canBeHitByProjectile(), 即 isAlive() && isPickable(). isPickable 为 false 时近战拾取与投射物都会跳过该部位.

## 位置

- 部位实体不被 tick, 位置由宿主每 tick 设置.
- 原版末影龙在 aiStep 里两端各算一次 part 偏移再 setPos, 部位位置不走网络.

## 对设计的约束

- 碰撞箱数量必须在实体开始被跟踪前确定: 之后新建的 part 不进 part 表, 既查不到也打不到. 所以碰撞箱数量在注册时写死, 运行期只能改位置与尺寸.
- 部位位置必须两端各自算, 并保持一致.
- 爆炸等范围伤害通过 getEntities 同时扫到宿主本体与部位. 见 [open_issues.md](open_issues.md).
