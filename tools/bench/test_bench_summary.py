#!/usr/bin/env python3
"""Tests für bench_summary.py:  python3 -m unittest tools/test_bench_summary.py  (oder python3 tools/test_bench_summary.py)"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bench_summary as b  # noqa: E402


def report(**kw):
    base = {"scenario": "dmx_1u_44hz", "sent": 100, "received": 100, "unique": 100, "duplicates": 0, "reordered": 0, "lost": 0,
            "negative_latency": 0, "framing_errors": 0, "bad_probes": 0, "duration_s": 2.0, "jitter_us": 10.0,
            "latency_us": {"count": 100, "min": 20.0, "max": 300.0, "mean": 60.0, "stddev": 10.0, "p50": 50.0, "p90": 80.0, "p99": 200.0, "p999": 280.0},
            "tx": {"sent": 100, "skipped_ticks": 0, "nodelay": True}}
    base.update(kw)
    return base


class EvaluateTest(unittest.TestCase):
    def test_a_good_measurement_is_ok(self):
        self.assertEqual(b.evaluate(report())[0], b.OK)

    def test_p99_over_the_limit_fails(self):
        r = report(latency_us={**report()["latency_us"], "p99": 600.0})
        status, why = b.evaluate(r)
        self.assertEqual(status, b.FAIL)
        self.assertTrue(any("p99" in w for w in why))

    def test_only_max_over_the_limit_warns(self):
        r = report(latency_us={**report()["latency_us"], "max": 6000.0})
        self.assertEqual(b.evaluate(r)[0], b.WARN)

    def test_limits_are_inclusive(self):
        r = report(latency_us={**report()["latency_us"], "p99": 500.0, "max": 5000.0})
        self.assertEqual(b.evaluate(r)[0], b.OK)

    def test_any_anomaly_fails(self):
        for key in ("lost", "duplicates", "reordered", "framing_errors", "bad_probes"):
            status, why = b.evaluate(report(**{key: 1}))
            self.assertEqual(status, b.FAIL, key)
            self.assertTrue(any(key in w for w in why), key)

    def test_a_sender_that_skipped_ticks_is_invalid_not_failed(self):
        status, why = b.evaluate(report(tx={"sent": 100, "skipped_ticks": 3, "nodelay": True}))
        self.assertEqual(status, b.INVALID)
        self.assertTrue(any("übersprungen" in w for w in why))

    def test_negative_latencies_are_invalid(self):
        self.assertEqual(b.evaluate(report(negative_latency=2))[0], b.INVALID)

    def test_nothing_received_is_invalid(self):
        self.assertEqual(b.evaluate(report(received=0, unique=0, lost=100))[0], b.INVALID)

    def test_invalid_beats_fail(self):
        status, _ = b.evaluate(report(lost=5, tx={"sent": 100, "skipped_ticks": 1, "nodelay": True}))
        self.assertEqual(status, b.INVALID)

    def test_unknown_scenario_is_flagged_but_not_failed(self):
        self.assertEqual(b.evaluate(report(scenario="selbstgebaut"))[0], b.UNKNOWN)

    def test_unknown_scenario_with_an_anomaly_still_fails(self):
        self.assertEqual(b.evaluate(report(scenario="selbstgebaut", lost=1))[0], b.FAIL)

    def test_factor_loosens_the_limits(self):
        r = report(latency_us={**report()["latency_us"], "p99": 600.0})
        self.assertEqual(b.evaluate(r)[0], b.FAIL)
        self.assertEqual(b.evaluate(r, factor=2.0)[0], b.OK)

    def test_a_report_without_tx_info_is_evaluated_normally(self):
        r = report()
        del r["tx"]
        self.assertEqual(b.evaluate(r)[0], b.OK)

    def test_custom_thresholds(self):
        r = report()
        self.assertEqual(b.evaluate(r, thresholds={"dmx_1u_44hz": {"p99": 100, "max": 1000}})[0], b.FAIL)


class LoadAndFormatTest(unittest.TestCase):
    def test_load_skips_blank_and_comment_lines(self):
        text = '\n# kommentar\n{"scenario":"a"}\n\n{"scenario":"b"}\n'
        self.assertEqual([r["scenario"] for r in b.load_lines(text)], ["a", "b"])

    def test_load_names_the_broken_line(self):
        with self.assertRaises(ValueError) as cm:
            b.load_lines('{"scenario":"a"}\n{kaputt\n')
        self.assertIn("Zeile 2", str(cm.exception))

    def test_table_has_a_row_per_report_and_shows_nodelay(self):
        t = b.format_table([report(), report(scenario="events_1khz", tx={"sent": 1, "skipped_ticks": 0, "nodelay": False})])
        lines = t.splitlines()
        self.assertEqual(len(lines), 4)                       # Kopf, Trenner, 2 Zeilen
        self.assertIn("dmx_1u_44hz", lines[2])
        self.assertIn("| an |", lines[2])
        self.assertIn("| aus |", lines[3])
        self.assertIn(b.OK, lines[2])

    def test_table_shows_the_reason_for_a_failure(self):
        t = b.format_table([report(lost=2)])
        self.assertIn(b.FAIL, t)
        self.assertIn("lost = 2", t)

    def test_main_returns_1_when_something_failed(self):
        import json, tempfile
        with tempfile.NamedTemporaryFile("w", suffix=".jsonl", delete=False) as f:
            f.write(json.dumps(report()) + "\n" + json.dumps(report(lost=1)) + "\n")
        try:
            self.assertEqual(b.main([f.name]), 1)
        finally:
            os.unlink(f.name)

    def test_main_returns_0_when_all_is_ok(self):
        import json, tempfile
        with tempfile.NamedTemporaryFile("w", suffix=".jsonl", delete=False) as f:
            f.write(json.dumps(report()) + "\n")
        try:
            self.assertEqual(b.main([f.name]), 0)
        finally:
            os.unlink(f.name)


if __name__ == "__main__":
    unittest.main()
