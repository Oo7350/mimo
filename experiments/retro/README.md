# Mimo 复盘议题对照实验

## 可以从当前实验得出什么

[离线结果](results.md)和[原始记录](baseline.json)来自同一次规则基线测量。12 个手工构造的案例覆盖 27 张合成卡片，其中空报告用于验证不调用模型。其余 11 例共出现 32 个分组，每例最多展示三个，规则选中 24 个。三个超过展示上限的案例共遗漏 8 组，其中待办 3 组、进行中 2 组、已完成 2 组、有验收通过记录 1 组。

例如「缺陷重开」中，重开的缺陷同时属于重开、缺陷、无验收通过记录和进行中。规则前三项都指向同一张卡，另一张待办卡没有入选。后续评估要检查议题是否重复聚焦少数任务。展示更多组也可能挤占高优先级风险，不能只依据覆盖率选方案。

这些数字描述给定样本下的规则选择行为。样本未按真实项目的频率抽样，不能推断生产环境分布、模型有效性或团队效率提升。

## 复现规则基线

从仓库根目录执行，使用项目 JDK、Maven 和 Python 3.10 以上版本。无需数据库或密钥。测试调用实际 ReportRetroService，独立列出每例预期分组和来源编号，并模拟模型不可用。每次实验后先归档 target 输出，再运行下一次。

```powershell
mvn -f backend/pom.xml -pl mimo-app -am test "-Dtest=RetroEvaluationTest" "-Dsurefire.failIfNoSpecifiedTests=false"
python tools/retro_eval.py backend/mimo-app/target/retro-offline.json
python -B tools/test_retro_eval.py
```

## 2026-12-29 真实模型小样本试跑

[试跑记录](pilot.md)与[逐例数据](pilot.json)使用预选的三个合成案例，分别覆盖缺陷重开、不同验收路径和多组重叠。通过独立 Python 客户端读取项目 REPORT_RETRO@v1，使用 deepseek-flash 非思考模式，温度 0.2，每次输出上限 240 tokens。与 Java 全量实验的输出上限和客户端不同，耗时仅代表本次调用。输入仅含固定分组代码、名称和数量。接口返回三次共 756 tokens，没有重试。

两种方法均选中 9/15 个分组，每例内去重后共覆盖 8/12 张卡。缺陷重开案例里，两种方法各选了三个议题，却都只涉及同一张卡。不同验收路径案例中，模型把「无验收通过记录」表述成「缺少验收记录」。前者也可能有打回记录，不能直接认定验收资料缺失。机器校验只确认分组存在且问题格式合格。三例未做人工评分，不能证明模型优于规则。

在仓库根目录可离线复核并生成六行盲评表。只向评分人提供 CSV。已有同名表时工具拒绝覆盖，避免误删评分。

```powershell
python -B tools/test_retro_eval.py
python tools/retro_eval.py experiments/retro/pilot.json --sheet review.csv
python tools/retro_eval.py experiments/retro/pilot.json --score review.csv
```

`python tools/retro_pilot.py` 默认只做预检。仅在允许额外费用时加 `--live 新文件路径` 并在交互终端隐藏输入密钥。最多三次，遇到服务错误或校验失败即停。保留成功返回的案例，HTTP 错误或网络中断时文件可能不完整，不能按完整实验统计。

## 全量真实模型配对实验（尚未采集）

只有确定可以使用模型额度时才执行。实验专用客户端固定请求 DeepSeek 官方接口，仅传合成案例的分组代码、名称和数量。通过环境变量 DEEPSEEK_API_KEY 提供密钥，AI_MODEL 默认为 deepseek-chat。一次运行对 11 个有来源案例各请求一次，可能产生费用。测试使用独立模拟用量表，不计入应用内用户额度。不要提交密钥或含凭证的日志。

```powershell
mvn -f backend/pom.xml -pl mimo-app -am test "-Dtest=RetroEvaluationTest" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dretro.live=true"
$run = 'backend/mimo-app/target/retro-live.json'
python tools/retro_eval.py $run --report backend/mimo-app/target/comparison.md --sheet backend/mimo-app/target/review.csv
```

核对测试成功及输出文件时间，记录运行日期、Git 提交、模型、提示词版本及指纹、温度和输出上限。将模型输出通过格式和来源校验的次数除以全部 11 次尝试，同时保留失败原因和耗时。降级案例不作为 AI 样本。仅在同一批通过校验的案例中比较规则和模型的覆盖率与人工评分，并报告实际配对数。校验通过仅说明格式与分组可匹配，问题语义仍需人工核查。

## 盲评方法

只把 review.csv 分给评分人，保留原始 JSON 用于核对。每例 A/B 顺序由案例名确定，评分人只见候选议题及快照分组。分组代号 REOPENED、BUG、NO_REVIEW、ACTIVE、ACCEPTED、TODO、DONE 分别代表重开、未完成缺陷、完成前无通过记录、进行中、完成前有通过记录、待办、期末已完成。单张卡可同时属于多组。

每位评分人独立评价整组议题，在最后两列填写 1 至 5 的整数。相关性为 1 表示明显偏题或假定未知事实，3 表示大致匹配但重复，5 表示围绕主要风险且不重复。可操作性为 1 表示没有可讨论的下一步，3 表示提出方向但缺少具体核对点，5 表示能够据此明确检查对象和后续行动。2 和 4 用于中间情况。评分前不向评分人提供方案来源。

```powershell
python tools/retro_eval.py $run --score backend/mimo-app/target/review.csv
```

工具拒绝缺项、重复、错配或越界评分。每个评分文件单独输出两组均值。请保留不同评分人的原始表和分歧说明。没有真人评分前不填均值，不将测试夹具作为真人样本。
