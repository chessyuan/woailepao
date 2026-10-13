# 源码尽调与候选方案（2026-10-12）

## 候选
1. https://github.com/Acooldog/fuckschoolrun （Java，GPL-3.0-only）：路线编辑、RouteSimulationEngine、NFC、后台及共享服务。适合参考路线领域代码；现有项目包含登录、远程后端、广泛权限和地图 AK，不能整体无审计搬运。
2. https://github.com/zhai110/MockLocations （Kotlin、Material3，LICENSE 为 GPLv3）：路线播放、高德地图、状态流、权限引导。更现代的界面/服务管理参考，非纯 Compose。
3. https://github.com/Malpl3naInk/MockLocation （Kotlin/Compose、GPLv3）：现代 UI、地图路线、Mock Provider、前台服务，Mapbox 中国可用性需评估。
4. https://github.com/wangwangrr/TrailRun （Kotlin/Compose）：简洁画线、折返、环线、导入导出。许可证需进一步核实，切勿未经许可搬运代码。
5. https://github.com/noellegazelle6/kail_location （GPLv3）：路线、步频、NFC、Xposed/Native 等。复杂度过高，第一版不直接集成。
6. https://github.com/vibe-GIF/budaolepao （Python）：Windows + MuMu 的研究项目，不是纯安卓成品。
7. https://github.com/LangQi99/dlut-FakeRun （Java）：Android 简单轨迹工具，功能小、便于验证思路。

## 硬约束与事实
- 官方 Android LocationManager#setTestProviderLocation() 产生 mock location，接收端可用 Location.isMock() 识别：
  https://developer.android.com/reference/android/location/LocationManager
- Android 14+ 必须正确声明前台服务类型与对应权限；Android 12+ 后台启动前台服务受限制：
  https://developer.android.com/develop/background-work/services/fgs/changes
- Android 16 额外有后台 job 配额影响，不能保证常驻绝对不被杀。
- 模拟位置成功不等于第三方 app 接受位置，更不等于跑步成绩有效。
- 标准开发优先无 Root，不把系统级绕过检测、伪造成绩或未授权接口上传作为验收指标。
- 复用 GPLv3 代码须检查许可证与归属；发布衍生版时满足开源义务；地图 SDK 密钥和签名不可入库。
- 源码真实版本以固定 git SHA 为准，不把 GitHub 仓库被访问后的 updated_at 当成提交时间。

## 方向结论
采用新的 Kotlin/Compose 主工程；提取/重写并单测路线计算；标准 Android TestProvider 用于授权测试；模块分层、日志可观察、地图可替换、UI 统一 One UI 风格。
