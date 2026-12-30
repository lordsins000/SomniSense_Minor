"""Centralized project-root-relative path resolution for SOMNISENSE ADVANCED.

Resolves all project-owned data, runtime bundle, research artifact, and storage
roots relative to the repository root (or explicit environment overrides), with
zero silent fallbacks to external drives.
"""

from __future__ import annotations

import os
import re
from pathlib import Path

_DEFAULT_PROJECT_ROOT = Path(__file__).resolve().parents[2]
_UNC_PREFIX_RE = re.compile(r"^(?:\\\\|//)")
_FORBIDDEN_DRIVE_RE = re.compile(r"^[Ff]:")
_DRIVE_PREFIX_RE = re.compile(r"^[A-Za-z]:")


def _reject_unsafe_path_string(raw: str, *, label: str) -> None:
    if not raw or not raw.strip():
        raise ValueError(f"{label} must not be blank.")
    cleaned = raw.strip()
    if _UNC_PREFIX_RE.match(cleaned):
        raise ValueError(f"{label} must not be a UNC or network path: {cleaned!r}")
    if _FORBIDDEN_DRIVE_RE.match(cleaned):
        raise ValueError(f"{label} must never target the forbidden F: drive: {cleaned!r}")
    if ".." in Path(cleaned).parts:
        raise ValueError(f"{label} must not contain path traversal segments ('..'): {cleaned!r}")


def get_project_root() -> Path:
    """Return canonical project root from ``SOMNISENSE_PROJECT_ROOT`` or package location."""
    override = os.environ.get("SOMNISENSE_PROJECT_ROOT")
    if override is not None and override.strip():
        _reject_unsafe_path_string(override, label="SOMNISENSE_PROJECT_ROOT")
        return Path(os.path.expanduser(override.strip())).resolve()
    return _DEFAULT_PROJECT_ROOT


def _resolve_root(env_var: str, default_rel: str) -> Path:
    raw = os.environ.get(env_var)
    project_root = get_project_root()
    if raw is not None and raw.strip():
        _reject_unsafe_path_string(raw, label=env_var)
        candidate = Path(os.path.expanduser(raw.strip()))
        return candidate.resolve() if candidate.is_absolute() else (project_root / candidate).resolve()
    return (project_root / default_rel).resolve()


def get_datasets_root() -> Path:
    """Return local datasets directory (default: ``<project_root>/data/datasets``)."""
    return _resolve_root("SOMNISENSE_DATASETS_ROOT", "data/datasets")


def get_runtime_bundles_root() -> Path:
    """Return runtime bundles directory (default: ``<project_root>/data/runtime_bundles``)."""
    return _resolve_root("SOMNISENSE_RUNTIME_BUNDLES_ROOT", "data/runtime_bundles")


def get_storage_root() -> Path:
    """Return application storage directory (default: ``<project_root>/data/local_runtime/app_storage``)."""
    return _resolve_root("SOMNISENSE_STORAGE_ROOT", "data/local_runtime/app_storage")


def get_research_artifacts_root() -> Path:
    """Return research artifacts directory (default: ``<project_root>/data/research_artifacts``)."""
    return _resolve_root("SOMNISENSE_RESEARCH_ARTIFACTS_ROOT", "data/research_artifacts")


def resolve_dataset_path(relative_or_name: str, *, must_exist: bool = False) -> Path:
    """Resolve a path strictly inside ``get_datasets_root()`` with clear missing-data errors."""
    _reject_unsafe_path_string(relative_or_name, label="dataset_path")
    if _DRIVE_PREFIX_RE.match(relative_or_name.strip()):
        raise ValueError(f"dataset_path must be relative to SOMNISENSE_DATASETS_ROOT: {relative_or_name!r}")
    base = get_datasets_root()
    target = (base / relative_or_name).resolve()
    try:
        target.relative_to(base)
    except ValueError as exc:
        raise ValueError(f"Dataset path escapes SOMNISENSE_DATASETS_ROOT ({base}): {relative_or_name!r}") from exc
    if must_exist and not target.exists():
        raise FileNotFoundError(
            f"Required dataset artifact not found at {target}. "
            f"Provision it under SOMNISENSE_DATASETS_ROOT ({base}); external drive fallbacks are disabled."
        )
    return target


def describe_configured_roots() -> dict[str, str]:
    """Return resolved root mapping for diagnostics and verification."""
    return {
        "project_root": str(get_project_root()),
        "datasets_root": str(get_datasets_root()),
        "runtime_bundles_root": str(get_runtime_bundles_root()),
        "storage_root": str(get_storage_root()),
        "research_artifacts_root": str(get_research_artifacts_root()),
    }
