# 小小向导：上游兼容约束

维护目标是优先保留 PeanutStation 的架构、框架和作者的更新路径。向导是可撤回的增量，不是新的游戏加载器。

- 仅在目标标题、已有运行存档锁时挂接。GameActivity.hostSetup 负责接入，销毁释放；菜单使用原生 GameMenu.Item、AppLanguage 和资源，页面和状态独立在 Trail 系列。仅增接口，基线预算 GameActivity 4 行、InGamePanel 4 行；若上游接口改变，先审查而非放宽限制。
- 不更改游戏启动、原生引擎、输入、云同步、存档、系统权限或构建框架。不写游戏存档。读取最新普通槽并不等于追踪刚读取的旧槽；监听事务目录切换而非轮询。无可识别存档时手动查看。进度只覆盖初始台地。实时导航只针对 1.9.0 的初始台地，客户端给出林克朝向相对目标的角度与水平直线距离，并非镜头方向、寻路或自动操控。
- 禁止把游戏、固件、用户存档、签名文件或登录信息纳入版本库。共存测试包使用独立的应用数据和游戏副本；禁止静默覆盖或合并原档。
- 上游升级时保持独立补丁，优先复用原有接口，运行 `python3 scripts/check_trail.py <upstream-commit>`、`python3 scripts/station_check.py --no-diff` 和 `PYTHONPATH=tests python3 -m unittest test_cloud_sync test_station_check test_themes test_dialog_strings test_settings_search test_ui_sounds`。范围检查是静态提示，不能代替代码审查和真机测试。
- 真机验收：真实游戏而非仅标题；核对标题限定、存档阶段、分层提示、拖动和菜单关闭再开启、退出清理和原档散列。新存档跨阶段自动切换需真实推进任务后验证。

## 实时向导（可关闭）

- 只在目标标题、存档锁、主模块构建 CD57B23FA4BBAD65803D9788C01821EE 都匹配时写入应用自有外部目录下的临时伴侣配置 peanuts/chains.tsv。已有自定义配置则退回存档提示，严禁覆盖；关闭、菜单 Stop（会跳过 onDestroy）、销毁和下次启动时只移除逐字节相同的本模块配置。
- 通过上游 Bridge.values() 每 235ms 读取只读快照。检查 MainField、人物和 GameData 身份、布尔表大小、16 个键的散列，失败退回存档。只适配实测版本和表布局。方向箭头相对于人物正面，走远和抵达时只更新导航行，目标、提示、解法保留在同一卡片。直线指向不考虑地形、高差和绕路。
- 兼容性参考：igawa6/eden-duo-companions 96bbfe4 的 botw_map.h、botw_inventory_offsets.h、botw_ready_offsets.h、botw_tracker_flags.h；初始台地位置参考 MrCheeze/botw-object-map 地标坐标。
- 设备回归：读取已拿石板的复苏神庙存档，不保存，验证石台距离随移动变化、背离目标提示、抵达提示和三级文字引导；停止后确认临时配置移除并运行其他标题。