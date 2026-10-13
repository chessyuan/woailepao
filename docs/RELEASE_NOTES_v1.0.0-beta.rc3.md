# 《我爱乐跑》(WoAiLePao) v1.0.0-beta.rc3 (Beta Pre-release)

> ⚠️ **版本性质声明（Pre-release / 公开测试预览版）**  
> 本版本为 **Beta Pre-release（非稳定正式版）**，仅供 Android 原生标准测试定位接口（`LocationManager` TestProvider）与本地几何路线回放调试使用。

---

## 📌 核心能力与本版更新 (v1.0.0-beta.rc3 / Build 7)

1. **Samsung One UI 7/8 × Material 3 原生 Compose 界面**
   - 首页大标题单手交互布局、2×2 实时运动指标仪表盘（累计里程、速度与配速换算、运行用时、完成圈数）。
   - 纯本地几何路线画布预览，支持 200%/300% 系统大字号纵向图例自适应排版。
2. **纯 Kotlin 路线回放引擎 (`RoutePlaybackEngine`)**
   - 球面 Haversine 距离与方位角插值、单程 (`SINGLE`) / 循环 (`LOOP`) / 折返 (`SHUTTLE`) 三种模式、大时间步长 $O(1)$ 折算优化及米级自然微扰模拟。
3. **全局单一 Actor 控制器与代次握手状态机 (`SimulationController`)**
   - 所有 UI 指令、通知栏动作、服务生命周期回调与 1Hz `Tick` 步进统一由单一协程 `Channel` Actor 串行所有权管理。
   - 每次启动前台服务分配唯一递增 `generationId`，严格等待 `MockLocationService.startForeground()` 握手确认后才进入 `RUNNING`，过滤过期服务实例的迟到回调。
   - **修复自然完成通知残留**：当单程或目标距离自然完成进入 `FINISHED` 状态时，自动停止前台服务、注销系统 `TestProvider` 并销毁通知栏常驻通知，保留完成指标供界面查看。
4. **隐私与安全合规**
   - 零网络权限（无 `INTERNET` 权限），无任何第三方统计或云端上传。
   - 暂停快照仅保存在应用内部私有目录（`Context.filesDir/simulation_snapshot.json`），显式声明 `android:allowBackup="false"` 禁用云备份，停止、重置或自然完成时自动清除。

---

## ⚠️ 验证边界与重要限制说明（必读）

- **已验证环境**：已在 **Android 14 (API 34) 模拟器**完成开始、暂停、继续、手动停止、自然达到目标距离（`FINISHED`）、前台通知清理、`TestProvider` 注销及 RC2 -> RC3 覆盖升级验证；通过 52 项本地自动化测试（0 失败）与 Android Lint 检查（0 错误，10 警告）。
- **尚未完成的真机测试**：**尚未在三星（Samsung One UI）等实体手机上完成长时间后台、息屏、锁屏及厂商省电策略下的长稳测试**。
- **合规与平台兼容性边界**：本应用仅调用 Android 标准公开的 Mock Location API，不包含任何 Root、Xposed、进程注入或反检测逻辑，**不保证任何第三方运动平台或考核系统采纳模拟轨迹，严禁用于伪造体育考核成绩或替跑作弊**。

---

## 📦 发行资产校验信息

- **文件名**：`woailepao-beta-rc3.apk`
- **包名 (`applicationId`)**：`com.woailepao.app`
- **版本号**：`1.0.0-beta.rc3` (`versionCode = 7`, `minSdk = 26`, `targetSdk = 36`)
- **文件大小**：`8,617,460` 字节
- **SHA-256**：`941DDF7D9E75F7AE9C5868D9A509D528994240556696B187B1B956585850C36F`
- **APK 签名**：APK Signature Scheme v2 (`CN=WoAiLePao Official, OU=Engineering, O=WoAiLePao, L=Beijing, ST=Beijing, C=CN`)
- **签名证书 SHA-256 指纹**：`a6923849d48a44df78e299e6de008e270e5367c8e3df9d0aa347ed8959a32e18`（支持从 `v1.0.0-beta.rc1` / `rc2` 直接覆盖升级）
