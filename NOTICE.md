# 菜谱本 RecipeBook —— 版权与声明

**菜谱本 RecipeBook**
Copyright (C) 2026 RecipeBook contributors

本项目源代码以 **GNU General Public License v3.0（GPL-3.0）** 发布，完整许可文本见仓库根目录 [`LICENSE`](LICENSE)。

## 第三方组件

| 组件 | 版本 | 许可 | 用途 |
|---|---|---|---|
| AndroidX Core / AppCompat / Activity / RecyclerView | — | Apache-2.0 | 基础框架 |
| Material Components for Android | 1.11.0 | Apache-2.0 | Material 3 组件（按钮、对话框） |

以上组件均为开源软件，源码可在上表对应的官方渠道获取。

## 仓库内容与隐私声明

- 本仓库**不含任何菜谱、照片、视频或用户数据**；所有内容由使用者在自己的设备上录入。
- 本仓库**不含任何签名密钥**（调试密钥、发布密钥均不入库）。
- App 为纯本地单机应用，**不申请 `android.permission.INTERNET` 权限**，不联网、无账号体系。
- 为了让使用者能在系统文件管理器里直接点开、整套复制数据文件夹，App 申请 `MANAGE_EXTERNAL_STORAGE`（Android 11 及以上）／`WRITE_EXTERNAL_STORAGE`、`READ_EXTERNAL_STORAGE`（仅 Android 10），数据存放于公共目录 `Documents/菜谱本/`。该目录对手机上其他有存储权限的应用同样可读，卸载 App 后目录不会自动删除。
