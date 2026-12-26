# 轻伴电视 · LiteTV 1.9.1

为康佳 LED49G9200U（Android 4.4.2）开发的轻量桌面和手机网页遥控。安装包名为 `cn.living.light`。信源、关机和播放器适配依赖具体机型和应用版本。

- 桌面提供有线电视、腾讯视频、应用列表和系统设置，显示北京时间及资源占用。
- 用手机扫描电视上的二维码，在同一个浏览器收藏遥控页。进入腾讯视频后可重新连接，支持搜索、连续导航、长按快进和系统音量条。
- 全局按键使用可选的轻伴输入法。机顶盒换台仍需广电遥控器。

详见[使用说明](使用说明.md)。仅在可信家庭网络中使用本地 HTTP 遥控，不要将端口 8765 暴露到公网。二维码和浏览器配对信息应保密。

## 下载与版本记录

[当前版 APK](https://github.com/cjwdh/LiteTV/releases/download/v1.9.1/LiteTV-1.9.1.apk) · [历史归档 ZIP](https://github.com/cjwdh/LiteTV/releases/download/v1.9.1/LiteTV-history-1.0-1.9.zip) · [SHA-256 校验值](https://github.com/cjwdh/LiteTV/releases/download/v1.9.1/SHA256SUMS.txt)

| 版本 | 留存内容 |
| --- | --- |
| 1.9.1 | 当前源码及安装包，手机调节音量时使用电视原厂音量条 |
| 1.9 | 安装包及源码快照，支持浏览器重连与桌面自动校时 |
| 1.8.2 | 安装包及源码快照，桌面时钟按秒刷新 |
| 1.0 至 1.8、1.8.1 | 10 个安装包，未留存完整源码 |

历史包用于回顾和比对。建议日常使用当前版。旧包可能无法直接覆盖新版，请勿为降级清除电视数据。归档中的两份源码快照已移除设备地址，详见归档说明。

项目代码采用 [MIT 许可](LICENSE)。ZXing 与拼音数据沿用[各自的许可](THIRD_PARTY_NOTICES.txt)。

## 构建

在 Windows 上使用 PowerShell、Java 8 和 keytool。将下列依赖放入 tools 目录，保留文件名。

| 文件 | 来源 |
| --- | --- |
| android-9/ | Android SDK Build Tools 28.0.3，目录内应有 aapt.exe 和 lib/dx.jar |
| android-4.1.1.4.jar | Maven Central，com.google.android:android:4.1.1.4 |
| core-3.3.3.jar | Maven Central，com.google.zxing:core:3.3.3 |
| ecj-3.26.0.jar | Maven Central，org.eclipse.jdt:ecj:3.26.0 |

运行 `.\build.ps1` 生成 LiteTV.apk。首次构建会生成 local.jks 和 local.pass，请单独妥善备份。覆盖升级需要使用与已安装版本相同的签名。安装后手动选择轻伴为默认桌面，可按需启用轻伴遥控按键输入法。先验证实体主页键和信源入口，再决定是否停用原厂桌面。

## 验证

运行 `node Check-Reopen.js` 离线测试网页遥控的配对、重连和按键队列。以下 PowerShell 命令编译测试工具并运行离线校时测试。

```powershell
java -jar tools/ecj-3.26.0.jar -proc:none -1.7 -encoding UTF-8 -cp "tools/android-4.1.1.4.jar;tools/core-3.3.3.jar" -d . BeijingTime.java ClockCheck.java ReopenCheck.java Verify.java
java -cp ".;tools/android-4.1.1.4.jar" cn.living.light.ClockCheck
```

实机检查需在本地设置环境变量 LITETV_HOST 为电视的局域网 IP，并将当前桌面截图临时保存为 pair.png。运行 `java -cp ".;tools/core-3.3.3.jar" ReopenCheck` 测试配对和重新连接，完成后删除截图。附加参数 video 会刷新二维码并切换到腾讯视频再返回。Check-Tencent.ps1 可检查本地候选 APK 的兼容性。

网页拼音首字母数据的来源和许可见 assets/initials.js。仓库不含第三方应用安装包、设备备份、个人签名密钥或现场截图。
