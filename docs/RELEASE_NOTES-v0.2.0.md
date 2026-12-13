# Litematica BannerCraft 0.2.0 测试版（未发布）

> 状态：**测试构建**，游戏内验证通过后再发布。
> 本版本新增 Minecraft 26.4、1.21.11、1.21.1 支持；26.1 / 26.2 / 26.3 保持兼容。

## 下载（测试包）

| 文件 | Minecraft | Litematica | MaLiLib | Fabric API | Java |
|---|---|---|---|---|---|
| `litematica-bannercraft-0.1.0+26.4.jar` | 26.4 | 0.30.0 | 0.31.0 | 0.169.4+26.4 | 25 |
| `litematica-bannercraft-0.1.0+26.3.jar` | 26.3 | 0.29.2 | 0.30.3 | 0.169.0+26.3 | 25 |
| `litematica-bannercraft-0.1.0+26.2.jar` | 26.2 | 0.28.9 | 0.29.7 | 0.161.2+26.2 | 25 |
| `litematica-bannercraft-0.1.0+26.1.jar` | 26.1 / 26.1.1 / 26.1.2 | 0.27.15 | 0.28.13 | 0.155.3+26.1.2 | 25 |
| `litematica-bannercraft-0.1.0+1.21.11.jar` | 1.21.11 | 0.26.17 | 0.27.21 | 0.141.7+1.21.11 | 21 |
| `litematica-bannercraft-0.1.0+1.21.1.jar` | 1.21.1 | 0.19.61 | 0.21.10 | 0.116.19+1.21.1 | 21 |

## 安装

- 纯客户端：`mods/` 放入 Fabric API + Litematica + MaLiLib + 对应打印机 + 本模组 jar；服务端无需安装。
- 只保留一个本模组 jar，避免 0.1.0 正式版与测试版同时存在。

## 测试重点

详见 `docs/测试清单-新版本.md`。重点验证：启动/Mixin、`B` 设置界面、投影扫描与 HUD、`G` 无头合成、Easy Place 选旗、打印机拦截与自动换手。

## 已知限制

- 1.21.1 没有 bricks / curly_border 的图案物品（1.21.2+ 才加入），用到这两种图案的投影在该版本无法完整合成。
- 1.21.x / 26.4 为首次运行验证；如有异常请附 `logs/latest.log`。

## 许可证

MIT；Litematica / MaLiLib 为 LGPLv3，仅运行时依赖、不打包；Litematica Printer 为 AGPL，兼容层只做运行时交互。
