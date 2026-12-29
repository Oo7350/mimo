"""Budget-limited pilot. No network unless --live is specified."""
import argparse
import getpass
import http.client
import json
import re
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "backend/mimo-app/src/main/java/com/mimo"
PICKS = ("缺陷重开", "不同验收路径", "多组重叠")


def prepare():
    data = json.loads((ROOT / "experiments/retro/baseline.json").read_text(encoding="utf8"))
    registry = (JAVA / "ai/prompt/PromptRegistry.java").read_text(encoding="utf8")
    block = registry.split("REPORT_RETRO = new PromptTemplate(", 1)[1].split(");", 1)[0]
    code, version, *parts = re.findall(r'"([^"]+)"', block)
    if code + "@" + version != data["prompt"]:
        raise ValueError("提示词版本与基线不一致")
    source = (JAVA / "service/ReportRetroService.java").read_text(encoding="utf8")
    labels = dict(re.findall(r'^ +([A-Z_]+)\("([^"]+)"', source, re.M))
    cases = {c["name"]: c for c in data.pop("cases")}
    data.update(mode="LIVE", model="deepseek-flash", thinking="disabled", maxTokens=240, cases=[])
    return data, "".join(parts), labels, [cases[k] for k in PICKS]


def validate(raw, expected, labels):
    items = json.loads(raw)
    if not isinstance(items, list) or not 1 <= len(items) <= 3:
        raise ValueError()
    topics = {}
    for item in items:
        if not isinstance(item, dict) or set(item) != {"code", "question"}:
            raise ValueError()
        code = item["code"]
        q = item["question"]
        if not isinstance(code, str) or code not in expected or code in topics:
            raise ValueError()
        if not isinstance(q, str) or not re.fullmatch("[一-鿿，、；“”《》（） ]{4,59}？", q.strip()):
            raise ValueError()
        topics[code] = dict(code=code, label=labels[code], issueIds=expected[code], question=q.strip())
    return list(topics.values())


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--live", type=Path, help="新建结果文件，最多请求三次")
    path = parser.parse_args().live
    run, prompt, labels, cases = prepare()
    for c in cases:
        assert set(c["expected"]) <= labels.keys()
    print(" / ".join(PICKS), flush=True)
    if not path:
        return
    if not sys.stdin.isatty():
        raise SystemExit("需要交互终端")
    if path.exists():
        raise SystemExit("结果文件已存在")
    key = getpass.getpass("DeepSeek API key: ").strip()
    if not key:
        raise SystemExit("没有密钥")
    path.touch(exist_ok=False)
    for c in cases:
        stats = [dict(code=k, label=v, count=len(c["expected"][k]))
                 for k, v in labels.items() if k in c["expected"]]
        body = dict(model=run["model"], temperature=run["temperature"], max_tokens=run["maxTokens"],
                    thinking={"type": "disabled"}, messages=[dict(role="system", content=prompt),
                    dict(role="user", content=json.dumps(stats, ensure_ascii=False, separators=(",", ":")))])
        conn = http.client.HTTPSConnection("api.deepseek.com", timeout=45)
        start = time.monotonic()
        try:
            conn.request("POST", "/chat/completions", json.dumps(body).encode(),
                         {"Content-Type":"application/json", "Authorization":"Bearer " + key})
            response = conn.getresponse()
            if response.status != 200:
                print("HTTP", response.status, flush=True)
                break
            payload = json.loads(response.read())
            c["elapsedMs"] = round((time.monotonic()-start)*1000)
            c["usage"] = {k:v for k,v in payload.get("usage",{}).items() if type(v) is int}
            try:
                c["ai"] = validate(payload["choices"][0]["message"]["content"], c["expected"], labels)
                c["result"] = "AI"
            except (KeyError, IndexError, TypeError, ValueError):
                c.update(result="RULES", reason="未通过来源或格式校验")
            run["cases"].append(c)
            path.write_text(json.dumps(run, ensure_ascii=False, indent=2) + "\n", encoding="utf8")
            print(c["name"], c["result"], c["usage"], flush=True)
            if c["result"] != "AI":
                break
        except (OSError, http.client.HTTPException, ValueError) as error:
            print(type(error).__name__)
            break
        finally:
            conn.close()
    if not run["cases"]:
        path.unlink()
    if len(run["cases"]) < len(cases):
        raise SystemExit(1)


if __name__ == "__main__":
    main()
