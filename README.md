# BatteryData · 电池数据

使用 Jetpack Compose + [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix) 构建的小米风格 Android 电池监测工具，支持实时读数、充放电曲线、充放电记录、应用耗电排行、电池健康度估算、小米超级岛保活以及面向小米桌面小部件（主题格式）的只读数据接口。

> **Fork 与版本说明**
>
> 本仓库 fork 自 [Alittlejelly/BatteryData](https://github.com/Alittlejelly/BatteryData)。当前源码版本为 `1.0.5`（`versionCode 105`，tag `v1.0.5`）；本 fork 暂未发布独立 GitHub Release，应用内检查更新仍指向原作者仓库的 Releases。详细变更记录见 [CHANGELOG.md](CHANGELOG.md)。

<p align="center">
  <img src="screenshots/01-overview.png" width="24%" />
  <img src="screenshots/02-curve.png" width="24%" />
  <img src="screenshots/10-menu.png" width="24%" />
  <img src="screenshots/03-dark.png" width="24%" />
</p>

## 核心功能

- **实时状态监测**：电量、电流、功率、电压、温度与充放电状态，1 秒级刷新。
- **充放电曲线**：支持功率 / 电流 / 电压切换，可按住横滑切换指标。
- **充电记录**：插拔自动记录起止电量、时长、平均/峰值功率、充入电能并反推电池满电容量。
- **放电记录与应用耗电排行**：记录拔电至下次插电期间的耗电过程与消耗电能；详情页基于系统 `UsageStatsManager` 展示该记录时段内各应用的前台时长占比（需在系统设置中授予「使用情况访问」权限）。
- **电池健康度**：综合设计容量（优先级：手动设置 > 系统节点 > 系统功耗配置 > 机型库）、满电容量与循环次数进行估算。
- **实时电量悬浮窗**：可拖动极简胶囊，点击展开详细实时参数（需悬浮窗权限）。
- **界面与动效**：基于 SoftGlass + AGSL 的顶栏渐进式模糊，滚动时材质渐入、大标题收起为小标题，配合侧滑转场与可开关的预见式返回。
- **桌面小部件接口**：提供只读 `ContentProvider` 供小米主题小部件读取实时状态与充电统计，详见下文。
- **充电保活（超级岛）**：插电或放电记录期间自动挂前台服务维持超级岛刷新；拔电即停，不充电零常驻。
- **应用内更新**：支持 GitHub / Gitee 双更新源，下载 APK 后通过 `FileProvider` 拉起系统安装器。

## 构建与发布

### 环境要求

- JDK 17+
- Android SDK（`compileSdk 37`、`targetSdk 37`、`minSdk 26`）

### 编译调试包

```bash
./gradlew :app:assembleDebug
# 产物路径：app/build/outputs/apk/debug/app-debug.apk
```

### 正式签名与发版脚本

正式构建从根目录的 `keystore.properties` 读取签名配置（已加入 `.gitignore`，不会入库）：

```properties
storeFile=keysign/batterydata
storePassword=******
keyAlias=batterydata
keyPassword=******
```

若根目录不存在 `keystore.properties`，`assembleRelease` 会自动回退为 debug 签名，方便直接 clone 后编译测试；**但 debug 签名包与正式签名包无法互相覆盖安装**，正式发版需在具备签名密钥的环境中执行。

发版脚本示例（依赖已登录的 `gh` CLI 与 `git`）：

```bash
tools/release.sh <versionName> <versionCode> [说明]
# 例如：
tools/release.sh 1.0.5 105 "完善放电记录与超级岛保活"
```

脚本会自动更新 `app/build.gradle.kts` 中的版本号、编译 release 变体、打 tag、推送 `origin` 并创建 GitHub Release 上传 APK。

## 应用内更新

在「设置 → 关于 → 检查更新」中，应用默认并行查询原作者的 GitHub 与 Gitee 双更新源（也可在关于页手动锁定单一更新源）：

- GitHub：`https://api.github.com/repos/Alittlejelly/BatteryData/releases/latest`
- Gitee：`https://gitee.com/api/v5/repos/littlejelly/BatteryData/releases/latest`

更新策略说明：

- **自动模式**：并行查询两个源并取版本号更高者；版本相同时优先选择带 `.apk` 直链的源，均可用时优先 Gitee（国内直连更稳）。
- **版本比对**：将 `tag_name`（如 `v1.0.5`）与本地 `versionName` 按数字段逐段比对。
- **下载安装**：优先下载 Release 中首个 `.apk` 资产至 `cache/apk/`，通过 `FileProvider` 移交系统安装器（Android 8+ 需授予「安装未知应用」权限）；若无 `.apk` 资产则回退打开 Release 网页。

## 桌面小部件接口（只读）

面向小米主题格式小部件（`ContentProviderBinder`）的只读接口：

- **Authority**：`com.smalljelly.batterydata.widget`（已设置 `exported="true"`，无需额外权限）

| URI | 返回内容 |
| --- | --- |
| `content://com.smalljelly.batterydata.widget/live` | 当前电池与充放电状态（1 行） |
| `content://com.smalljelly.batterydata.widget/last` | 最近一次充电记录（0 或 1 行） |
| `content://com.smalljelly.batterydata.widget/today` | 今日与累计充电统计（1 行） |
| `content://com.smalljelly.batterydata.widget/records` | 全部充电记录（最新在前） |

### 列类型约定

小部件 XML 中变量的 `type` 必须与游标列类型严格一致（例如用 `type="int"` 读取 `Float` 列会抛出 `ClassCastException`）：

- **放大整数列（`type="int"`）**：`temperature_x10`（`312` 表示 `31.2℃`）、`power_x100`、`energy_x100`、`voltage_x100`
- **两位小数浮点列（`type="float"`）**：`power_w`（W，绝对值）、`voltage_v`（V）、`current_a`（A，充电为正、放电为负）、`temperature_c`（℃）
- **布尔标记列（`type="int"`）**：统一以 `0` / `1` 表示（如 `installed`、`is_charging`、`is_plugged`），缺省数据返回 `0` 或空字符串而非 `null`

## 充电保活（超级岛）

超级岛通知依赖应用进程持续刷新，进程被系统回收后岛会消失。应用内置了以下保活机制：

- **按需前台服务**：充电时（或进行放电记录时）自动启用前台服务，前台通知即超级岛通知本身，不额外常驻多余通知；拔电或关闭超级岛后立即退出，非充电状态零后台常驻。超级岛不可用时，Android 16+ 的记录通知会自动升级为系统实时更新（Live Update）。
- **插电与开机自动恢复**：进程被杀后，下次插上充电器（持久化充电约束 `JobScheduler`）或开机时正处于充电状态（`BOOT_COMPLETED`）会由系统自动拉起并恢复超级岛。注意：在系统设置中对应用执行「强行停止」后系统将不再投递广播与任务。
- **HyperOS 后台白名单**：HyperOS 划掉最近任务卡片仍可能连同前台服务一起结束。可在关于页「后台保活」卡片中按引导配置：**允许自启动**、**省电策略设为「无限制」**、**在最近任务中锁定本应用卡片**；若设备已启用 Shizuku，可一键写入 Doze 与后台运行白名单（MIUI / HyperOS 执行 `appops` 时可能需开启「USB 调试（安全设置）」）。

## 隐私与数据说明

- **本地采集、不上传数据**：电池读数与统计数据来自系统 `BatteryManager`、`/sys/class/power_supply` 节点与系统 `power_profile.xml`，仅存于本机，不会上传至任何服务器；网络权限仅用于应用内检查更新（访问 GitHub / Gitee Releases API）。
- **出厂设计容量口径**：优先采用用户手动设置值，其次依次读取系统节点、系统功耗配置中的 `battery.capacity`，最后按内置机型库匹配。读取系统功耗配置无需 Root，也不依赖完整充放电；若值缺失、无效或为 AOSP 默认占位值则继续向下回退，全部不可用时显示「未公开」。系统设计值可能与厂商宣传的典型容量存在差异，机型库数值仅供参考。
