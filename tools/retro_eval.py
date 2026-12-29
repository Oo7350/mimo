"""Summarize the Java evaluation run. Only matched live responses enter blind review."""
import argparse
import csv
from hashlib import sha256
import json
from pathlib import Path
from statistics import mean

FIELDS = ["案例", "快照分组", "方案", "议题", "相关性", "可操作性"]


def review_rows(run):
    for case in run["cases"]:
        if run["mode"] != "LIVE" or case.get("result") != "AI":
            continue
        groups = "、".join(f"{k}={len(v)}" for k, v in case["expected"].items())
        arms = ["rules", "ai"]
        if sha256(case["name"].encode()).digest()[0] % 2:
            arms.reverse()
        for letter, arm in zip("AB", arms):
            text = " / ".join(t["label"] + " · " + t["question"] for t in case[arm])
            yield arm, [case["name"], groups, letter, text]


def score(run, path):
    key = {(row[0], row[2]): (arm, row) for arm, row in review_rows(run)}
    if not key:
        raise ValueError("缺少配对的真实模型输出")
    marks = {"rules": [], "ai": []}
    with path.open(encoding="utf-8-sig", newline="") as f:
        reader = csv.reader(f)
        if next(reader, None) != FIELDS:
            raise ValueError("评分表头不符")
        for row in reader:
            if len(row) != 6 or any(x not in ("1","2","3","4","5") for x in row[4:]):
                raise ValueError("每项评分须为 1 至 5 的整数")
            pair = key.pop((row[0], row[2]), None)
            if not pair or pair[1] != row[:4]:
                raise ValueError("案例重复、内容变化或实验批次不匹配")
            marks[pair[0]].append(tuple(map(int, row[4:])))
    if key:
        raise ValueError("缺少评分，不能计算配对均值")
    for arm, values in marks.items():
        print(f"{arm}  n={len(values)}  相关性 {mean(v[0] for v in values):.2f}  可操作性 {mean(v[1] for v in values):.2f}")


def summary(run):
    live = run["mode"] == "LIVE"
    cases = run["cases"]
    eligible = [c for c in cases if c["expected"]]
    valid = [c for c in eligible if c.get("result") == "AI"] if live else []
    total = sum(len(c["expected"]) for c in eligible)
    selected = 0
    lines = ["# Mimo 复盘评估记录", "",
             f"合成案例 {len(cases)} 个，其中 {len(eligible)} 个有来源。提示词 {run['prompt']}，指纹 {run['fingerprint']}，温度 {run['temperature']}，输出上限 {run['maxTokens']} tokens。", ""]
    if live:
        lines.append(f"模型 {run['model']}。通过输出和来源校验 {len(valid)}/{len(eligible)}，其余降级。仅通过校验的案例进入配对评分。")
        if valid:
            selected_ai = sum(len(c["ai"]) for c in valid)
            matched_rules = sum(len(c["rules"]) for c in valid)
            matched_groups = sum(len(c["expected"]) for c in valid)
            lines.append(f"配对案例中，模型覆盖 {selected_ai}/{matched_groups} 组，规则覆盖 {matched_rules}/{matched_groups} 组。")
            lines += ["", "|配对案例|规则覆盖卡片|模型覆盖卡片|响应耗时（毫秒）|", "|---|---:|---:|---:|"]
            for c in valid:
                def coverage(arm):
                    return len({i for t in c[arm] for i in t["issueIds"]})
                n = len(c["snapshot"])
                lines.append(f"|{c['name']}|{coverage('rules')}/{n}|{coverage('ai')}/{n}|{c['elapsedMs']}|")
            lines.append("")
        if all("usage" in c for c in eligible):
            totals = [sum(c["usage"][k] for c in eligible) for k in ("prompt_tokens", "completion_tokens", "total_tokens")]
            lines.append(f"接口报告输入 {totals[0]}、输出 {totals[1]}，共 {totals[2]} tokens。")
        lines.append(f"全部模型尝试的平均耗时 {mean(c['elapsedMs'] for c in eligible):.0f} 毫秒，含失败请求。")
    else:
        lines.append("本次仅运行离线规则基线。未请求外部模型，无法据此判断模型质量。")
    lines += ["", "|案例|卡片数|预期分组数|规则选中分组|模型结果|", "|---|---:|---:|---|---|"]
    for c in cases:
        topics = c["rules"]
        if any(t["issueIds"] != c["expected"].get(t["code"]) for t in topics):
            raise ValueError("规则来源不一致")
        selected += len(topics)
        names = "、".join(t["label"] for t in topics) or "无"
        result = c.get("result", "未调用")
        lines.append(f"|{c['name']}|{len(c['snapshot'])}|{len(c['expected'])}|{names}|{result}|")
    lines += ["", f"规则选中 {selected}/{total} 个分组（{selected/total:.1%}）。每例最多展示三组，覆盖率受此上限影响。各组会重叠，分组数不能当作任务数或准确率。"]
    lines += ["", "|分组|出现次数|规则展示次数|未展示次数|", "|---|---:|---:|---:|"]
    for code in sorted({k for c in eligible for k in c["expected"]}):
        count = sum(code in c["expected"] for c in eligible)
        shown = sum(any(t["code"] == code for t in c["rules"]) for c in eligible)
        lines.append(f"|{code}|{count}|{shown}|{count-shown}|")
    return "\n".join(lines)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    parser.add_argument("--sheet", type=Path)
    parser.add_argument("--score", type=Path)
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()
    data = json.loads(args.run.read_text(encoding="utf-8"))
    output = summary(data)
    if args.report:
        args.report.write_text(output + "\n", encoding="utf-8")
    else:
        print(output)
    if args.sheet:
        rows = list(review_rows(data))
        if not rows:
            parser.error("没有真实模型配对，未生成评分表")
        with args.sheet.open("x", encoding="utf-8-sig", newline="") as f:
            writer = csv.writer(f)
            writer.writerow(FIELDS)
            writer.writerows(row + ["", ""] for _, row in rows)
    if args.score:
        score(data, args.score)
