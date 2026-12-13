# 贡献指南（Contributing）

感谢关注 Litematica BannerCraft（织补）！

## 许可证

- 本项目采用 **MIT**。提交的代码默认按 MIT 授权（inbound = outbound）。
- 欢迎 **Fork、修改、二次发布**，只需保留 `LICENSE` 中的版权声明。
- **禁止**直接复制 AGPL/GPL 模组的代码进本仓库；Litematica / MaLiLib 为 LGPLv3，只能作为运行时依赖（`compileOnly` / 用户自行安装），不得打包或重分发其 jar。
- 参考/借鉴其它 MIT 项目代码时，请在 `THIRD-PARTY-NOTICES.md` 中补充署名。

## 开发环境

- JDK **25**（设置 `JAVA_HOME`，或在本机未入库的 `gradle.properties` 中配置 `org.gradle.java.home`）
- 首次构建会联网下载 Minecraft / Fabric / Litematica / MaLiLib 依赖

```powershell
# 26.3（默认）
.\gradlew.bat build

# 26.2
.\gradlew.bat build "-PtargetMc=26.2" "-PtargetFabric=0.161.2+26.2" "-PtargetLitematica=0.28.9" "-PtargetMalilib=0.29.7"

# 26.1.x（按 MC 26.1 编译，依赖用官方 26.1.2 构建）
.\gradlew.bat build "-PtargetMc=26.1" "-PtargetFabric=0.155.3+26.1.2" "-PtargetLitematica=0.27.15" "-PtargetLitematicaMc=26.1.2" "-PtargetMalilib=0.28.13" "-PtargetMalilibMc=26.1.2"
```

> 注意：PowerShell 下 `-Pxxx=26.2` 这类参数**必须加引号**，否则会被截断成 `26`。

## 提交前检查

1. 三个目标版本都能编译通过（`build/libs/` 下三个 jar）。
2. jar 内 `fabric.mod.json` 的 `minecraft` / `litematica` / `malilib` 依赖范围与目标版本一致。
3. 涉及以下模块时请在游戏内实测：
   - 投影扫描 / HUD / 材料列表
   - 无头合成（`G`）
   - Easy Place 选旗
   - 放置拦截与自动换手（建议同时用 Easy Place + 打印机各测一次）
4. CI（`.github/workflows/build.yml`）必须全绿。

## PR 建议

- 一个 PR 只做一件事；修 bug 附带复现步骤/日志。
- 新增配置项必须同时补 `zh_cn.json` 与 `en_us.json` 的 `prettyName` / `name` / `comment`。
- 涉及版本差异的代码请放到 `compat/` 或 `runtime/` 里的兼容类中，并在 PR 说明影响的 MC 版本。
- 不要提交 `Minecraft/`、`.research/`、`build/`、`run/`、`libs/`、`dist/` 等本地目录（已在 `.gitignore`）。
