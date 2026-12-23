#!/usr/bin/env python3
"""
Web Performance & Technical SEO Auditor
Lightweight, zero-dependency auditor for HTML files and live web pages.
Follows the agentskills.io standard for automated web auditing.
"""

import sys
import os
import re
import argparse
from html.parser import HTMLParser
from urllib.request import Request, urlopen
from urllib.error import URLError, HTTPError
from urllib.parse import urlparse

class SEOAuditParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.title = ""
        self.in_title = False
        self.meta_tags = []
        self.link_tags = []
        self.h1_tags = []
        self.h2_tags = []
        self.h3_tags = []
        self.images = []
        self.scripts = []
        self.a_tags = []
        self.time_tags = []
        self.in_heading = None
        self.heading_buffer = ""
        self.in_head = False
        self.current_a = None

    def handle_starttag(self, tag, attrs):
        attr_dict = dict(attrs)
        tag_lower = tag.lower()

        if tag_lower == 'head':
            self.in_head = True
        elif tag_lower == 'title':
            self.in_title = True
        elif tag_lower == 'meta':
            self.meta_tags.append(attr_dict)
        elif tag_lower == 'link':
            self.link_tags.append(attr_dict)
        elif tag_lower in ('h1', 'h2', 'h3'):
            self.in_heading = tag_lower
            self.heading_buffer = ""
        elif tag_lower == 'img':
            self.images.append(attr_dict)
        elif tag_lower == 'script':
            self.scripts.append({'in_head': self.in_head, **attr_dict})
        elif tag_lower == 'time':
            self.time_tags.append(attr_dict)
        elif tag_lower == 'a':
            self.current_a = {'attrs': attr_dict, 'text': ''}

    def handle_endtag(self, tag):
        tag_lower = tag.lower()
        if tag_lower == 'head':
            self.in_head = False
        elif tag_lower == 'title':
            self.in_title = False
        elif tag_lower in ('h1', 'h2', 'h3') and self.in_heading:
            text = self.heading_buffer.strip()
            if self.in_heading == 'h1':
                self.h1_tags.append(text)
            elif self.in_heading == 'h2':
                self.h2_tags.append(text)
            elif self.in_heading == 'h3':
                self.h3_tags.append(text)
            self.in_heading = None
            self.heading_buffer = ""
        elif tag_lower == 'a' and self.current_a:
            self.a_tags.append(self.current_a)
            self.current_a = None

    def handle_data(self, data):
        if self.in_title:
            self.title += data
        elif self.in_heading:
            self.heading_buffer += data
        elif self.current_a:
            self.current_a['text'] += data

