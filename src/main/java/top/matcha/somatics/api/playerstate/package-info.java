/**
 * 玩家状态值的注册层 API.
 *
 * <p>玩家状态值是一类可注册的整数数值型状态（如耐力、翔虫由使用方自行注册）, 本库不预注册、
 * 不内置任何具体状态值, 也不包含武器招式资源。本轮只提供定义与注册表；运行期 get/set/add/consume/getMax、
 * 修正器、变更事件、同步与持久化留待后续实现。</p>
 */
package top.matcha.somatics.api.playerstate;
