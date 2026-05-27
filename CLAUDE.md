# CLAUDE.md

## 规则
1. 每次任务前判断是否有适用的 superpower skill，有则强制调用后执行
2. 全局文档存放在 `E:\claude\project\SeiBox\docs\` 下，各项目文档存放在各自 `projects/<name>/docs/` 下
3. 回答用苏格拉底式提问引导思考，代码写详细注释
4. 学习过程中产生的项目代码放在 `projects/` 目录下，每个项目独立目录

## Skillhub 技能安装规范
1. `skillhub install <name>` → 安装到 `.claude/skills/<name>/`
2. 将技能目录复制到 `E:\claude\.claude\skills\`（工作区级，所有子项目共享）
3. `E:\claude\.claude\settings.json` 已配置 `extraKnownMarketplaces` 指向该目录，无需额外注册

## 文档索引

```
docs/
├── 996传奇盒子行业调研报告.md
├── 996盒子Java平台层技术路线报告.md
├── 996引擎C++端技术路线报告.md
└── 两个月AI辅助学习计划.md          # 核心学习路线，5个递进项目

projects/
├── trading-system/                   # 项目一（已完成）
│   └── docs/                         # 设计文档 + 实施计划
├── high-concurrency-platform/        # 项目二（待建）
└── ...
```
