# 《我爱乐跑》(WoAiLePao) Android

> **面向 Android 原生开发者与运动轨迹模拟的专业测试工具**  
> 采用 **Kotlin 2.4 + Jetpack Compose + Material 3** 构建，深度融入 **Samsung One UI 7/8 Fluid Design** 设计语言。  
> 当前 Beta 预发布版本：**v1.0.0-beta.rc3 (versionCode 7)**

---

## 📌 项目定位与合规红线

《我爱乐跑》是一款面向 Android 平台系统定位能力评估、跑步路线算法回放与前台服务生命周期测试的工程级应用。

### ⚠️ 合规与法律边界严正声明
1. **纯标准 API**：本项目**仅使用 Android 官方公开支持的标准 `LocationManager` 测试位置接口 (Mock Location API)**。
2. **零注入零破坏**：绝不包含、不分发、不使用任何 Root 提权、Xposed/LSPosed 模块、进程注入、动态 Hook、反检测规避或特征伪造技术。
3. **能力边界分离**：
   - **系统接受测试位置**：底层 GPS TestProvider 广播测试坐标帧；
   - **地图/第三方 App 界面渲染**：取决于目标应用是否读取系统常规位置源；
   - **第三方平台成绩采纳**：第三方计步与运动平台具有多源防作弊校验。
   **本项目明确声明：系统测试定位成功不代表任何第三方商业或高校平台会采纳成绩。严禁将本项目用于伪造运动打卡、替跑、考试作弊或任何违反学校与机构纪律的行为。**

### 🔍 当前版本验证状态与设备边界说明（v1.0.0-beta.rc3）
- **已完成验证环境**：已在 **Android 14 (API 34) 模拟器**完成标准 `LocationManager` TestProvider 端到端闭环验证（覆盖正常开始、暂停、继续、手动停止、单程自然到达目标距离 `FINISHED`、前台常驻通知销毁与 `TestProvider` 清理），并通过 **52 项本地单元与组件测试**（0 失败）及 **Android Lint 静态检查**（0 错误，10 警告）。
- **物理真机未完成项**：**尚未在 Samsung One UI 实体手机上完成长时间后台、锁屏、熄屏 Doze 及厂商省电策略下的长稳测试**。
- **第三方平台免责声明**：**本工具不保证任何第三方运动平台或校园打卡系统采纳模拟轨迹**，仅作为公开、透明的 Android 原生定位接口开发与路线回放测试工具发布（Beta Pre-release，非稳定正式版）。

---

## 🏗️ 核心架构与技术方案

主工程采用清晰的单向数据流与分层架构，保证高内聚与可测试性：

```
┌─────────────────────────────────────────────────────────────┐
│                    Jetpack Compose UI 层                    │
│    HomeScreen · RoutesScreen · HistoryScreen · SettingsScreen│
│              (Samsung One UI 7/8 × Material 3)             │
└──────────────────────────────┬──────────────────────────────┘
                               │ StateFlow / Actions
┌──────────────────────────────▼──────────────────────────────┐
│                    SimulationController                     │
│  (全局唯一可信源 · 单一 Actor 事件通道 · 代次握手守卫 generationId) │
└──────────────┬──────────────────────────────┬───────────────┘
               │                              │
┌──────────────▼──────────────┐┌──────────────▼───────────────┐
│     RoutePlaybackEngine     ││    MockLocationService       │
│  (纯 Kotlin 路线几何与回放引擎)  ││ (前台保活服务 · 通知栏三动作联动) │
│  GeoMath · 插值 · 圈数 · 抖动 ││           │                 │
└──────────────┬──────────────┘│             ▼                 │
               │               │    SystemLocationAdapter     │
┌──────────────▼──────────────┐│   (Android TestProvider 驱动)│
│    SimulationPersistence    │└───────────────────────────────┘
│  (应用内部私有存储 JSON 快照)  │
└─────────────────────────────┘
```

### 1. 纯领域数学与回放引擎 (`domain`)
- **GeoMath**：球面 Haversine 距离测算、大地航向角（Bearing）计算与沿线分段线性插值（与 WGS-84 椭球模型在百米至数公里尺度差异 <0.3%）。
- **超大步长跳跃优化**：对极端时间增量（>1000s）或高速循环模式采用 $O(1)$ 数学整除与求模折算，杜绝逐段遍历耗尽 CPU。
- **自然抖动模型 (Jitter)**：模拟真实人类步行动力学引起的微小横向抖动（0.1~0.5m）。

### 2. 全局单一 Actor 控制器与代次握手状态机 (`service`)
- **全局唯一 Actor 所有权 (P3.4 重构)**：
  所有外部命令（`Start`, `Pause`, `Resume`, `Stop`, `Reset`, `SetRoute`, `UpdateSpeed`, `UpdateMode`, `ToggleJitter`, `RestoreSnapshot`）、服务生命周期回调以及定时步进 **`Tick`** 100% 由单一协程 `Channel<ControllerCommand>` 顺序消费。所有 `engine`、`locationAdapter` 与 `StateFlow` 修改均在同一 Actor 线程上下文中完成，零锁竞争、零死锁风险。
