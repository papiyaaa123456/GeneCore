# 示例附属 `simple-addon`

本目录是被主体 Gradle `exampleAddon` sourceSet 直接编译验证的示例附属，展示：
- Java API：器官、基因、核心基因效果追加、行为、遗传规则、物种、教程章节、机器、配方、配置、标签；
- JSON API：`gene_spore_veil.json`；
- 纯 Java 验证入口：`SimpleAddonVerification`（15 项检查，0 失败）。

运行验证：

```powershell
.\gradlew.bat stage22ExampleAddonRun --console=plain
```

真实独立 NeoForge 附属模组的接入步骤与模板见 `../addon-template/README.md` 和 `../../docs/extension/EXAMPLE_ADDON.md`。
