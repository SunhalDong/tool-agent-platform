# 原型

Axure 原型目录。约定：`.rp` 源文件与导出的 HTML 文件夹**同名、并列放置**。

```
document/原型/
├── 智能体开发与工具集成平台.rp      # Axure RP 11 源文件
└── 智能体开发与工具集成平台/        # 导出的 HTML，双击 index.html 预览
    ├── index.html
    ├── start.html
    ├── data/  files/  images/  plugins/  resources/
    └── 各页面.html
```

## 导出 HTML

`.rp` 是 Axure 专有格式，HTML 页面必须在 Axure 中导出，无法由其它工具生成。原型有修改后重新导出一次：

1. 用 Axure RP 11 打开 `智能体开发与工具集成平台.rp`。
2. 菜单 **Publish → Generate HTML Files…**（快捷键 `Ctrl+Shift+O`；中文界面为「发布」菜单下的生成 HTML 项）。
3. 目标文件夹选择本目录 `document/原型/`，Axure 会自动生成与原型同名的 `智能体开发与工具集成平台/` 文件夹。
4. 双击其中的 `index.html`，在浏览器中预览。
