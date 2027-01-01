# GeneCore 附属开发模板（API 1.0.0）

本目录是第三方 NeoForge 附属模组的最小模板，不在主体工程中自动编译（示例编译验证见 `examples/simple-addon`）。

## 目录

```
examples/addon-template/
├── README.md
├── build.gradle                         # 独立附属模组 Gradle 参考配置
└── src/main/
    ├── java/com/example/templateaddon/
    │   ├── TemplateMod.java             # @Mod 入口，构造器调用 bootstrap()
    │   └── TemplateAddon.java           # GeneCoreAddon 实现：Java + JSON 注册
    └── resources/
        └── data/templateaddon/genecore/example_gene.json
```

## 使用步骤

1. 复制本目录到自己的 NeoForge 1.21.1 / Java 21 模组工程。
2. 修改包名、`modId`（例如 `templateaddon`）、显示名与版本；确保 `modId` 与所有注册 ID 的命名空间一致。
3. 在 `src/main/resources/META-INF/neoforge.mods.toml` 声明：
   - `modLoader = "javafml"`、`loaderVersion` 对应 NeoForge 21.1.x；
   - `[[mods]] modId = "templateaddon"`；
   - `[[dependencies.templateaddon]] modId = "genecore" type = "required" versionRange = "[1.0.0,)" ordering = "AFTER" side = "BOTH"`。
4. 准备 GeneCore 主体作为编译依赖（把主体源码/编译产物加入 classpath，或安装到本地 Maven 后依赖 `com.genecore:genecore:1.0.0`）。
5. 编写自己的实体/物品/方块/刷怪蛋/样本物品/模型/贴图/语言键（由附属的 NeoForge 注册完成）。
6. 构建附属 JAR 并放入 `mods/`，与 GeneCore 主体一起加载。

> 不要复制主体 `GeneCore` 的 `@Mod` 类；附属只调用 `GeneCoreApi.registerAddon(...)`。
> `GeneCore` 会在 `FMLLoadCompleteEvent` 冻结扩展平台，因此附属必须在模组构造阶段调用 `registerAddon`。

## 可扩展点

- Java API：基因/分类/效果贡献/物种/器官/数据类型/行为/遗传规则/机器/配方/教程章节/世界生成/配置/标签。
- JSON 方式：`ctx.registerJson(fileName, jsonText)` 或 `ctx.registerJsonData(fileName, jsonObject)`，格式见 `docs/extension/JSON_DATA_FORMAT.md`。
- 脚本接口：`ctx.registerScript(...)` 仅登记元数据，API 1.x 不执行脚本（`SCRIPT_ENGINE_UNAVAILABLE`）。
