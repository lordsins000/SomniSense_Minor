"""M2 regression tests: BLK-01 mapping propagation, BLK-02 parity, BLK-03 400-not-500, and frozen P6B manifest."""

from __future__ import annotations

import json
import math
from pathlib import Path

import numpy as np
import pytest
from fastapi.testclient import TestClient

from somnisense_inference.config import ServiceSettings
from somnisense_inference.main import create_app
from somnisense_inference.quality_audit import MAX_CSV_COLUMNS, MAX_CSV_LINE_CHARS, read_spo2_csv_series
from somnisense_inference.security import InternalSecurityError


REPO_ROOT = Path(__file__).resolve().parents[2]
P6B_MANIFEST = REPO_ROOT / "data" / "runtime_bundles" / "P6B_Hardened6B_DualPath_PlattCal_v1" / "bundle_manifest.json"
TOKEN = "m2-test-internal-token-0123456789abcdef"


def test_blk01_mapped_non_positional_spo2_columns(tmp_path: Path) -> None:
    csv_path = tmp_path / "mapped.csv"
    csv_path.write_text(
        "extra_num,sat_pct,aux_num,elapsed_s\n"
        "1.0,96.5,2.0,0.0\n"
        "1.5,95.0,2.5,1.0\n"
        "2.0,NaN,3.0,2.0\n"
        "2.5,97.2,3.5,3.0\n",
        encoding="utf-8",
    )
    t_arr, s_arr, valid = read_spo2_csv_series(
        csv_path,
        max_bytes=1024 * 1024,
        timestamp_column="elapsed_s",
        measurement_column="sat_pct",
    )
    np.testing.assert_allclose(t_arr, [0.0, 1.0, 2.0, 3.0])
    assert math.isclose(float(s_arr[0]), 96.5, abs_tol=1e-4)
    assert math.isnan(float(s_arr[2]))
    assert list(valid) == [True, True, False, True]


def test_blk01_missing_or_duplicate_mapped_columns_fail_400(tmp_path: Path) -> None:
    csv_path = tmp_path / "bad_map.csv"
    csv_path.write_text("elapsed_s,sat_pct\n0,95\n1,96\n", encoding="utf-8")

    with pytest.raises(InternalSecurityError) as exc1:
        read_spo2_csv_series(csv_path, max_bytes=1024, timestamp_column="missing_ts", measurement_column="sat_pct")
    assert exc1.value.status_code == 400
    assert exc1.value.error_code == "INVALID_CSV_FORMAT"

    with pytest.raises(InternalSecurityError) as exc2:
        read_spo2_csv_series(csv_path, max_bytes=1024, timestamp_column="elapsed_s", measurement_column="elapsed_s")
    assert exc2.value.status_code == 400


def test_blk02_line_length_column_limit_and_underscore_rejection(tmp_path: Path) -> None:
    long_line = tmp_path / "long.csv"
    long_line.write_text("t_rel_s,spo2_pct\n0," + ("9" * (MAX_CSV_LINE_CHARS + 50)) + "\n", encoding="utf-8")
    with pytest.raises(InternalSecurityError) as exc_len:
        read_spo2_csv_series(long_line, max_bytes=2 * 1024 * 1024)
    assert exc_len.value.status_code == 400

    too_many = tmp_path / "wide.csv"
    header = ",".join(f"c{i}" for i in range(MAX_CSV_COLUMNS + 1))
    row = ",".join("1" for _ in range(MAX_CSV_COLUMNS + 1))
    too_many.write_text(f"{header}\n{row}\n", encoding="utf-8")
    with pytest.raises(InternalSecurityError) as exc_wide:
        read_spo2_csv_series(too_many, max_bytes=2 * 1024 * 1024)
    assert exc_wide.value.status_code == 400

    underscore = tmp_path / "underscore.csv"
    underscore.write_text("t_rel_s,spo2_pct\n1_0,95\n", encoding="utf-8")
    with pytest.raises(InternalSecurityError) as exc_num:
        read_spo2_csv_series(underscore, max_bytes=1024)
    assert exc_num.value.status_code == 400

    # Header exceeding MAX_CSV_LINE_CHARS ending with newline must be rejected (W-4)
    long_header = tmp_path / "long_header.csv"
    long_header.write_text("t," + ("h" * MAX_CSV_LINE_CHARS) + "\n0,95\n", encoding="utf-8")
    with pytest.raises(InternalSecurityError) as exc_hdr:
        read_spo2_csv_series(long_header, max_bytes=2 * 1024 * 1024)
    assert exc_hdr.value.status_code == 400

    # Exact MAX_CSV_LINE_CHARS (65,536) data row with trailing zeros must pass (W-4 off-by-one)
    exact_row = tmp_path / "exact_65536.csv"
    exact_row.write_text("t_rel_s,spo2_pct\n0,96." + ("0" * (MAX_CSV_LINE_CHARS - 5)) + "\n", encoding="utf-8")
    t_ex, s_ex, _ = read_spo2_csv_series(exact_row, max_bytes=2 * 1024 * 1024)
    assert len(t_ex) == 1 and math.isclose(float(s_ex[0]), 96.0, abs_tol=1e-4)

    # Quoted comma header and bare CR line endings handled cleanly
    quoted = tmp_path / "quoted_cr.csv"
    quoted.write_bytes(b'"a,b",sat_pct,elapsed_s\r1,96,0\r2,95,1\r')
    t_q, s_q, _ = read_spo2_csv_series(
        quoted, max_bytes=1024, timestamp_column="elapsed_s", measurement_column="sat_pct"
    )
    np.testing.assert_allclose(t_q, [0.0, 1.0])
    np.testing.assert_allclose(s_q, [96.0, 95.0])