def audit_html(html_content, source_name="Page"):
    parser = SEOAuditParser()
    try:
        parser.feed(html_content)
    except Exception as e:
        return {"error": f"Failed to parse HTML: {e}"}

    checks = []
    score = 100

    # 1. Title Tag
    title_text = parser.title.strip()
    if not title_text:
        checks.append(("FAIL", "Title Tag", "Missing <title> tag on page (-15 pts)"))
        score -= 15
    elif len(title_text) < 30:
        checks.append(("WARN", "Title Tag", f"Title is short ({len(title_text)} chars): '{title_text}' (-3 pts)"))
        score -= 3
    elif len(title_text) > 65:
        checks.append(("WARN", "Title Tag", f"Title exceeds 65 chars ({len(title_text)} chars), risk of SERP truncation (-3 pts)"))
        score -= 3
    else:
        checks.append(("PASS", "Title Tag", f"Optimal length ({len(title_text)} chars): '{title_text}'"))

    # 2. Meta Description
    meta_desc = ""
    for meta in parser.meta_tags:
        if meta.get("name", "").lower() == "description":
            meta_desc = meta.get("content", "").strip()
            break

    if not meta_desc:
        checks.append(("FAIL", "Meta Description", "Missing meta description (-10 pts)"))
        score -= 10
    elif len(meta_desc) < 70:
        checks.append(("WARN", "Meta Description", f"Meta description is short ({len(meta_desc)} chars) (-3 pts)"))
        score -= 3
    elif len(meta_desc) > 165:
        checks.append(("WARN", "Meta Description", f"Meta description exceeds 165 chars ({len(meta_desc)} chars) (-3 pts)"))
        score -= 3
    else:
        checks.append(("PASS", "Meta Description", f"Optimal length ({len(meta_desc)} chars)"))

    # 3. Robots Meta Tag (Accidental noindex)
    robots_content = ""
    for meta in parser.meta_tags:
        if meta.get("name", "").lower() == "robots":
            robots_content = meta.get("content", "").lower()
            break
    if "noindex" in robots_content:
        checks.append(("FAIL", "Robots Tag", f"CRITICAL: Found 'noindex' in meta robots tag! Page cannot rank (-25 pts)"))
        score -= 25
    else:
        checks.append(("PASS", "Robots Tag", "No unwanted 'noindex' directive detected"))

    # 4. Canonical Tag
    canonical_url = ""
    for link in parser.link_tags:
        if link.get("rel", "").lower() == "canonical":
            canonical_url = link.get("href", "").strip()
            break
    if not canonical_url:
        checks.append(("WARN", "Canonical Tag", "Missing self-referential canonical tag (-5 pts)"))
        score -= 5
    else:
        checks.append(("PASS", "Canonical Tag", f"Canonical URL specified: {canonical_url}"))

    # 5. Heading 1 (H1) Count & Hierarchy
    h1_count = len(parser.h1_tags)
    if h1_count == 0:
        checks.append(("FAIL", "Heading Hierarchy", "Missing <h1> tag. Every page needs exactly 1 <h1> (-15 pts)"))
        score -= 15
    elif h1_count > 1:
        checks.append(("WARN", "Heading Hierarchy", f"Found {h1_count} <h1> tags. Best practice is exactly 1 <h1> per page (-5 pts)"))
        score -= 5
    else:
        checks.append(("PASS", "Heading Hierarchy", f"Single <h1> present: '{parser.h1_tags[0][:50]}...'"))

    # 6. Viewport Meta Tag (Mobile Responsiveness)
    viewport = False
    for meta in parser.meta_tags:
        if meta.get("name", "").lower() == "viewport":
            viewport = True
            break
    if not viewport:
        checks.append(("FAIL", "Mobile Viewport", "Missing <meta name='viewport'> tag (-15 pts)"))
        score -= 15
    else:
        checks.append(("PASS", "Mobile Viewport", "Mobile viewport tag properly configured"))

    # 7. Images Alt Attributes & Dimensions
    total_images = len(parser.images)
    missing_alt = [img for img in parser.images if 'alt' not in img or img['alt'] is None]
    missing_dims = [img for img in parser.images if 'width' not in img or 'height' not in img]

    if total_images > 0:
        if missing_alt:
            checks.append(("WARN", "Image Alt Text", f"{len(missing_alt)}/{total_images} images lack alt attributes (-{min(len(missing_alt)*2, 10)} pts)"))
            score -= min(len(missing_alt) * 2, 10)
        else:
            checks.append(("PASS", "Image Alt Text", f"All {total_images} images have alt attributes"))

        if missing_dims:
            checks.append(("WARN", "Layout Stability (CLS)", f"{len(missing_dims)}/{total_images} images lack width/height attributes (-5 pts)"))
            score -= 5
        else:
            checks.append(("PASS", "Layout Stability (CLS)", "All images specify width & height attributes"))
    else:
        checks.append(("PASS", "Images", "No inline images on page"))

    # 8. Open Graph & Social Cards
    og_title = any(m.get("property", "").lower() == "og:title" for m in parser.meta_tags)
    og_image = any(m.get("property", "").lower() == "og:image" for m in parser.meta_tags)
    if not (og_title and og_image):
        checks.append(("WARN", "Social Metadata", "Missing complete Open Graph tags (og:title or og:image) (-5 pts)"))
        score -= 5
    else:
        checks.append(("PASS", "Social Metadata", "Open Graph social sharing tags present"))

    # 9. Script Deferment / Render Blocking
    blocking_scripts = [s for s in parser.scripts if s.get('in_head') and 'src' in s and 'defer' not in s and 'async' not in s]
    if blocking_scripts:
        checks.append(("WARN", "Render Blocking Scripts", f"{len(blocking_scripts)} script(s) in <head> lack defer or async attributes (-5 pts)"))
        score -= 5
    else:
        checks.append(("PASS", "Script Loading", "Scripts in <head> are deferred, async, or absent"))

    # 10. Skip-to-Content Link (WCAG 2.4.1)
    has_skip = any('skip' in a.get('text', '').lower() and a.get('attrs', {}).get('href', '').startswith('#') for a in parser.a_tags)
    if has_skip:
        checks.append(("PASS", "Skip to Content (a11y)", "Accessible skip-to-content navigation link found"))
    else:
        checks.append(("INFO", "Skip to Content (a11y)", "No skip-to-content link found (recommended for WCAG 2.4.1)"))

    # 11. Dark Mode / Theme Color Meta
    has_theme_meta = any(m.get('name', '').lower() == 'theme-color' for m in parser.meta_tags)
    if has_theme_meta:
        checks.append(("PASS", "Theme & Dark Mode", "<meta name='theme-color'> configured"))
    else:
        checks.append(("INFO", "Theme & Dark Mode", "No <meta name='theme-color'> found (recommended for mobile browser chrome)"))

    # 12. Freshness & Last Updated Dates
    has_time_tag = len(parser.time_tags) > 0
    has_mod_meta = any(m.get('property', '').lower() in ('article:modified_time', 'og:updated_time') for m in parser.meta_tags)
    if has_time_tag or has_mod_meta:
        checks.append(("PASS", "Content Freshness", "Machine-readable <time> or modified_time metadata detected"))
    else:
        checks.append(("INFO", "Content Freshness", "No explicit <time> or article:modified_time tag detected"))

    final_score = max(0, score)
    return {
        "source": source_name,
        "score": final_score,
        "checks": checks
    }

