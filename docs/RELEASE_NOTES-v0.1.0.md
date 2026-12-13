# Litematica BannerCraft 0.1.0 · 织补

> 给 Litematica 投影补上「织旗」的那一环：**读投影 → 算缺旗 → 后台织出来 → 守住放置关**。

- 纯客户端 Fabric 模组，**服务端无需安装**
- 许可证：**MIT**（欢迎 Fork / 二次开发）
- 代码：本仓库；问题反馈请开 Issue

## 下载

| 文件 | Minecraft | Litematica | MaLiLib |
|---|---|---|---|
| `litematica-bannercraft-0.1.0+26.3.jar` | 26.3 | 0.29.2 | 0.30.3 |
| `litematica-bannercraft-0.1.0+26.2.jar` | 26.2 | 0.28.9 | 0.29.7 |
| `litematica-bannercraft-0.1.0+26.1.jar` | 26.1 / 26.1.1 / 26.1.2 | 0.27.15 | 0.28.13 |

另附 `SHA256SUMS.txt` 与完整压缩包 `litematica-bannercraft-0.1.0.zip`。

## 安装

1. 安装 Fabric Loader（0.20.1）与 Fabric API（对应 MC 版本）。
2. 在 `mods/` 中放入：**Fabric API、Litematica、MaLiLib、本模组**对应版本的 jar。
3. 启动游戏：`B` 打开织补设置，`G` 开始/停止后台合成。

## 功能

- 读取投影里的所有旗帜格（底色 + 逐层图案），HUD 显示缺旗与材料。
- 无头合成：自动开织布机、按队列织旗；多层合成为一面、断点续合、缺料即停、背包满丢弃保底。
- 放置拦截：投影旗格放错旗时取消放置并提示；可自动换正确旗帜；兼容常见 Litematica Printer 社区版本。
- 材料列表集成：染料/图案物品追加进投影材料列表。
- Easy Place 修复：轻松放置自动选正确图案的旗。

## 已知限制

- 本模组不做放置动作，实际放置交给打印机 / Easy Place / 手动。
- 打印机自身的「工作开关 / 启用打印」需用户打开；缺旗材料不足时会重试，本模组会拦截并限频提示。
- HUD 显示行数受 Litematica info HUD 设置影响（默认预留 2 行）。
- 潜影盒中的旗帜默认不计入「已合成」。
- 1.20.1 / 1.21.x 暂未支持（后续规划）。

## 许可证与第三方

- 本模组：MIT（见 `LICENSE`），**欢迎 Fork、修改、二次发布**。
- Litematica / MaLiLib：LGPLv3，仅运行时依赖，**不打包、不重分发**。
- Litematica Printer：AGPL 系，兼容层只做运行时交互（拦截 / 换手 / 版本识别），不复制其代码。
