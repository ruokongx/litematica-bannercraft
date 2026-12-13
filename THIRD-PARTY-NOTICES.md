# 第三方声明与许可证

本项目 **Litematica BannerCraft** 采用 MIT 许可证（见 `LICENSE`）。
以下列出构建期依赖、可借鉴来源与许可证红线。

## 编译期依赖（不随本项目分发）

本项目在开发/构建时引用以下模组 jar，但它们**不被打包、不随本项目分发**，由使用者自行从官方渠道下载
（见 `scripts/fetch-deps.ps1`）：

| 模组 | 版本 | 许可证 | 用途 |
|---|---|---|---|
| [Litematica](https://modrinth.com/mod/litematica)（sakura-ryoko 维护版） | 26.3-0.29.2 | LGPLv3 | 投影数据来源；本模组通过其公开 API 读取投影 |
| [MaLiLib](https://modrinth.com/mod/malilib) | 26.3-0.30.3 | LGPLv3 | 配置/热键/HUD 框架 |

> 本项目与 Litematica / MaLiLib 作者无隶属关系。若在整合包中分发，请遵守 LGPLv3 各自条款。

## 可借鉴来源（代码借用需署名）

| 项目 | 许可证 | 状态 |
|---|---|---|
| [Litematica EasyPlaceFixPlus](https://github.com/AELLCOM/litematica-easyplacefixplus) | MIT | 目前**未复制**其代码；若将来借鉴，需在本文件保留其版权行与 MIT 许可证全文 |

## 仅参考思路（禁止复制代码）

| 项目 | 许可证 | 说明 |
|---|---|---|
| [Litematica Material HUD & Chest Finder](https://modrinth.com/mod/material-hud) | GPL-3.0-or-later | 只参考功能设计与行为，禁止复制代码 |
| [Litematica Printer](https://modrinth.com/mod/litematica-printer) | AGPL-3.0-only | M4 集成时走「包级拦截 + 暴露 API」，禁止复制代码 |

## 文档与资料引用

- [Minecraft Wiki · Banner / Banner patterns](https://minecraft.wiki/w/Banner)（旗帜数据格式、图案清单、6 层上限）
- [Fabric 官方文档](https://docs.fabricmc.net/)（26.1+ 去混淆、非 remap Loom、fabric.mod.json）
