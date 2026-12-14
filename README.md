# Litematica BannerCraft · 织补

![织补图标](docs/icon.png)

> 给 Litematica 投影补上「织旗」的那一环：**读投影 → 算缺旗 → 后台织旗 → 守住放置关**。

- **纯客户端** Fabric 模组，服务端无需安装
- 支持 Minecraft **26.1 / 26.2 / 26.3 / 26.4 / 1.21.11 / 1.21.1**
- 许可证 **MIT**，欢迎 Fork / 二次开发
- 本模组不做放置动作：交给打印机 / Easy Place / 手动

## 功能

- **HUD**：显示缺旗汇总、缺旗设计列表、需要材料；按像素宽度换行，缺旗处理完自动隐藏。
- **后台合成**：自动找织布机、按缺旗清单逐层织旗；多层合成为一面、断点续合、缺料即停、背包满丢弃保底。
- **放置拦截**：投影旗格放错旗时取消放置并提示；可自动换正确旗帜，兼容常见 Litematica Printer 社区版本。
- **快捷栏预置**：把背包里的正确图案旗提前放到指定快捷栏槽（默认 7/8/9，可配置）。
- **材料列表**：织补需要的染料/图案物品会追加进投影材料列表（含材料列表 HUD），图案物品显示具体名称。
- **Easy Place 修复**：轻松放置会自动选择图案正确的旗帜。

## 下载 / 安装

从 [Releases](../../releases) 下载与你的 MC 版本对应的 jar：

| MC | 本模组 jar | Litematica | MaLiLib | Fabric API |
|---|---|---|---|---|
| 26.1 / 26.1.1 / 26.1.2 | `litematica-bannercraft-0.2.1+26.1.jar` | 0.27.15 | 0.28.13 | 0.155.3+26.1.2 |
| 26.2 | `litematica-bannercraft-0.2.1+26.2.jar` | 0.28.9 | 0.29.7 | 0.161.2+26.2 |
| 26.3 | `litematica-bannercraft-0.2.1+26.3.jar` | 0.29.2 | 0.30.3 | 0.169.0+26.3 |
| 26.4 | `litematica-bannercraft-0.2.1+26.4.jar` | 0.30.0 | 0.31.0 | 0.169.4+26.4 |
| 1.21.11 | `litematica-bannercraft-0.2.1+1.21.11.jar` | 0.26.17 | 0.27.21 | 0.141.7+1.21.11 |
| 1.21.1 | `litematica-bannercraft-0.2.1+1.21.1.jar` | 0.19.61 | 0.21.10 | 0.116.19+1.21.1 |

客户端 `mods/` 放入：Fabric API、Litematica、MaLiLib、本模组对应版本的 jar（用打印机时再加打印机模组）。

## 使用（最短流程）

1. 客户端 `mods/` 装好 Fabric API、Litematica、MaLiLib、本模组对应版本 jar；
2. 用 Litematica 正常加载并放置投影；
3. 看 HUD / 投影材料列表，确认缺哪些旗、需要哪些材料；
4. 备好材料，站到**织布机附近**，按 **`G`** 开始后台织旗（缺料会停，补料后再按 `G` 继续）；
5. 用打印机 / Easy Place / 手动放旗；织补负责拦错旗、尽量换正确旗。

> 织补**不自己放置方块**。用打印机时，必须先把打印机自己的工作开关打开。

- `B` 打开设置：总开关、HUD 开关、打印机策略、快捷栏预置等。
- 总开关 / HUD 开关是「是否开启 + 行内快捷键按钮」，可在设置里绑键。
- 详细图文流程与常见问题：[docs/使用教程.md](docs/使用教程.md)
- 配置文件：`config/litematica_bannercraft.json`

## 构建

```powershell
# 26.3（默认）
.\gradlew.bat build

# 26.2
.\gradlew.bat build "-PtargetMc=26.2" "-PtargetFabric=0.161.2+26.2" "-PtargetLitematica=0.28.9" "-PtargetMalilib=0.29.7"

# 26.1.x（按 MC 26.1 编译，Litematica/MaLiLib 用官方 26.1.2 构建）
.\gradlew.bat build "-PtargetMc=26.1" "-PtargetFabric=0.155.3+26.1.2" "-PtargetLitematica=0.27.15" "-PtargetLitematicaMc=26.1.2" "-PtargetMalilib=0.28.13" "-PtargetMalilibMc=26.1.2"
```

需要 JDK 25（设置 `JAVA_HOME`）。六版本发布打包：`.\scripts\build-all-versions.ps1 -Version 0.2.1`。

## 更多文档

- 兼容矩阵 / 验收清单：[docs/发布清单.md](docs/发布清单.md)
- 打印机适配说明：[docs/打印机适配.md](docs/打印机适配.md)
- 更新日志：[CHANGELOG.md](CHANGELOG.md)
- 贡献指南：[CONTRIBUTING.md](CONTRIBUTING.md)

## 许可证

MIT（见 [LICENSE](LICENSE)），欢迎 Fork、修改、二次发布。

Litematica / MaLiLib 为 LGPLv3，仅运行时依赖，不打包、不重分发；Litematica Printer 为 AGPL，兼容层只做运行时交互，不复制其代码。详见 [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)。
