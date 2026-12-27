/**
 * 怪物部位的运行期实现：宿主挂载、部位实体、状态机、位置刷新、受击与持久化.
 *
 * <p>对外只读查询请使用 {@code top.matcha.somatics.api.parts.PartQueryApi}；
 * 对外的状态变更由受击流程驱动, 手动控制 API 不在本轮范围内。</p>
 */
package top.matcha.somatics.common.parts;
