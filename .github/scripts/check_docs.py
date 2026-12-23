#!/usr/bin/env python3
"""检查文档里的链接、图片和更新清单。只用 Python 标准库。

    python3 .github/scripts/check_docs.py             站内链接、锚点、图片体积、update.json
    python3 .github/scripts/check_docs.py --external  另外检查外部链接，需要联网
"""
import json
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MAX_IMAGE = 5 * 1024 * 1024
LINK = re.compile(r'\]\(\s*<?((?:[^()\s<>]|\([^()\s]*\))+)>?[^)]*\)|(?:href|src)="([^"]+)"')
FENCE = re.compile(r"```.*?```|~~~.*?~~~", re.S)
LOCAL_PATH = re.compile(r"(?<![A-Za-z])[A-Za-z]:[\\/]{1,2}(?:Users|Python)|/home/[a-z]|/Users/[A-Za-z]")

errors: list[str] = []


def documents() -> list[Path]:
    files = [*ROOT.glob("*.md"), *(ROOT / "docs").rglob("*.md"), *(ROOT / ".github").rglob("*.md")]
    return sorted(files)


def anchors(path: Path) -> set[str]:
    """按 GitHub 的规则，把标题换成锚点。"""
    found: set[str] = set()
    text = FENCE.sub("", path.read_text(encoding="utf-8"))
    for title in re.findall(r"^#{1,6}\s+(.+?)\s*#*$", text, re.M):
        title = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", title)
        title = re.sub(r"<[^>]+>|[`*]", "", title)
        slug = re.sub(r"[^\w\- ]", "", title.strip().lower()).replace(" ", "-")
        name, n = slug, 0
        while name in found:
            n += 1
            name = f"{slug}-{n}"
        found.add(name)
    found.update(re.findall(r'\b(?:id|name)="([^"]+)"', text))
    return found


def check_documents() -> set[str]:
    external: set[str] = set()
    for doc in documents():
        name = doc.relative_to(ROOT)
        raw = doc.read_text(encoding="utf-8")
        if LOCAL_PATH.search(raw):
            errors.append(f"{name}: 出现了本机路径")
        text = re.sub(r"`[^`\n]*`", "", FENCE.sub("", raw))
        for match in LINK.finditer(text):
            url = match.group(1) or match.group(2)
            if url.startswith(("http://", "https://")):
                external.add(url)
                continue
            if url.startswith("mailto:"):
                continue
            target, _, anchor = urllib.parse.unquote(url).partition("#")
            path = (doc.parent / target).resolve() if target else doc
            if not path.is_relative_to(ROOT) or not path.exists():
                errors.append(f"{name}: 找不到 {url}")
            elif anchor and path.suffix == ".md" and anchor != "readme" and anchor not in anchors(path):
                errors.append(f"{name}: 没有这个标题 {url}")
        for tag in re.findall(r"<img\b[^>]*>", text):
            if not re.search(r'\balt="[^"]+"', tag):
                errors.append(f"{name}: 图片缺少替代文字 {tag[:80]}")
    return external


def check_images() -> None:
    for image in (ROOT / "docs" / "assets").rglob("*"):
        if image.is_file() and image.stat().st_size > MAX_IMAGE:
            errors.append(f"{image.relative_to(ROOT)}: 超过 5 MB，手机上加载会很慢")


def check_update_manifest() -> None:
    """已安装的版本靠 update.json 检查更新，格式不能变。"""
    try:
        release = json.loads((ROOT / "update.json").read_text(encoding="utf-8"))[0]
        asset = next(a for a in release["assets"] if re.fullmatch(r"MewDing-.+\.apk", a["name"]))
        ok = (
            re.search(r"versionCode[:：]\s*\d+", release["body"])
            and re.search(r"sha256[:：]\s*[0-9a-f]{64}\b", release["body"], re.I)
            and asset["size"] > 0
            and asset["browser_download_url"].endswith(f"/{release['tag_name']}/{asset['name']}")
            and not release["draft"]
        )
        if not ok:
            errors.append("update.json: 缺少 versionCode、sha256，或下载地址和标签对不上")
    except (OSError, ValueError, KeyError, IndexError, TypeError, StopIteration) as e:
        errors.append(f"update.json: 读不出来（{type(e).__name__}: {e}）")


def check_external(urls: set[str]) -> None:
    for url in sorted(urls):
        request = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (link check)"})
        try:
            urllib.request.urlopen(request, timeout=20).close()
        except urllib.error.HTTPError as e:
            # 只有明确不存在才算失效；403、429 多半是网站拦了自动访问
            if e.code in (404, 410):
                errors.append(f"外部链接失效（{e.code}）: {url}")
            else:
                print(f"跳过（{e.code}）: {url}")
        except (urllib.error.URLError, TimeoutError, OSError) as e:
            print(f"跳过（连不上）: {url}  {e}")


def main() -> int:
    external = check_documents()
    check_images()
    check_update_manifest()
    if "--external" in sys.argv[1:]:
        check_external(external)
    for error in errors:
        print(f"✗ {error}")
    print(f"检查了 {len(documents())} 个文档，{len(errors)} 个问题")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
