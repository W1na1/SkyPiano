# 光遇自动弹琴（SkyPiano）

安卓端《光遇》自动弹琴工具：内置/导入乐谱、在线曲库、关键词搜索、悬浮窗控制、无障碍服务注入触摸手势自动演奏。

## 功能

- 内置谱库 + 关键词搜索（标题/标签）
- **在线谱库**：接入 [StageGuard/SkyAutoPlayerScript](https://github.com/StageGuard/SkyAutoPlayerScript/tree/master/shared_sheets) 共享曲库，支持按曲名/作者搜索、点击直接导入
- **统一曲谱格式**：内置谱、手动导入、在线曲库全部使用 SkyStudio 格式（`.txt` 内为 JSON）
- 全屏透明校准层：直接在光遇琴键上点击取坐标，自动插值出 3×5 共 15 键
- 悬浮控制条：**整条可拖动**（按住任意位置拖动，自动限制在屏幕内）；`⏮ ▶/⏸ ⏭` 上一首/播放暂停/下一首（播放列表为首页全部曲谱，播放中切歌自动续播）、`■` 停止、测试（逐键试弹 1~15 核对键位）、校准、最小化、✕ 退出；曲名旁显示进度百分比（仅显示）
- **悬浮球**：点「最小化」收成 58dp 双层圆形球（可拖动，单击恢复控制条），最小化期间播放不中断；播放中球体为暖金色渐变，空闲/暂停为天蓝色渐变
- **界面风格**：光遇风暮色天空蓝 + 暖金点缀；渐变 Hero 头部、圆角卡片、彩色来源/状态胶囊标签（内置灰蓝 / 导入绿 / 在线金）
- 自动弹奏：绝对时间轴 + `uptimeMillis` 基准调度，支持多指和弦

## 项目结构

```
app/src/main/java/com/skypiano/
├── model/
│   ├── Song.kt                       乐谱数据模型（Song / Note）
│   └── RemoteSheet.kt                在线曲库索引模型
├── data/
│   ├── SkyStudioParser.kt            SkyStudio 曲谱解析器（统一格式 + BOM 编码识别）
│   ├── RemoteSheetApi.kt             在线曲库拉取（多镜像回退 + 索引缓存）
│   ├── SongRepository.kt             内置谱(assets/sheets) + 用户谱/在线谱(filesDir/songs)
│   └── CoordsStore.kt                键位坐标 DataStore + 15 键插值
├── playback/
│   ├── TimelineBuilder.kt            节拍 → 绝对时间轴，合并和弦
│   └── PlayerEngine.kt               播放调度（播放列表/上一首/下一首/暂停/停止/测试）
├── service/
│   ├── PianoAccessibilityService.kt  无障碍服务，dispatchGesture 注入手势
│   ├── FloatingService.kt            悬浮控制条 + 悬浮球 + 校准层宿主（前台服务）
│   ├── DraggableBar.kt               可拖动悬浮条容器（区分拖动与按钮点击）
│   └── CalibrateOverlayView.kt       全屏透明校准层（自绘）
└── ui/
    ├── MainActivity.kt               入口 + 页面切换
    ├── HomeScreen.kt                 权限状态、搜索、谱列表、准备演奏
    ├── OnlineScreen.kt               在线谱库页
    ├── ImportScreen.kt               曲谱导入（SkyStudio JSON）
    ├── CalibrateScreen.kt            校准说明页
    ├── Components.kt                 公共 UI 组件（渐变头部、胶囊标签、来源样式）
    └── Theme.kt                      配色 / 圆角 / 渐变背景
app/src/main/assets/sheets/           内置谱（4 首，SkyStudio 格式）
```

## 构建

技术栈：AGP 9.0.1 + Kotlin 2.3.20 + Compose BOM 2026.03.01 + Gradle 9.1.0；compileSdk 36 / targetSdk 35 / minSdk 26。

环境要求：

- Android Studio（支持 AGP 9.0 的版本），或命令行环境 + JDK 17+
- Android SDK Platform 36（`platforms;android-36`）
- 工程通过 `kotlin { jvmToolchain(17) }` 指定 JDK 17 工具链，本机没有 JDK 17 时会通过 foojay 自动下载

命令行构建（Windows 用 `gradlew.bat`）：

```bash
./gradlew :app:assembleDebug     # 调试版 → app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease   # 正式版 → app/build/outputs/apk/release/
```

也可以直接用 Android Studio `File -> Open` 打开本目录，Sync 后运行。

> 仓库与 Gradle 配置默认使用阿里云 Maven 镜像、腾讯云 Gradle 镜像以加速国内下载（见 `settings.gradle.kts`、`gradle/wrapper/gradle-wrapper.properties`）；海外环境可改回 `google()` / `mavenCentral()` 与 `services.gradle.org`。
> `compileSdk` 使用 36 而非 37，是因为 AGP 9.0.1 尚未支持 Android 37.0 平台。

### 发布签名（可选）

`assembleRelease` 默认不签名，输出未签名 APK。要生成可安装的签名正式版，自行创建密钥库并在工程根目录新建 `keystore.properties`（已被 `.gitignore` 排除，**切勿提交**）：

```properties
storeFile=signing/release.jks
storePassword=你的密码
keyAlias=你的别名
keyPassword=你的密码
```

未配置该文件时会自动跳过签名，调试版仍可正常构建安装。R8 规则见 `app/proguard-rules.pro`（保留 kotlinx.serialization 模型类）。

## 安装

把 `app-debug.apk` 或签名后的 `app-release.apk` 传到手机安装；开启 USB 调试后也可：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> 调试版与正式版签名不同，不能互相覆盖安装，切换前请先卸载旧版。

## 使用步骤

1. 打开 App，在首页依次完成：
   - **无障碍服务** → 去开启：系统设置中开启「光遇自动弹琴」
   - **悬浮窗权限** → 去授权
   - **键位校准** → 去校准 → 点「开始悬浮校准」
2. 校准：打开光遇，**横屏**进入钢琴界面，在校准层提示下依次点击 1 号键（最低音）中心和 15 号键（最高音）中心，核对蓝色圆点后点「保存」。
   - 先按「左上=1 号、右下=15 号」试；回到悬浮条点「测试」逐键试弹，若音阶由高到低，重新校准并把两个键对调。
3. 在 App 首页搜索并点选乐谱 → 「准备演奏」，悬浮控制条出现。
4. 切到光遇钢琴界面，建议把悬浮条拖到不挡琴键的位置（如屏幕顶部角落），点 ▶ 开始自动弹奏。

### 获取更多乐谱

- **在线谱库**：首页顶栏点「在线」→ 按曲名/作者搜索 → 点曲目卡片导入（卡片显示「已导入」表示本地已有，可再次点击覆盖更新）。
  - 数据源为 StageGuard/SkyAutoPlayerScript 的 `shared_sheets.json` 索引 + `shared_sheets/*.txt`。
  - 按 `fastly.jsdelivr.net → cdn.jsdelivr.net → 作者 CDN → raw.githubusercontent.com` 顺序自动尝试可用镜像；索引会缓存到本地，断网时可用上次缓存。
- **手动导入**：首页点「导入」→ 粘贴 SkyStudio 曲谱内容 → 「解析并保存」。导入的曲目在首页标记为「导入/在线」，可在详情弹窗删除。

## 曲谱格式（与在线共享曲库一致）

所有曲谱（内置、手动导入、在线）都使用 SkyStudio 导出格式：`.txt` 文件内容是一个 JSON 数组。

```json
[{"name":"示例曲","author":"我","bpm":120,
  "songNotes":[{"time":0,"key":"1Key0"},{"time":500,"key":"1Key2"},
               {"time":1500,"key":"1Key0"},{"time":1500,"key":"1Key2"}]}]
```

- `songNotes` 每项：`time` 为按下时间（**绝对毫秒**），`key` 为琴键名 `1Key0` ~ `1Key14`
- `1Key0` = 最低音（本应用编号 1）… `1Key14` = 最高音（编号 15）
- 同一 `time` 的多个 `key` 即和弦（同时按下）
- 编码支持 UTF-8 / UTF-16LE / UTF-16BE（带 BOM 均可）——共享曲库原文件是 UTF-16LE
- 播放时内部固定换算 `bpm=120`、`beat = time / 500`，完整保留原始节奏；界面显示的 BPM 120 仅为此换算值

## 注意事项

- 自动弹琴属于第三方辅助工具，可能违反游戏用户协议，请仅用于个人学习与自用，不要商业化分发。
- 需要游戏保持在前台、屏幕常亮；部分厂商系统（小米/华为等）需在电池设置中允许本应用后台运行。
- 悬浮条与校准层均为悬浮窗，若遮挡琴键请拖动悬浮条避让。
- iOS 无法实现（系统不允许注入触摸）。

## 致谢

- 在线曲库数据：[StageGuard/SkyAutoPlayerScript](https://github.com/StageGuard/SkyAutoPlayerScript) 的 `shared_sheets`
- 曲谱格式：SkyStudio 导出格式

## 许可

本项目以 [MIT License](LICENSE) 开源，仅供学习与个人使用。
