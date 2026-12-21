# 构建、测试与签名

[返回首页](../README.md) · [下载已签名的安装包](https://github.com/Kyle0401/WiFiPick/releases/tag/v3.0)

## 构建环境

| 组件 | 验证版本 |
| --- | --- |
| 系统和终端 | Windows 11，PowerShell 7 |
| Java | JDK 19，需包含 `javac`、`jar` 和 `keytool` |
| Android SDK | Platform 35，Build Tools 35.0.1 |
| 应用 | `cn.local.wifipick`，versionName 3.0，versionCode 3 |
| Android API | minSdk 31，targetSdk 34，compileSdk 35 |

在 Android SDK Manager 中安装上述 Platform 和 Build Tools。若已安装 [Android SDK 命令行工具](https://developer.android.com/tools/sdkmanager)，也可在 PowerShell 中运行 `sdkmanager "platforms;android-35" "build-tools;35.0.1"`。

## 从干净的目录构建

```powershell
git clone --branch v3.0 https://github.com/Kyle0401/WiFiPick.git
Set-Location WiFiPick
.\build.ps1 -Sdk 'C:\Android\sdk' -Jdk 'C:\Program Files\Java\jdk-19'
```

将两个路径替换为本机目录。若已设置 `ANDROID_HOME` 和 `JAVA_HOME`，直接运行 `.\build.ps1` 即可。默认输出为 `build\WiFiPick.apk`。构建脚本不下载依赖。

脚本依次执行纯 Java 测试、AAPT2 资源打包、Java 编译、D8 转换、ZIP 对齐、APK 签名和签名校验。若看到 `Scope.LIBRARY_GROUP_PREFIX` 警告，原因是依赖引用了未随包提供的 AndroidX 编译期注解。以测试结果、进程退出码和末尾的签名校验为准。

### 单独运行测试

仅需可用的 JDK。以下命令在仓库根目录执行，不需要 Android 设备或 SDK。

```powershell
New-Item -ItemType Directory -Force .\build\tests | Out-Null
javac -encoding UTF-8 -d .\build\tests src\Radio.java src\Report.java tests\TestRadio.java
java -cp .\build\tests cn.local.wifipick.TestRadio
```

预期输出为 `Radio tests OK: 19`。测试覆盖频段识别、候选排序与去重、过期扫描过滤、网络名校验和热点记录解析。机型的双频选择、个人热点发射与真实网络连通性需要实机另测。

## 签名与校验

首次构建会在输出目录生成本地签名文件 `private.p12` 和密码文件 `private.txt`。后续构建复用这对文件。请把它们当作私密文件保管和备份，**不要上传整个构建目录**。自编译 APK 的签名与分发版不同，不能直接互相覆盖。

从 Releases 下载 `WiFiPick-3.0.apk` 和 `SHA256SUMS.txt` 后，可在下载目录核对文件。

```powershell
$expected = ((Get-Content .\SHA256SUMS.txt -First 1) -split '\s+')[0]
$actual = (Get-FileHash .\WiFiPick-3.0.apk -Algorithm SHA256).Hash
if ($actual -ne $expected) { throw 'APK SHA-256 mismatch' }
```

官方仓库 v3.0 附件的签名证书 SHA-256 为 `b2e8903bfcdfe9dce4b273f9edbb893f9e8d5bc111bfe113c9cfdc60eddfae50`。如已安装 Build Tools，可用 `apksigner verify --print-certs WiFiPick-3.0.apk` 查看。证书指纹和安装包文件哈希是两个不同的值。

## 项目结构与依赖

| 位置 | 用途 |
| --- | --- |
| [MainActivity.java](../src/MainActivity.java) | 界面、权限申请、扫描和网络建议 |
| [Radio.java](../src/Radio.java) | 判定频段、筛选接入点、按信号排序 |
| [Bridge.java](../src/Bridge.java) | 管理 Shizuku 授权与会话生命周期 |
| [RadioService.java](../src/RadioService.java) | 可选的 Wi-Fi 诊断与连接操作 |
| [Hotspot.java](../src/Hotspot.java) | 读取、修改及核对受支持的热点预设 |
| [Report.java](../src/Report.java) | 解析已存配置和活动热点的频率 |
| [TestRadio.java](../tests/TestRadio.java) | 本地逻辑测试 |

[libs](../libs) 中的四个 JAR 是 [Shizuku API](https://github.com/RikkaApps/Shizuku-API) 13.1.5 对应 AAR 中的 `classes.jar`，来自 Maven Central 的 [aidl](https://repo.maven.apache.org/maven2/dev/rikka/shizuku/aidl/13.1.5/)、[api](https://repo.maven.apache.org/maven2/dev/rikka/shizuku/api/13.1.5/)、[provider](https://repo.maven.apache.org/maven2/dev/rikka/shizuku/provider/13.1.5/) 和 [shared](https://repo.maven.apache.org/maven2/dev/rikka/shizuku/shared/13.1.5/)。这些依赖按 [MIT 许可证](../libs/Shizuku-LICENSE.txt) 分发。Shizuku 管理应用需另行安装，仅可选功能使用。
