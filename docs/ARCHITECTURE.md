# 架构与里程碑

## 模块概念
- ui：Compose / Material 3、主页、路线编辑、记录、设置。
- domain：RouteDefinition、GeoPoint、SimulationConfig、SimulationFrame、SimulationState、RoutePlaybackEngine（Android-free、可单元测试）。
- data：Room 保存路线与运行历史；DataStore 保存首选项。
- map：地图提供商接口，优先评估国产可用的高德地图；坐标内部统一 WGS84、界面需要转换 GCJ02。
- location：TestProvider 适配层，明确标识 mock；权限不足时友好失败。
- runtime：前台服务（用户可见通知与停止入口）、暂停/恢复、异常清理、单调时间。
- diagnostics：日志与错误码，不收集真实账号/密码；本地可导出脱敏报告。

## 阶段计划
P0 环境与外部源码尽调：Git、SDK、Gradle、固定 git SHA、许可证、依赖风险、构建矩阵。无设备可明确标为未测。
P1 可编译 Compose APK：页面骨架/深浅主题/无障碍字号/导航；真实 UI 截图或明确无设备。
P2 Android-free 路线引擎：点间测距、插值、闭环、折返、限速、暂停、恢复、时钟异常测试。
P3 MockLocation 调试层：开发者选项引导、前台服务、位置提供者生命周期、系统读取验证、退出清理。
P4 本地体验：路线编辑与保存、JSON/GPX 数据交换、设置、运行日志、空状态与错误引导。
P5 QA：构建、lint、单测、静态权限审计；连接设备后验证 Android 16（Samsung）以及非三星机型。

## 每阶段报告必须包含
- git commit SHA、变更文件、编译命令、测试通过/失败证据；
- 已验证 vs 未验证项目；遗留问题与回滚点；
- APK 路径、大小、SHA256；如未生成则注明。
- 不得用假截图、模拟成功日志代替真机验证。

## 风险决策
- 源码整体 Fork 可能带入大范围权限、第三方后端与老 UI，不采取此法。
- 采用原生 Kotlin Compose 工程，按许可从参考项目只选择必要的领域算法，并保留归属记录。
- 非目标：对第三方平台的未授权接口注入、伪造真实成绩、隐蔽性绕过检测；不能宣称“100%自动有效”。
