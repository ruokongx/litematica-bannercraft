# GitHub 上传与发布步骤

## 1. 初始化远程并推送

```powershell
cd D:\DSH\dshProject\LitematicaBannerCraft
git remote add origin https://github.com/<你的用户名>/litematica-bannercraft.git
git push -u origin main
git push origin --tags
```

如果仓库已存在，用 `git remote set-url origin ...` 或直接在 GitHub 网页导入。

## 2. 打版本标签（若本地未打）

```powershell
git tag -a v0.1.0 -m "Litematica BannerCraft 0.1.0（26.1 / 26.2 / 26.3）"
git push origin v0.1.0
```

## 3. 生成发布产物

```powershell
.\scripts\package-release.ps1 -Version 0.1.0 `
  -JavaHome "C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot"
```

产物在 `dist/v0.1.0/`：

- `litematica-bannercraft-0.1.0+26.3.jar`
- `litematica-bannercraft-0.1.0+26.2.jar`
- `litematica-bannercraft-0.1.0+26.1.jar`
- `SHA256SUMS.txt`
- `LICENSE` / `THIRD-PARTY-NOTICES.md` / `RELEASE_NOTES.md`
- `litematica-bannercraft-0.1.0.zip`

## 4. 创建 GitHub Release

用 GitHub CLI：

```powershell
gh release create v0.1.0 `
  "dist/v0.1.0/litematica-bannercraft-0.1.0+26.3.jar" `
  "dist/v0.1.0/litematica-bannercraft-0.1.0+26.2.jar" `
  "dist/v0.1.0/litematica-bannercraft-0.1.0+26.1.jar" `
  "dist/v0.1.0/SHA256SUMS.txt" `
  "dist/v0.1.0/litematica-bannercraft-0.1.0.zip" `
  --title "Litematica BannerCraft 0.1.0" `
  --notes-file docs/RELEASE_NOTES-v0.1.0.md
```

或网页：Releases → Draft a new release → 选 `v0.1.0` → 上传上面文件 → 正文粘贴 `docs/RELEASE_NOTES-v0.1.0.md`。

## 5. 仓库设置建议

- **Fork**：GitHub 默认允许 Fork；本项目 MIT，无需额外声明，README 已写「欢迎 Fork」。
- Description：`Litematica 附属模组：投影缺旗统计 + 无头织旗 + 放置拦截（纯客户端，MIT）`
- Topics：`minecraft` `fabric` `litematica` `banner` `client-side` `mit`
- 建议开启 Issues（问题反馈）与 Discussions（可选）。

## 6. 发布后检查

1. Actions 里 `build` workflow 三个矩阵全绿。
2. Release 附件齐全、`SHA256SUMS.txt` 可校验。
3. README 的下载段落（相对链接 `../../releases`）点击可到 Releases 页。
