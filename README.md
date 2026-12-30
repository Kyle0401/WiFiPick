# WiFiPick · 校园网选频

用 Android 手机共享校园网时，热点明明设了 2.4 GHz，为什么智能插座还是搜不到？**先看热点实际发出的频段。** 有些手机在转发 Wi-Fi 时，会跟着上游网络换信道。

WiFiPick 可以查看当前 Wi-Fi 的频段和信道，找出同名的 2.4 GHz 开放接入点，向 Android 提交连接建议。基础功能无需 Root、电脑或 Shizuku。

## 选择应用

| 需求 | 下载 | 文档 |
| --- | --- | --- |
| 看 Wi-Fi 频段，找同名的 2.4 GHz 接入点 | [校园网选频 3.0 · APK](https://github.com/Kyle0401/WiFiPick/releases/download/v3.0/WiFiPick-3.0.apk) | [版本说明](https://github.com/Kyle0401/WiFiPick/releases/tag/v3.0) · [从源码构建](docs/build.md) |
| 已经绑定了 2.4 GHz 接入点，希望切到 5 GHz 后自动恢复 | [热点守护 1.2 · APK](https://github.com/Kyle0401/WiFiPick/releases/download/hotspot-guard-v1.2/HotspotGuard-1.2.apk) | [源码、用法与实测](hotspot-guard/README.md) · [发布附件](https://github.com/Kyle0401/WiFiPick/releases/tag/hotspot-guard-v1.2) |

两款应用可以同时安装。**校园网选频**适用于 Android 12 及以上，Android 决定是否采纳连接建议。测试用的 vivo Y33s 接受了建议，重连后仍选了 5 GHz。最后通过[单独的 USB 调试步骤](docs/y33s.md)指定接入点，才让手机和热点都切到 2.4 GHz。

> [!IMPORTANT]
> **热点守护 1.2** 专用于已保存指定接入点的 vivo Y33s（V2166A）和开放式 UCAS 网络。它不会创建初始绑定。亮屏后若手机又切到 5 GHz，守护会尝试重连，期间可能短暂离线。拔线实测中，两次热点恢复分别约用 7 秒和 12 秒。重启手机后需手动启动守护。

## 先用另一台手机测热点

假设手机 A 负责共享，手机 B 负责给插座配网。

| 在哪里看 | 看到的频段 | 能判断什么 |
| --- | --- | --- |
| A 连校园网，打开 WiFiPick | A 接收的 Wi-Fi | 手机连到了校园网的哪个接入点 |
| A 的「热点配置」 | 系统热点预设 | 系统打算使用的频段，实际广播时可能变化 |
| B 连 A 的热点，查看 WLAN 详情或打开 WiFiPick | B 实际连接的频段 | 这次连接是否用上了 2.4 GHz |

如果 B 已显示 **2.4 GHz**，先关闭 B 的移动数据，确认网页能打开，再用 B 给设备配网。此时无需改动 A 的校园网连接。

## 热点仍在 5 GHz 时

1. **准备网络。** 在 A 上关闭个人热点，连到学校提供的 Wi-Fi。若需要网页认证，先在学校官方页面登录。只在网络允许共享时操作。
2. **扫描接入点。** 打开 WiFiPick，打开系统定位并允许应用在使用期间访问精确位置，点「重新扫描」。列表只显示近两分钟内、与当前网络同名的开放式 2.4 GHz 接入点。信号越接近 0 dBm 越强，例如 −45 dBm 强于 −70 dBm。
3. **提交建议。** 选中已确认可信的接入点，核对网络名、信道和地址尾号，再点「提交建议」。如果系统弹出确认框，允许连接建议。名称相同的 Wi-Fi 可能来自不同设备。
4. **看实际结果。** 等约 15 秒，留意 A 首页的频段。若仍为 5 GHz，可在热点关闭时关开一次 WLAN 让系统重选。仍无效时点「撤销连接建议」，已有 Wi-Fi 配置会保留。
5. **开启共享。** A 连上 2.4 GHz 后，先确认校园网能上网，再打开个人热点和「允许共享 WLAN 网络」（若有）。用 B 重新测频，并在配网应用中选择 A 的热点名称。

| ① 查看频段和候选信号 | ② 核对接入点 | ③ 查看或撤销建议 |
| :---: | :---: | :---: |
| <img src="docs/scan.png" width="228" alt="首页显示已连接的频段、信道与信号强度"> | <img src="docs/confirm.png" width="228" alt="确认网络名、信道和接入点地址尾号"> | <img src="docs/suggestion.png" width="228" alt="已提交的建议可以在首页撤销"> |

截图来自 Android 15 模拟器。示例网络原本就在 2.4 GHz，截图仅演示操作流程。

## 可选的 Shizuku 工具

按 [Shizuku 官方指南](https://shizuku.rikka.app/zh-hans/guide/setup/) 通过无线调试启动服务，在 WiFiPick 的「可选工具」中使用。只想查看频段时，也可以直接用手机 B。

| 工具 | 如何使用 |
| --- | --- |
| 检测正在发射的热点频段 | 先开热点再检测。每次返回带时间的读数，切换网络后需要重新测量。 |
| 读取热点预设 | 支持的机型可在热点关闭、自动信道时尝试预设 2.4 GHz，或恢复原预设。 |
| 尝试直连该接入点 | 选过目标且撤销普通建议后，可对受支持的开放网络请求直连。若有固定 IP、代理或自定义 MAC 设置，请跳过，避免系统覆盖配置。 |
| 恢复校园网自动选频 | 请求系统解除接入点限制。须核对实际结果，部分系统会忽略请求。 |

连接超时并不一定意味着 Shizuku 已停止。v3.0 在连续操作时复用服务连接，空闲三分钟后释放。若建立连接失败，会在指令发出前重试一次。已发出的修改请求不会自动重发。

## 常见问题

**为什么能看到频段，却没有候选列表？**

当前连接需为开放式 Wi-Fi，接入时不需要 Wi-Fi 密码，之后仍可能需要网页认证。对于加密网络，应用可显示当前频段。若列表为空，请检查定位权限、系统定位和附近是否确有同名 2.4 GHz 信号。系统可能限制连续扫描，稍后再试。

**为什么「已提交建议」之后还是 5 GHz？**

Android 可能继续使用已保存的网络。提交建议、写入配置和实际连接是三个不同的结果。以首页频率与接入点尾号为准，原理见 [Android Wi-Fi 连接建议](https://developer.android.com/develop/connectivity/wifi/wifi-suggest)。

**插座已经连上热点，却显示离线怎么办？**

检查手机 A 是否保持校园网登录、开启热点后 WLAN 是否断开，以及手机 B 关闭移动数据后能否通过热点上网。向日葵 C1 Pro 蓝牙版由手机 B 完成配网，之后要让手机 A 留在覆盖范围内并保持热点开启。详见[贝锐配网手册](https://service.oray.com/question/28584.html)。

## 校园网选频的权限和本地数据

- [应用清单](AndroidManifest.xml) 不声明 `INTERNET` 权限。Wi-Fi 与网络状态权限用于读频、扫描和提交建议。Android 的 [Wi-Fi 扫描要求](https://developer.android.com/develop/connectivity/wifi/wifi-scan) 涉及位置权限，应用不读取定位坐标。
- 本地偏好中会保存所选网络名、接入点地址（BSSID）、频率和恢复预设所需的信息。应用不索取校园网账号、密码或验证码。
- Shizuku 授权提供较高的系统调试权限。可选工具在本机处理 Wi-Fi 诊断输出，不保存或上传原始日志。使用后可撤销授权。反馈问题时请遮挡真实网络名、设备地址和二维码。

## 开发

两款应用分别构建，使用 Java 和 Android SDK 命令行工具，无需 Gradle。以下命令在仓库根目录构建 WiFiPick 3.0，脚本先执行 19 项检查，再打包、签名并校验 APK。

```powershell
.\build.ps1 -Sdk 'C:\Android\sdk' -Jdk 'C:\Program Files\Java\jdk-19'
```

[构建指南](docs/build.md) 包含工具版本、测试范围、签名说明和依赖来源。应用代码在 [src](src)，测试在 [tests](tests)，Shizuku API 的许可见 [MIT 许可文本](libs/Shizuku-LICENSE.txt)。

要构建「热点守护」，请进入 [hotspot-guard](hotspot-guard/) 目录运行该目录的构建脚本。它有独立的应用包名、17 项策略检查和签名，不依赖 WiFiPick 或 Shizuku。

## 贡献者

- [Kyle0401](https://github.com/Kyle0401) · 项目开发与维护。
- [Codex](https://github.com/codex) · OpenAI 编程助手，协助编写 WiFiPick 代码。
