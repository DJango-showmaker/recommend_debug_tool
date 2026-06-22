#!/usr/bin/env python3
"""Static documentation coverage checks for recall-basic-engine."""

from __future__ import annotations

import re
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "src/main/java"
DOCS = ROOT / "docs"


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8", errors="ignore")


def parse_java_classes() -> dict[str, dict[str, object]]:
    classes: dict[str, dict[str, object]] = {}
    for path in SRC.rglob("*.java"):
        text = read(path)
        package_match = re.search(r"^\s*package\s+([\w.]+)\s*;", text, re.M)
        package = package_match.group(1) if package_match else ""
        imports = re.findall(r"^\s*import\s+(?:static\s+)?([\w.]+(?:\.\*)?)\s*;", text, re.M)
        class_match = re.search(
            r"\b(?:public\s+)?(?:abstract\s+)?(?:final\s+)?class\s+(\w+)\s*(?:<[^>{}]*>)?\s*(?:extends\s+([\w.]+))?",
            text,
        )
        if not class_match:
            continue
        name = class_match.group(1)
        classes[name] = {
            "fqn": f"{package}.{name}" if package else name,
            "package": package,
            "imports": imports,
            "extends_raw": class_match.group(2),
            "path": path,
            "text": text,
        }
    return classes


def build_resolver(classes: dict[str, dict[str, object]]):
    fqn_to_simple = {info["fqn"]: simple for simple, info in classes.items()}
    package_classes: dict[str, set[str]] = {}
    for simple, info in classes.items():
        package_classes.setdefault(str(info["package"]), set()).add(simple)

    def resolve(name: str | None, info: dict[str, object]) -> str | None:
        if not name:
            return None
        if "." in name:
            return name
        imports = list(info["imports"])
        explicit = {imp.rsplit(".", 1)[-1]: imp for imp in imports if not imp.endswith(".*")}
        if name in explicit:
            return explicit[name]
        package = str(info["package"])
        same_package = f"{package}.{name}" if package else name
        if same_package in fqn_to_simple:
            return same_package
        for imp in imports:
            if not imp.endswith(".*"):
                continue
            wildcard_package = imp[:-2]
            if name in package_classes.get(wildcard_package, set()):
                return f"{wildcard_package}.{name}"
        if name in classes:
            return str(classes[name]["fqn"])
        return name

    return resolve


def flow_processor_descendants(classes: dict[str, dict[str, object]], resolve) -> set[str]:
    for info in classes.values():
        info["extends_fqn"] = resolve(info["extends_raw"], info)

    fqn_to_simple = {info["fqn"]: simple for simple, info in classes.items()}
    flow_fqn = "com.jd.gie.content.recall.basic.api.FlowProcessor"
    descendants: set[str] = set()
    changed = True
    while changed:
        changed = False
        for simple, info in classes.items():
            if simple in descendants:
                continue
            extends_fqn = info.get("extends_fqn")
            if extends_fqn == flow_fqn or (
                extends_fqn in fqn_to_simple and fqn_to_simple[extends_fqn] in descendants
            ):
                descendants.add(simple)
                changed = True
    return descendants


def scan_processor_references(classes: dict[str, dict[str, object]], names: set[str], resolve):
    refs: dict[tuple[str, str], set[str]] = {}
    for simple in sorted(names | {"FlowProcessor"}):
        info = classes[simple]
        text = re.sub(r"/\*.*?\*/", " ", str(info["text"]), flags=re.S)
        text = re.sub(r"//.*", " ", text)
        candidates: set[str] = set()
        for imp in info["imports"]:
            imported_simple = imp.rsplit(".", 1)[-1]
            if re.search(r"(Invoker|Utils|Util)", imported_simple):
                candidates.add(imported_simple)
        candidates.update(
            re.findall(r"\b[A-Z][A-Za-z0-9_]*(?:Invoker[A-Za-z0-9_]*|Utils|Util)\b", text)
        )
        for candidate in candidates:
            resolved = resolve(candidate, info)
            if resolved:
                refs.setdefault((candidate, resolved), set()).add(Path(info["path"]).name)
    return refs


