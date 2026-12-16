#!/usr/bin/env python3
"""Static release audit for IOS27ControlCenter; does not replace Gradle/aapt2/device tests."""

from __future__ import annotations

import re
import subprocess
import sys
import tomllib
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE_ZIP = Path("/mnt/data/IOS27ControlCenter_export.zip")
ERRORS: list[str] = []
CHECKS: list[str] = []


def fail(message: str) -> None:
    ERRORS.append(message)


def passed(message: str) -> None:
    CHECKS.append(message)


def project_sources() -> list[Path]:
    suffixes = {".kt", ".xml", ".kts", ".md", ".sh", ".yml", ".yaml", ".java", ".py"}
    return [
        path for path in ROOT.rglob("*")
        if path.is_file()
        and path.suffix.lower() in suffixes
        and not any(part in {"build", ".gradle", ".git", "__pycache__"} for part in path.parts)
    ]


def check_for_incomplete_text() -> None:
    offenders: list[str] = []
    marker_a = "TO" + "DO"
    marker_b = "FIX" + "ME"
    conflict_start = "<" * 7
    conflict_separator = "=" * 7
    conflict_end = ">" * 7
    unsupported_stub = "Not" + "ImplementedError"
    incomplete = re.compile(
        r"\\b(?:" + re.escape(marker_a) + "|" + re.escape(marker_b) +
        r")\\b|" + re.escape(conflict_start) + "|" + re.escape(conflict_separator) +
        r"\\s*$|" + re.escape(conflict_end) + "|" + re.escape(unsupported_stub),
        re.IGNORECASE | re.MULTILINE,
    )
    empty_function = re.compile(
        r"\b(?:override\s+)?fun\s+[A-Za-z_]\w*\s*\([^{}]*\)"
        r"(?:\s*:\s*[^{}=\n][^{}]*)?\s*\{\s*\}",
        re.MULTILINE,
    )
    for path in project_sources():
        text = path.read_text(encoding="utf-8", errors="replace")
        if incomplete.search(text):
            offenders.append(f"{path.relative_to(ROOT)} contains an unfinished marker")
        if path.suffix == ".kt" and empty_function.search(text):
            offenders.append(f"{path.relative_to(ROOT)} contains an empty function")
    if offenders:
        for offender in offenders:
            fail(offender)
    else:
        passed("No unfinished/conflict markers or empty Kotlin functions")


def check_xml() -> None:
    xml_files = list(ROOT.rglob("*.xml"))
    for path in xml_files:
        if any(part in {"build", ".gradle", ".git"} for part in path.parts):
            continue
        try:
            ET.parse(path)
        except ET.ParseError as error:
            fail(f"Malformed XML {path.relative_to(ROOT)}: {error}")
    if not any("Malformed XML" in item for item in ERRORS):
        passed(f"All {len(xml_files)} project XML files are well-formed")


def resources_for(module: str) -> dict[str, set[str]]:
    resource_root = ROOT / module / "src" / "main" / "res"
    found: dict[str, set[str]] = {}
    if not resource_root.exists():
        return found
    for path in resource_root.rglob("*"):
        if not path.is_file():
            continue
        folder = path.parent.name.split("-", 1)[0]
        if folder == "values":
            try:
                document = ET.parse(path).getroot()
            except ET.ParseError:
                continue
            for child in document:
                name = child.attrib.get("name")
                if name:
                    found.setdefault(child.tag, set()).add(name)
        else:
            found.setdefault(folder, set()).add(path.stem)
    return found


def check_resource_references() -> None:
    reference = re.compile(
        r"(?<![\w:])@(string|drawable|mipmap|style|color|xml|layout|dimen|bool|integer|array|font)/([A-Za-z0-9_.]+)"
    )
    errors_before = len(ERRORS)
    for module in ("app", "module"):
        available = resources_for(module)
        source_root = ROOT / module / "src" / "main"
        for path in source_root.rglob("*.xml"):
            text = path.read_text(encoding="utf-8", errors="replace")
            for resource_type, name in reference.findall(text):
                if name not in available.get(resource_type, set()):
                    fail(
                        f"{path.relative_to(ROOT)} references missing "
                        f"@{resource_type}/{name}"
                    )
    if len(ERRORS) == errors_before:
        passed("All @string/@drawable/@mipmap/@style and related app/module resource references exist")


def source_class_index() -> set[str]:
    classes: set[str] = set()
    declaration = re.compile(r"\b(?:class|object|interface|enum\s+class)\s+([A-Za-z_]\w*)")
    for path in (ROOT / "app" / "src" / "main").rglob("*.kt"):
        source = path.read_text(encoding="utf-8", errors="replace")
        package_match = re.search(r"^\s*package\s+([\w.]+)", source, re.MULTILINE)
        if not package_match:
            continue
        package = package_match.group(1)
        for name in declaration.findall(source):
            classes.add(f"{package}.{name}")
    for path in (ROOT / "module" / "src" / "main").rglob("*.kt"):
        source = path.read_text(encoding="utf-8", errors="replace")
        package_match = re.search(r"^\s*package\s+([\w.]+)", source, re.MULTILINE)
        if not package_match:
            continue
        package = package_match.group(1)
        for name in declaration.findall(source):
            classes.add(f"{package}.{name}")
    return classes


