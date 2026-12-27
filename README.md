<p align="center">
  <img src="res/mipmap-xxxhdpi/ic_launcher.png" width="128" alt="健腹轮计数 icon">
</p>

<h1 align="center">健腹轮计数 · Ab Roller Counter</h1>

<p align="center">
  <b>把安卓手表变成一台自动数数的健腹轮计数器</b><br>
  戴上手表，推拉一次数一次，结束后按天回看每一组成绩。
</p>

<p align="center">
  <img alt="platform" src="https://img.shields.io/badge/platform-Android%20Watch%20(API%2030%2B)-3DDC84?style=flat-square&logo=android&logoColor=white">
  <img alt="version" src="https://img.shields.io/badge/version-2.8%20(code%209)-0A84FF?style=flat-square">
  <img alt="build" src="https://img.shields.io/badge/build-aapt2%20%2B%20d8%20(no%20Gradle)-30D158?style=flat-square">
  <img alt="deps" src="https://img.shields.io/badge/dependencies-0%20(only%20framework)-FF9F0A?style=flat-square">
  <img alt="license" src="https://img.shields.io/badge/license-MIT-blue?style=flat-square">
</p>

---

## 为什么做这个

做健腹轮的时候没人帮你数数，也很容易数着数着就忘了这是第几组。
这个 App 直接跑在**圆形安卓手表**上：利用手腕上的加速度计和陀螺仪感知每一次「推出 → 收回」，
实时显示次数、用时和频率；每组结束自动保存，主页一眼就能看到「今天做了几组、一共多少次」，点进去是完整的历史记录。

- 🎯 **真计数，不是摇一摇**：加速度 + 陀螺仪双路，主方向投影 + 迟滞状态机，只认真实的完整来回
- ⌚ **为圆屏而生**：整屏 SwiftUI 风格深色界面，大号圆润数字、胶囊按钮，单手可点
- 📋 **每组都有记录**：按天分组的历史页，知道今天第几组；长按可删除误记（带确认弹窗）
- 🔒 **纯本地**：不申请网络权限，没有广告、没有账号、没有第三方依赖，数据只存在手表的 SharedPreferences
- 🛠️ **单脚本构建**：只用 `aapt2 + javac + d8 + apksigner`，一个 `./build.sh` 直接出 APK，不需要 Gradle / Android Studio

## 界面预览

| 主页 | 历史记录 | 删除确认 |
| :---: | :---: | :---: |
| ![主页](docs/screenshots/main.png) | ![历史记录](docs/screenshots/history.png) | ![删除确认](docs/screenshots/delete-confirm.png) |
| 状态胶囊 · 实时次数 · 用时/频率 · 今日组数入口 · 主按钮 | 按天分组、组内倒序，顶部汇总总组数与总次数 | 自绘居中卡片，大号「取消 / 删除」胶囊按钮，返回键或点空白即关闭 |

## 功能

- **实时计数**：大号数字显示当前次数，副标题显示用时与「次/分」频率
- **灵敏度三档**（低 / 中 / 高）：对应不同加速度阈值，适应不同力度与垫子
- **震动反馈**：每计一次轻震一下，不用盯着屏幕
- **保存与统计**：每次结束后保存为一条记录 `{开始时间, 次数, 用时}`，最多保留 500 组
- **今日第几组**：计数中状态胶囊直接显示「计数中 · 今日第 N 组」，开始前就知道这是今天第几组
- **历史入口胶囊**：主页下方胶囊显示「今天 N 组 · M 次 ›」；今天还没练则显示上次记录或「历史记录 · 暂无记录 ›」
- **历史记录页**：按天倒序分组（今天在最上面），每行「第 N 组 / HH:mm · 用时 / N 次」；顶部「共 N 组 · M 次」汇总
- **长按删除**：长按任一组弹出确认卡片，删除、取消、点空白、按返回键都符合预期
- **旧数据迁移**：老版本只存一条「上次记录」，首次启动自动搬进历史记录，不丢成绩

## 安装

### 方式一：直接安装预编译 APK

到 [Releases](../../releases) 页面下载最新的 `AbRollerCounter-<版本>.apk`，然后（手表已开启无线调试）：

```bash
adb connect <手表IP>:<端口>
adb install -r AbRollerCounter-2.8.apk
```

### 方式二：自己构建

环境要求：macOS / Linux，JDK 17，Android SDK（`platforms/android-34` 与 `build-tools/34.0.0`）。

```bash
git clone https://github.com/1254455745/ab-roller-watch.git
cd ab-roller-watch
./build.sh
# 产物：dist/AbRollerCounter.apk

adb install -r dist/AbRollerCounter.apk
```

> SDK 默认从 `~/android-build/sdk` 读取，也可用 `ANDROID_HOME` 指定；JDK 默认从 `JAVA_HOME` 或 `~/android-build/jdk` 自动探测。
> 首次构建会自动生成 `keystore.jks`（不会提交到仓库）；如果要和已安装版本保持同签名，请自备同一把密钥放到项目根目录。