def test_blk01_and_blk03_quality_audit_api_accepts_mapped_columns_and_rejects_bad_auth(tmp_path: Path) -> None:
    storage_root = tmp_path / "storage"
    storage_root.mkdir()
    csv_rel = "sessions/00000000-0000-4000-8000-000000000001/spo2_mapped.csv"
    csv_full = storage_root / csv_rel
    csv_full.parent.mkdir(parents=True)
    csv_bytes = (
        "aux,sat_pct,elapsed_s\n"
        "0,96,0\n"
        "0,95,1\n"
        "0,94,2\n"
        "0,95,3\n"
    ).encode("utf-8")
    csv_full.write_bytes(csv_bytes)
    import hashlib
    sha = hashlib.sha256(csv_bytes).hexdigest()

    settings = ServiceSettings(
        storage_root=storage_root,
        runtime_bundles_root=REPO_ROOT / "data" / "runtime_bundles",
        internal_service_token=TOKEN,
        runtime_inference_enabled=False,
    )
    client = TestClient(create_app(settings_override=settings))

    # Missing/wrong token fails closed with 401/403
    unauth = client.post("/internal/v1/quality-audit", json={"session_id": "00000000-0000-4000-8000-000000000001"})
    assert unauth.status_code in (401, 403)

    ok = client.post(
        "/internal/v1/quality-audit",
        headers={"X-Internal-Service-Token": TOKEN},
        json={
            "session_id": "00000000-0000-4000-8000-000000000001",
            "spo2_uri": csv_rel,
            "spo2_expected_sha256": sha,
            "spo2_timestamp_column": "elapsed_s",
            "spo2_measurement_column": "sat_pct",
            "spo2_timezone_override": "UTC",
            "qc_rule_profile": "R6_Composite_Hardened6B",
        },
    )
    assert ok.status_code == 200, ok.text
    body = ok.json()
    assert body["spo2_present"] is True
    assert body["n_seconds_spo2"] == 4
    assert body["valid_spo2_pct"] == 100.0

    # Wrong mapped column returns structured 400 (never HTTP 500)
    bad = client.post(
        "/internal/v1/quality-audit",
        headers={"X-Internal-Service-Token": TOKEN},
        json={
            "session_id": "00000000-0000-4000-8000-000000000001",
            "spo2_uri": csv_rel,
            "spo2_expected_sha256": sha,
            "spo2_timestamp_column": "nonexistent",
            "spo2_measurement_column": "sat_pct",
        },
    )
    assert bad.status_code == 400
    assert bad.json()["error_code"] == "INVALID_CSV_FORMAT"


def test_frozen_p6b_manifest_preserves_unseen_runtime_flag() -> None:
    if not P6B_MANIFEST.exists():
        pytest.skip("Staged P6B bundle not present")
    manifest = json.loads(P6B_MANIFEST.read_text(encoding="utf-8"))
    regimes = manifest["operating_regimes"]
    assert set(regimes.keys()) == {"MAXF1", "FA_LE_10", "FA_LE_5", "FA_LE_5_CONSERVATIVE"}
    for name, cfg in regimes.items():
        assert cfg.get("validated_for_unseen_runtime") is False, f"{name} must remain validated_for_unseen_runtime=False"