- **启动代次（`generationId`）与非阻塞握手**：
  每次启动或冷恢复前台服务均分配唯一递增的 `generationId` 并随 Intent 传入 `MockLocationService`。控制器在 `PREPARING` 期间保持非阻塞，任何时刻收到 `Stop` 均可借助 `cancelEpoch` 与代次失效机制立即中断并清理资源；旧服务实例的迟到成功、失败或 `onDestroy` 回调因代次不匹配会被确定性丢弃，绝不污染新会话或造成假阳性 `RUNNING`。
- **超时看门狗与失败回滚**：
  5 秒内未收到当次 `generationId` 的 `startForeground()` 确认、权限缺失或服务异常销毁时，立即回滚至 `FAILED`，注销系统 `TestProvider` 并销毁常驻通知。

### 3. 本地状态快照、备份与隐私策略 (`SimulationPersistence`)
- **存储方式与范围**：暂停时将当前回放进度以明文 JSON 写入应用内部私有目录（`Context.filesDir/simulation_snapshot.json`，仅应用自身 UID 可读写，不含任何个人身份或真实位置轨迹）。
- **备份与清理策略**：
  - `AndroidManifest.xml` 显式声明 `android:allowBackup="false"`，禁止系统自动云端备份或 ADB 导出内部状态快照；
  - 当用户点击「停止」「重置」或到达目标里程完成测试时，自动删除 `simulation_snapshot.json`；
  - 恢复快照后固定进入 `PAUSED`（已暂停）状态且 `isServiceActive=false`，必须经用户主动点击「继续」并完成新一代次前台服务握手后才恢复系统定位注入。
- **零联网零追踪**：未声明 `INTERNET` 权限，无任何数据上传、广告或第三方统计 SDK。

---

## 🎨 UI/UX 设计语言：Samsung One UI 7/8

- **单手操作优化**：顶部大标题与呼吸留白，主要交互与操作按键下沉至屏幕下半部分易触区域。
- **2×2 响应式运动指标仪表盘**：累计里程 (km)、当前速度与配速 (km/h & min/km)、运行用时 (mm:ss)、完成圈数。
- **自适应轨迹画布与纵向图例**：针对系统字体缩放到 **200% / 300%** 进行专门优化，图例采用独立纵向布局，杜绝图文挤压重叠。
- **Material 3 全套语义色适配**：深浅主题无缝切换，高对比度状态徽章与无障碍适配。

---

## 🛡️ 发布签名规范与升级说明

1. **凭据安全隔离与构建守卫**：
   - 生产与测试密钥 (`*.jks`)、私有属性文件 (`keystore.properties`) 严格纳入 `.gitignore`。
   - `build.gradle.kts` 内置发行任务安全守卫：缺失签名配置时 `assembleRelease` 强制报错终止，不妨碍无密钥环境执行 Debug 构建与单元测试。
2. **版本升级兼容性**：
   - `v1.0.0-beta.rc1` (versionCode 5)、`v1.0.0-beta.rc2` (versionCode 6) 与 `v1.0.0-beta.rc3` (versionCode 7) 均采用同一官方发布证书 (`woailepao_release.jks`) 签名，支持直接覆盖升级（`adb install -r`）。
   - 若设备曾安装过早期旧测试签名包（`woailepao_beta.jks`），需先卸载旧包（`adb uninstall com.woailepao.app`）再安装正式候选版。

---

## 🧪 自动化测试套件与审计（52 项全通过）

```bash
# 运行全部 52 项单元与组件测试
./gradlew testDebugUnitTest

# 运行 Android Lint 静态审计 (0 错误)
./gradlew lintDebug

# 构建 Release 正式独立签名 APK
./gradlew assembleRelease
```

### 测试套件覆盖范围（52 项，0 失败，0 错误）
- **RoutePlaybackEngineTest** (22 项)：退化线段、模式切换、反向折返、大时间增量跳跃、圈数统计边界。
- **SimulationPersistenceTest** (1 项)：应用私有目录 JSON 快照写入、读取与清除一致性。
- **SimulationControllerTest** (21 项)：单一 Actor 串行化（Tick + 动态改速/改模式/切路线）、启动代次握手确认、迟到成功/失败/销毁回调隔离、入队前 Stop 取消、停止重启乱序竞争、超时回滚、纯 Service Intent 通知三动作派发、停止及自然完成（FINISHED）后阻断残留 Tick、释放 TestProvider 并清理常驻通知。
- **ComposeScreenshotCaptureTest** (8 项)：412dp、360dp、平板及 200% 超大字号下的原生 Compose 位图渲染基准。

---

## 📄 开源致谢与许可证

本项目核心源码遵循 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 开放。

在算法设计、架构演进与界面构建过程中，本项目深入研究并参考了以下优秀开源成果：
- [Acooldog/fuckschoolrun](https://github.com/Acooldog/fuckschoolrun) (GPL-3.0) — 步频动态扰动模型与校园跑业务逻辑分析
- [zhai110/MockLocations](https://github.com/zhai110/MockLocations) (GPL-3.0) — Android 前台服务保活架构与权限引导流
- [Malpl3naInk/MockLocation](https://github.com/Malpl3naInk/MockLocation) (GPL-3.0) — Jetpack Compose 界面层级与交互设计
- [wangwangrr/TrailRun](https://github.com/wangwangrr/TrailRun) — 路径分段离散化与折返状态机思路