## 使用说明

1. 打开 App，选好灵敏度（默认「中」，偏轻或垫子软可以先试「高」，动作幅度大/爆发力强可选「低」）
2. 点绿色大按钮 **开始计数**（先静置约 1.5 秒，等启动瞬间的晃动过去）
3. 正常做组，每完成一次完整推出 + 收回计 1 次并轻震
4. 组间休息时不用动按钮；一组做完点 **结束并保存**，这一组就进历史了
5. 回到主页点下方胶囊进入**历史记录**，看今天第几组、每组多少下；误记了长按删除
6. 底部小胶囊：**清零**（当前次数归零）、**灵敏 低/中/高**、**+1**（补记一次，方便补数或测试）

## 计数原理

核心在 [`RepDetector.java`](src/com/zhenan/abroller/RepDetector.java)，目标是**只数真正的推拉周期**，不数走路、甩手、表带晃动：

1. **去重力**：加速度传感器输出去掉重力分量，得到线性加速度；陀螺仪角速度同步作为第二路信号
2. **找推拉轴**：对最近约 2.5 秒（128 个采样，~50Hz）的窗口做协方差分析，取**主特征向量**作为「推拉轴」的方向
3. **投影成一维信号**：把三轴信号投影到推拉轴上，得到沿推拉方向来回摆动的标量 $s(t)$，再做一次低通滤波（约 0.2 秒时间常数）滤掉抖动毛刺
4. **带迟滞的过零状态机**：
   - $s$ 冲过 $+T$ 记一次「出去」，回落到 $-T$ 记一次「回来」
   - 凑齐一次完整来回（出 → 回 → 出）才计 1 次
   - 半周期短于 `MIN_HALF_MS`（0.8 秒）不认，防止手抖/连续小晃动被误计
5. **计次用加速度路**（实测更稳），陀螺仪路同步记录用于校准
6. 开始后的前 **1.5 秒**为静置期，启动点击造成的晃动不计入

灵敏度阈值 $T$：

| 档位 | 加速度阈值 |
| :--- | :---: |
| 低 | 0.26 m/s² |
| 中 | 0.18 m/s² |
| 高 | 0.13 m/s² |

## 项目结构

```text
ab-roller-watch/
├── AndroidManifest.xml              # 清单：版本号、权限（仅 VIBRATE，无网络）
├── build.sh                         # 单脚本构建（aapt2 → javac → d8 → zipalign → apksigner）
├── res/mipmap-xxxhdpi/ic_launcher.png
├── docs/screenshots/                # README 展示用的手表截图
└── src/com/zhenan/abroller/
    ├── MainActivity.java            # 主页：计数界面、按钮、状态胶囊
    ├── RepDetector.java             # 计数算法：双路信号 + PCA 主轴 + 迟滞状态机
    ├── HistoryActivity.java         # 历史页：按天分组、长按删除、自绘确认卡片
    ├── SessionStore.java            # 每组数据持久化（SharedPreferences JSON）
    └── Sw.java                      # SwiftUI 风格语义色 / 字体 / 胶囊 / 按压反馈
```

## 数据与存储

- 存储位置：`SharedPreferences("ab_roller")`
- `history_v1`：JSON 数组，每条 `{"t": 开始毫秒时间戳, "r": 次数, "d": 用时秒数}`，按时间升序，最多 500 条
- 旧键 `last_session` 会在首次读取时自动迁移为历史记录

## 开发笔记

- **圆屏布局**：根容器用 `Gravity.CENTER`，宽元素只放在屏幕中段，避免被圆角裁掉
- **版本号**：`aapt2 link --version-code/--version-name` 不会覆盖 `AndroidManifest.xml` 里显式写的值，改版本请直接改清单
- **返回键**：Android 13+ 的手表上 `onBackPressed()` 拦不住，需用 `getOnBackInvokedDispatcher().registerOnBackInvokedCallback(...)`；历史页的确认弹窗就是这样拦截返回键的
- **不弹系统对话框**：系统 `AlertDialog` 在圆屏上排版很怪，所以确认框完全自绘（遮罩 + 居中圆角卡片 + 两个等宽胶囊按钮）

## 版本记录

| 版本 | versionCode | 变更 |
| :--- | :---: | :--- |
| **2.8** | 9 | 删除确认改为自绘卡片：居中弹窗、等宽「取消 / 删除」胶囊按钮；返回键 / 点空白 / 取消均只关闭弹窗不删除 |
| 2.7 | 8 | 新增历史记录页（按天分组、今日第几组、长按删除）；主页加历史入口胶囊；每组记录持久化，旧版 `last_session` 自动迁移 |
| 2.6 及更早 | — | 计数核心 v2（加速度 + 陀螺仪双路、PCA 主轴、迟滞状态机）、三档灵敏度、震动反馈、SwiftUI 风格界面 |

## License

[MIT](LICENSE) © 2026 zhenan
