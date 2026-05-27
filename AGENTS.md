# AGENTS.md

## 规则

1. 当需要调用技能时遵循superpower和deep-teach skill。
2. 全局文档存放在 `E:\Codex\project\SeiBox\docs\` 下，各项目文档存放在各自 `projects/<name>/docs/` 下
3. 与用户的对话、项目文档、README 和新增说明默认使用中文，只有接口名、代码标识、必要英文术语保留原文；回答时仍用苏格拉底式提问引导思考，代码写详细注释
4. 学习过程中产生的项目代码放在 `projects/` 目录下，每个项目独立目录
5. 每次提交项目代码前，必须同步更新根目录的 README.md(核心维护文档，用于快速了解项目架构) 文件以保持文档与实现一致，内容需涵盖项目架构（模块结构、核心类关系及数据流）、用法说明（环境配置、启动步骤与 API 示例）以及后续优化项（待重构模块、性能瓶颈与已知限制）三个核心部分。
6. 当开发一个新功能时，搜索市面上或github的成熟方案，作为参考
7. 只要真的调用技能，就在开头明确告诉用户正在用哪个 skill。

## AGENTS 继承

1. 根目录 `AGENTS.md` 是全局默认规则。
2. 如果目标文件所在目录或其更近的上级目录存在 `AGENTS.md`，优先使用距离目标文件最近的那份补充或覆盖项目规则。
3. 子目录 `AGENTS.md` 只写该项目特有规则，未覆盖部分继续继承根规则。

## Skillhub 技能安装规范

1. `skillhub install <name>` → 安装到 `.Codex/skills/<name>/`
2. 将技能目录复制到 `E:\Codex\.Codex\skills\`（工作区级，所有子项目共享）
3. `E:\Codex\.Codex\settings.json` 已配置 `extraKnownMarketplaces` 指向该目录，无需额外注册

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

## 已安装skills

- superpower
- UI Ux Pro Max
- deep-teach
