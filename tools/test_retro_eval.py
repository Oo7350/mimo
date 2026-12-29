"""Synthetic fixtures for the assessment tool, never used in the experiment report."""
import csv
import io
import json
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from retro_eval import FIELDS, review_rows, score, summary


class EvaluationTest(unittest.TestCase):
    def setUp(self):
        self.data = json.loads((Path(__file__).resolve().parents[1] /
                               "experiments/retro/baseline.json").read_text(encoding="utf-8"))

    def test_baseline(self):
        self.assertIn("24/32", summary(self.data))
        self.assertEqual([], list(review_rows(self.data)))
        self.data["cases"][1]["rules"][0]["issueIds"] = [42]
        with self.assertRaises(ValueError):
            summary(self.data)

    def test_recorded_pilot(self):
        from retro_pilot import prepare, validate
        data = json.loads((Path(__file__).resolve().parents[1] /
                           "experiments/retro/pilot.json").read_text(encoding="utf-8"))
        _, _, labels, cases = prepare()
        self.assertEqual(len(data["cases"]), 3)
        self.assertEqual(len(list(review_rows(data))), 6)
        self.assertIn("756 tokens", summary(data))
        for case, base in zip(data["cases"], cases):
            for field in base:
                self.assertEqual(case[field], base[field])
            raw = json.dumps([dict(code=t["code"], question=t["question"]) for t in case["ai"]])
            self.assertEqual(validate(raw, base["expected"], labels), case["ai"])
        with self.assertRaises(ValueError):
            validate('[{"code":"UNKNOWN","question":"如何核对来源？"}]', {}, labels)

    def test_paired_only(self):
        self.data.update(mode="LIVE", model="test")
        for case in self.data["cases"][1:]:
            case.update(result="RULES", elapsedMs=5)
        case = self.data["cases"][1]
        case.update(result="AI", ai=case["rules"])
        self.assertIn("1/11", summary(self.data))
        rows = [row + ["3","4"] for _, row in review_rows(self.data)]
        self.assertEqual(len(rows), 2)
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder)/"scores.csv"
            def save(entries):
                with path.open("w", encoding="utf-8-sig", newline="") as f:
                    csv.writer(f).writerows([FIELDS, *entries])
            save(rows)
            out = io.StringIO()
            with redirect_stdout(out):
                score(self.data, path)
            self.assertIn("可操作性 4.00", out.getvalue())
            for invalid in (rows[:1], rows * 2, [rows[0][:-1]+["6"], rows[1]]):
                save(invalid)
                with self.assertRaises(ValueError):
                    score(self.data, path)


if __name__ == "__main__":
    unittest.main()
