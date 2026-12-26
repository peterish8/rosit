"""Compare supplied matched measurements. Python 3.9+, standard library only."""
import argparse
import json
import math
import statistics
from pathlib import Path


def number(value):
    if type(value) not in (int, float) or not math.isfinite(value):
        raise ValueError("Measurements must be finite numbers")
    return value


def compare(data):
    if not isinstance(data, dict):
        raise ValueError("Expected a JSON object")
    for key in ("metric", "unit", "conditions", "guardrail"):
        if not isinstance(data.get(key), str) or not data[key].strip():
            raise ValueError(f"Missing or empty {key}")
    direction = data.get("direction")
    if direction not in ("lower", "higher"):
        raise ValueError("direction must be lower or higher")
    check = data.get("guardrail_result")
    if check not in ("passed", "failed", "unknown"):
        raise ValueError("guardrail_result must be passed, failed or unknown")
    pairs = data.get("pairs")
    if not isinstance(pairs, list) or not pairs:
        raise ValueError("Supply at least one [before, after] pair")
    before, after = [], []
    for pair in pairs:
        if not isinstance(pair, list) or len(pair) != 2:
            raise ValueError("Each pair must contain exactly two measurements")
        before.append(number(pair[0]))
        after.append(number(pair[1]))
    a = number(statistics.median(before))
    b = number(statistics.median(after))
    delta = number(b - a)
    gain = delta if direction == "higher" else -delta
    trend = "better" if gain > 0 else "worse" if gain < 0 else "unchanged"
    return {
        "metric": data["metric"], "unit": data["unit"],
        "conditions": data["conditions"], "direction": direction,
        "n_pairs": len(pairs), "before_median": a, "after_median": b,
        "delta_after_minus_before": delta,
        "median_change_percent": round(number(delta / a * 100), 3)
        if a > 0 and min(before + after) >= 0 else None,
        "before_range": [min(before), max(before)],
        "after_range": [min(after), max(after)],
        "pairs_improved": sum((y < x if direction == "lower" else y > x)
                              for x, y in zip(before, after)),
        "median_trend": trend, "guardrail": data["guardrail"],
        "reported_guardrail_result": check,
        "decision": {"failed": "reject", "unknown": "unverified",
                     "passed": "review" if gain > 0 else "no measured gain"}[check],
        "limit": "Descriptive only. Conditions and guardrails are supplied by the caller."
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("file", type=Path)
    args = parser.parse_args()
    try:
        result = compare(json.loads(args.file.read_text(encoding="utf-8-sig")))
        print(json.dumps(result, indent=2, allow_nan=False))
    except (ValueError, OSError, OverflowError) as exc:
        parser.error(str(exc))