def markdown_text(paths: list[Path]) -> str:
    return "\n".join(read(path) for path in paths)


def check_processor_docs(descendants: set[str]) -> list[str]:
    processor_docs = {path.stem for path in (DOCS / "processors").glob("*.md")}
    allowed_non_class_docs = {
        "README",
        "执行框架总览",
        "图配置约定",
        "召回阶段总览",
        "按阶段索引",
    }
    errors: list[str] = []
    missing = sorted(descendants - processor_docs)
    if missing:
        errors.append("Missing processor docs: " + ", ".join(missing))
    unexpected = sorted(processor_docs - descendants - allowed_non_class_docs)
    if unexpected:
        errors.append("Unexpected processor docs without FlowProcessor class: " + ", ".join(unexpected))
    return errors


def check_invoker_and_utils(refs: dict[tuple[str, str], set[str]]) -> list[str]:
    invoker_docs = markdown_text(list((DOCS / "invokers").glob("*.md")))
    invoker_readme = read(DOCS / "invokers/README.md")
    utils_docs = markdown_text(list((DOCS / "utils").glob("*.md")))
    utils_coverage = read(DOCS / "utils/Utils覆盖清单.md")

    internal_invokers = sorted(
        name for name, fqn in refs if "Invoker" in name and fqn.startswith("com.jd.gie.content.recall.basic.")
    )
    external_invokers = sorted(
        name for name, fqn in refs if "Invoker" in name and not fqn.startswith("com.jd.gie.content.recall.basic.")
    )
    internal_utils = sorted(
        name
        for name, fqn in refs
        if re.search(r"(Utils|Util)$", name) and fqn.startswith("com.jd.gie.content.recall.basic.")
    )
    external_utils = sorted(
        name
        for name, fqn in refs
        if re.search(r"(Utils|Util)$", name) and not fqn.startswith("com.jd.gie.content.recall.basic.")
    )

    errors: list[str] = []
    errors.extend(f"Internal invoker not documented: {name}" for name in internal_invokers if name not in invoker_docs)
    errors.extend(f"External invoker boundary missing: {name}" for name in external_invokers if name not in invoker_readme)
    errors.extend(f"Internal util not documented: {name}" for name in internal_utils if name not in utils_docs)
    errors.extend(f"External util boundary missing: {name}" for name in external_utils if name not in utils_coverage)

    print(
        "Coverage counts:",
        f"internal_invokers={len(set(internal_invokers))}",
        f"external_invokers={len(set(external_invokers))}",
        f"internal_utils={len(set(internal_utils))}",
        f"external_utils={len(set(external_utils))}",
    )
    return errors


def check_markdown_links() -> list[str]:
    errors: list[str] = []
    for path in DOCS.rglob("*.md"):
        text = read(path)
        for match in re.finditer(r"\[[^\]]+\]\(([^)]+)\)", text):
            href = match.group(1).split("#", 1)[0]
            if not href or re.match(r"^[a-z]+:", href) or href.startswith("/"):
                continue
            target = (path.parent / href).resolve()
            if not target.exists():
                errors.append(f"Broken markdown link in {path.relative_to(ROOT)}: {href}")
    return errors


def main() -> int:
    classes = parse_java_classes()
    resolve = build_resolver(classes)
    descendants = flow_processor_descendants(classes, resolve)
    refs = scan_processor_references(classes, descendants, resolve)

    errors: list[str] = []
    errors.extend(check_processor_docs(descendants))
    errors.extend(check_invoker_and_utils(refs))
    errors.extend(check_markdown_links())

    print(f"FlowProcessor descendants: {len(descendants)}")
    if errors:
        print("Docs coverage check failed:")
        for error in errors:
            print(f"- {error}")
        return 1
    print("Docs coverage check passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
