# GitHub 发布步骤（v0.2.0）

> 前置：`main` / `mc-1.21.11` / `mc-1.21.1` 三个分支都已提交，`gradle.properties` 中 `mod_version=0.2.0` 一致。

## 1. 本地构建六版本

```powershell
.\scripts\build-all-versions.ps1 -Version 0.2.0 `
  -JavaHome "C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot"
```

产物在 `dist/v0.2.0/`：

- `litematica-bannercraft-0.2.0+26.1.jar`
- `litematica-bannercraft-0.2.0+26.2.jar`
- `litematica-bannercraft-0.2.0+26.3.jar`
- `litematica-bannercraft-0.2.0+26.4.jar`
- `litematica-bannercraft-0.2.0+1.21.11.jar`
- `litematica-bannercraft-0.2.0+1.21.1.jar`
- `SHA256SUMS.txt` / `litematica-bannercraft-0.2.0.zip` / `RELEASE_NOTES.md` / `LICENSE` / `THIRD-PARTY-NOTICES.md`

## 2. 推送分支和 tag

```powershell
git push origin main
git push origin mc-1.21.11 mc-1.21.1

git tag -a v0.2.0 -m "Litematica BannerCraft 0.2.0（MC 26.1-26.4 / 1.21.11 / 1.21.1）"
git push origin v0.2.0
```

推送 `v*` tag 会触发 `.github/workflows/release.yml`，自动构建六版本并创建 GitHub Release。

## 3. 手动创建 Release（如果不用 CI）

```powershell
gh release create v0.2.0 `
  "dist/v0.2.0/litematica-bannercraft-0.2.0+26.1.jar" `
  "dist/v0.2.0/litematica-bannercraft-0.2.0+26.2.jar" `
  "dist/v0.2.0/litematica-bannercraft-0.2.0+26.3.jar" `
  "dist/v0.2.0/litematica-bannercraft-0.2.0+26.4.jar" `
  "dist/v0.2.0/litematica-bannercraft-0.2.0+1.21.11.jar" `
  "dist/v0.2.0/litematica-bannercraft-0.2.0+1.21.1.jar" `
  "dist/v0.2.0/litematica-bannercraft-0.2.0.zip" `
  "dist/v0.2.0/SHA256SUMS.txt" `
  --title "Litematica BannerCraft 0.2.0" `
  --notes-file docs/RELEASE_NOTES-v0.2.0.md
```

## 4. 发布后

- 检查 Release 附件数量/文件名；
- 检查 `README` 的版本号和下载表；
- 保留 `backup/*` 标签与 v0.1.0 Release 作为回滚点。