def print_report(audit_result):
    if "error" in audit_result:
        print(f"\033[91mError: {audit_result['error']}\033[0m")
        return

    score = audit_result["score"]
    color = "\033[92m" if score >= 90 else ("\033[93m" if score >= 75 else "\033[91m")
    reset = "\033[0m"

    print("\n" + "=" * 65)
    print(f" Web Performance & Technical SEO Audit: {audit_result['source']}")
    print("=" * 65)
    print(f" Overall Score: {color}{score}/100{reset} ({'EXCELLENT' if score>=90 else ('GOOD' if score>=75 else 'ACTION REQUIRED')})\n")

    for status, category, message in audit_result["checks"]:
        if status == "PASS":
            icon = "\033[92m[PASS]\033[0m"
        elif status == "WARN":
            icon = "\033[93m[WARN]\033[0m"
        elif status == "INFO":
            icon = "\033[96m[INFO]\033[0m"
        else:
            icon = "\033[91m[FAIL]\033[0m"
        print(f"{icon} {category:<22} : {message}")

    print("=" * 65 + "\n")

def main():
    parser = argparse.ArgumentParser(description="Web Performance & Technical SEO Audit Tool")
    parser.add_argument("--path", help="Local HTML file path to audit")
    parser.add_argument("--url", help="Live website URL to audit")
    args = parser.parse_args()

    if not args.path and not args.url:
        print("Usage: python scripts/audit_site.py --path <file.html> OR --url <https://example.com>")
        sys.exit(1)

    if args.path:
        if not os.path.exists(args.path):
            print(f"Error: File not found at '{args.path}'")
            sys.exit(1)
        with open(args.path, "r", encoding="utf-8", errors="ignore") as f:
            content = f.read()
        result = audit_html(content, source_name=args.path)
        print_report(result)

    elif args.url:
        target_url = args.url if args.url.startswith("http") else f"https://{args.url}"
        print(f"Fetching {target_url}...")
        try:
            req = Request(target_url, headers={'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AntigravityAudit/1.0'})
            with urlopen(req, timeout=10) as response:
                content = response.read().decode('utf-8', errors='ignore')
            result = audit_html(content, source_name=target_url)
            print_report(result)
        except Exception as e:
            print(f"\033[91mFailed to connect to {target_url}: {e}\033[0m")
            sys.exit(1)

if __name__ == "__main__":
    main()
