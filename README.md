# 我爱乐跑

用 Android 标准模拟定位接口回放跑步路线，在测试设备上检查距离、配速和前台服务。路线在本机处理。

[下载测试版](https://github.com/chessyuan/woailepao/releases/tag/v1.0.0-beta.rc3) · [版本说明](docs/RELEASE_NOTES_v1.0.0-beta.rc3.md)

v1.0.0-beta.rc3 已在 Android 14 模拟器验证。三星真机锁屏、熄屏后的长时间运行仍待验证。本工具用于定位开发和路线测试，请勿用于伪造运动成绩或校园打卡。

## 本地开发

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

发布包需要单独配置签名。[架构](docs/ARCHITECTURE.md) · [技术参考](docs/RESEARCH.md) · [GPL-3.0 许可](LICENSE)

项目参考了 [Acooldog/fuckschoolrun](https://github.com/Acooldog/fuckschoolrun)、[zhai110/MockLocations](https://github.com/zhai110/MockLocations)、[Malpl3naInk/MockLocation](https://github.com/Malpl3naInk/MockLocation) 和 [wangwangrr/TrailRun](https://github.com/wangwangrr/TrailRun)。