def check_manifests_and_xposed() -> None:
    classes = source_class_index()
    app_manifest = ROOT / "app/src/main/AndroidManifest.xml"
    module_manifest = ROOT / "module/src/main/AndroidManifest.xml"
    app_namespace = "io.github.ios27cc.app"
    if app_manifest.exists():
        document = ET.parse(app_manifest).getroot()
        app_node = document.find("application")
        if app_node is not None:
            for node in [app_node, *list(app_node)]:
                class_name = node.attrib.get("{http://schemas.android.com/apk/res/android}name")
                if not class_name:
                    continue
                fqcn = app_namespace + class_name if class_name.startswith(".") else class_name
                if fqcn not in classes:
                    fail(f"Manifest class {fqcn} has no matching source declaration")
    if module_manifest.exists():
        ET.parse(module_manifest)
    init_file = ROOT / "module/src/main/resources/META-INF/xposed/java_init.list"
    if init_file.exists():
        for class_name in [line.strip() for line in init_file.read_text().splitlines() if line.strip()]:
            if class_name not in classes:
                fail(f"Xposed java_init entry {class_name} has no matching source declaration")
    else:
        fail("module/src/main/resources/META-INF/xposed/java_init.list is missing")

    scope_file = ROOT / "module/src/main/resources/META-INF/xposed/scope.list"
    scope = [line.strip() for line in scope_file.read_text().splitlines() if line.strip()] if scope_file.exists() else []
    if scope != ["com.android.systemui"]:
        fail(f"Xposed scope must contain only com.android.systemui; got {scope}")
    for rel in (
        "module/src/main/resources/META-INF/xposed/module.prop",
        "app/src/main/resources/META-INF/xposed/module.prop",
    ):
        path = ROOT / rel
        if not path.exists():
            fail(f"Missing Xposed metadata: {rel}")
            continue
        props = dict(
            line.split("=", 1)
            for line in path.read_text().splitlines()
            if line.strip() and "=" in line
        )
        if props.get("minApiVersion") != "102" or props.get("targetApiVersion") != "102":
            fail(f"{rel} does not declare libxposed API 102")
        if props.get("staticScope") != "true":
            fail(f"{rel} does not enable static scope")

    if not any("Manifest class" in item or "Xposed java_init" in item or "Xposed scope" in item for item in ERRORS):
        passed("Manifest names, API 102 metadata, java_init class, and SystemUI-only scope are consistent")


def check_core_unchanged() -> None:
    if not SOURCE_ZIP.exists():
        fail(f"Original source ZIP unavailable at {SOURCE_ZIP}")
        return
    with zipfile.ZipFile(SOURCE_ZIP) as archive:
        original = {
            name.removeprefix("_export/"): archive.read(name)
            for name in archive.namelist()
            if name.startswith("_export/core/") and not name.endswith("/")
        }
    changed: list[str] = []
    for relative, content in original.items():
        path = ROOT / relative
        if not path.exists() or path.read_bytes() != content:
            changed.append(relative)
    extra = [
        path.relative_to(ROOT).as_posix()
        for path in (ROOT / "core").rglob("*")
        if path.is_file()
        and f"_export/{path.relative_to(ROOT).as_posix()}" not in archive.namelist()
    ]
    if changed or extra:
        for item in changed:
            fail(f":core source differs from uploaded archive: {item}")
        for item in extra:
            fail(f"Unexpected new :core file: {item}")
    else:
        passed(f":core is byte-for-byte unchanged ({len(original)} files)")


def check_build_files() -> None:
    toml_files = list(ROOT.rglob("*.toml"))
    for path in toml_files:
        try:
            with path.open("rb") as stream:
                tomllib.load(stream)
        except Exception as error:
            fail(f"Invalid TOML {path.relative_to(ROOT)}: {error}")
    if not any("Invalid TOML" in item for item in ERRORS):
        passed(f"All {len(toml_files)} TOML version catalogs parse successfully")

    script = ROOT / "scripts/build_in_codespace.sh"
    result = subprocess.run(["bash", "-n", str(script)], capture_output=True, text=True)
    if result.returncode:
        fail(f"Shell syntax error in build script: {result.stderr.strip()}")
    else:
        passed("Codespaces build script passes bash -n")

    for rel in ("gradlew", "scripts/build_in_codespace.sh"):
        path = ROOT / rel
        if not path.exists():
            fail(f"Required executable missing: {rel}")
        elif not (path.stat().st_mode & 0o111):
            fail(f"Required executable bit is not set: {rel}")
    if not any("Required executable" in item for item in ERRORS):
        passed("gradlew and scripts/build_in_codespace.sh are executable")


def main() -> int:
    check_for_incomplete_text()
    check_xml()
    check_resource_references()
    check_manifests_and_xposed()
    check_core_unchanged()
    check_build_files()

    for result in CHECKS:
        print(f"[PASS] {result}")
    for result in ERRORS:
        print(f"[FAIL] {result}")
    print(f"\nSummary: {len(CHECKS)} passed, {len(ERRORS)} failed")
    return 1 if ERRORS else 0


if __name__ == "__main__":
    raise SystemExit(main())
