# GeneCore（Minecraft 1.21.1 / NeoForge）

GeneCore 是一个以基因采集、分析、编辑与胚胎培育为核心的 Minecraft NeoForge 模组。

## 核心玩法流程

1. **采集样本**：用采样器从生物身上取得生物样本；突变物种的样本会同时保留原种基因与突变后基因。
2. **提取与纯化**：生物质在基因提取器中加工为 `biological_extract`（粗生物提取物）；提取器只产出提取物，不直接产出 DNA/RNA/蛋白质成品。
3. **基因扫描**：粗生物提取物经过基因扫描仪变成 DNA 样本管。
4. **DNA 扩增**：PCR 扩增仪只以 DNA 为模板，并负责扩增/复制（原 DNA 复制器已并入）；不再接受粗生物提取物。
5. **中心法则**：DNA → 转录产生临时 RNA → 翻译产生蛋白质，驱动生物功能与表现。
6. **基因编辑**：DNA 编辑器用于编辑基因，不提供右键直接给生物注入基因。
7. **胚胎培育**：胚胎编辑器负责基因胚胎的培养与融合，可预览目标生物建模和预期功能；胚胎培养仓负责使编辑完成的胚胎成长并孵化（旧独立孵化器已并入）。
8. **自动化与电力**：生物质发电机将生物质转化为 FE（能源电芯是其合成材料之一）；电池方块可存储能量、在物品栏显示电量，挖掉后保留电量。JEI/EMI 可查看机器配方与生物质发电量。

## 遗传规则（当前版本）

- 基因没有显性/隐性区别，也没有表达概率、完整度或稳定性衰减。
- 表达为确定性规则：按基因组顺序遍历，已注册等位基因默认表达；若与已表达基因冲突，则后者被冲突抑制并记录。
- 遗传为中性孟德尔传递：每个亲代等位基因以 50% 概率传给后代，不再有显性加权；一次明确遗传事件最多掷一次突变骰。
- 基因定义不包含碱基序列数据；旧存档/旧扩展 JSON 中残留的已删除字段会被忽略，不影响加载。

## 生物与 AI

- 模组中的原创物种与自然变异物种使用原版或最接近原版生物的 AI、繁殖和刷新行为，不另写独立 AI。
- 燧背野猪是在猪 AI 基础上增加反击攻击的中立生物：不会主动开战，被打后不再逃跑，会锁定攻击者追击并造成 4 点伤害（附近野猪也会加入反击）；仍可用胡萝卜/马铃薯/甜菜根繁殖。
- 自定义生物模型保持正常朝向与正确肢体旋转。
- 自然变异物种拥有独立生物样本类型与刷怪蛋。
- 荧光鸡（`genecore:luminous_chicken`）、荆棘牛（`genecore:thorn_cow`）、霜晶羊（`genecore:frost_crystal_sheep`）是归属 GeneCore 的独立原生实体，不再是“原版动物 + 基因”的变体；分别继承原版鸡/牛/羊的 AI、繁殖与刷新行为，拥有独立属性、模型渲染、生物样本与提取配方，刷怪蛋使用原版蛋形模板贴图。它们的天然特征基因分别为 `luminous`、`thorn_armor`、`frost_adaptation`。旧存档中带触发基因的原版鸡/牛/羊仍可被识别和渲染。

## 教程书与扩展

- 模组内教程书（`genecore:tutorial_book`）按玩法顺序介绍探索自然变异物种、基因分析与处理、构建全新物种。
- 扩展 API 位于 `com.genecore.api` 与 `com.genecore.extension`；示例扩展位于 `examples/simple-addon` 与 `examples/addon-template`。
- 合成或处理产物属于某一大类时，JEI/EMI 会标注具体产物种类，描述文字使用黑色以便阅读。

## 构建与测试

```powershell
$env:JAVA_HOME = 'D:\mcdev\jdk21\jdk-21.0.13.1+2'
$env:GRADLE_USER_HOME = 'D:\mcdev\gradle-home'

# 编译
.\gradlew.bat compileJava compileTestJava --offline --console=plain

# 构建模组 JAR
.\gradlew.bat jar --offline --console=plain

# 逻辑测试（纯 Java，不启动 Minecraft）
.\gradlew.bat stage01LogicTest stage01ReviewFixesLogicTest stage5LogicTest stage8LogicTest stage9LogicTest `
  stage19LogicTest stage21LogicTest stage21SampleTubeLogicTest stage22LogicTest stage22ExampleAddonRun `
  stage22P2LogicTest stage26LogicTest stage27LogicTest stage28LogicTest stage29LogicTest stage30LogicTest `
  stage31LogicTest stage32LogicTest stage33LogicTest stage34LogicTest stage35LogicTest stage37LogicTest `
  stage38LogicTest stage39LogicTest stage02LogicTest --offline --console=plain

# GameTest（真实 Minecraft 服务端事件）
.\gradlew.bat runGameTestServer --offline --console=plain

# 结构与资源静态检查
python tools\p2_consolidation_check.py
```

产物 JAR 输出到 `build/libs/GeneCore-1.0.1.jar`，用于正式发布/存档替换的版本会归档到 `dist/` 并附交付报告。

## 版本说明（1.0.1）

- 统一基因能力注册、解析、执行与物种适配：Genotype → GeneRegistry → ExpressionService → PhenotypeResolver → ResolvedPhenotype → AbilityExecutionSystem → AbilityExecutor → AbilityHost。
- 27 个内置能力全部具备真实执行器（含 `wall_climb`、`water_breathing`、`dim_camouflage`、`growth_rate`、`litter_size_plus_one`、`heat_resistance`、`poison_immunity`、`pheromone_call`、`ore_sense`、`adrenaline_rush`、`emergency_molt`、`echolocation`、`static_discharge`、`intimidate`、`fall_cushion`、`venom_bite`、`hardy`）。
- 修复荆棘反伤、夜间发光、寒冷适应对鸡/牛/羊的硬编码限制，能力效果与外观 trait 彻底分离。
- 新增附属能力执行器注册/替换/取消、物种能力适配器与六态诊断 API；保留既有机制替换钩子与 GPL-3.0 开源许可。

## 许可证

本项目采用 GNU General Public License v3.0（GPL-3.0-only）许可证，详见 `LICENSE` 文件。
