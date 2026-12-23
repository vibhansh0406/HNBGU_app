#!/usr/bin/env python3
"""
Universal Skill Installer for:
- Google Antigravity CLI / IDE (~/.gemini/config/skills/)
- Claude Code (~/.claude/skills/)
- OpenCode Interpreter (~/.opencode/skills/ or local workspace)
- Cursor / Windsurf / Codex
"""

import os
import sys
import shutil
from pathlib import Path

SKILL_NAME = "web-perf-seo-audit"
CURRENT_DIR = Path(__file__).resolve().parent
SOURCE_SKILL = CURRENT_DIR / "skills" / SKILL_NAME

if hasattr(sys.stdout, 'reconfigure'):
    try:
        sys.stdout.reconfigure(encoding='utf-8')
    except Exception:
        pass

def install_target(target_dir, label):
    try:
        dest = Path(target_dir).expanduser() / SKILL_NAME
        dest.parent.mkdir(parents=True, exist_ok=True)
        if dest.exists():
            shutil.rmtree(dest)
        shutil.copytree(SOURCE_SKILL, dest)
        print(f"  [OK] Installed to {label}: {dest}")
        return True
    except Exception as e:
        print(f"  [X] Skipped {label}: {e}")
        return False

def main():
    print("=" * 60)
    print(f" Installing '{SKILL_NAME}' across AI Agent Platforms")
    print("=" * 60)

    # 1. Antigravity IDE & CLI
    gemini_path = Path.home() / ".gemini" / "config" / "skills"
    install_target(gemini_path, "Google Antigravity (Global)")

    # 2. Claude Code
    claude_path = Path.home() / ".claude" / "skills"
    install_target(claude_path, "Claude Code (Global)")

    # 3. OpenCode
    opencode_path = Path.home() / ".opencode" / "skills"
    install_target(opencode_path, "OpenCode (Global)")

    # 4. Local workspace targets (.agents and .claude)
    local_agents = CURRENT_DIR / ".agents" / "skills"
    install_target(local_agents, "Local Workspace (.agents)")

    local_claude = CURRENT_DIR / ".claude" / "skills"
    install_target(local_claude, "Local Workspace (.claude)")

    print("\n" + "=" * 60)
    print(" Setup Complete! The skill is ready for:")
    print("  • Google Antigravity CLI & IDE")
    print("  • Claude Code")
    print("  • OpenCode Interpreter")
    print("  • Cursor (via .cursorrules and .cursor/rules/)")
    print("  • OpenAI Codex & ChatGPT (via AGENTS.md & OPENAI_CODEX_PROMPT.md)")
    print("=" * 60 + "\n")

if __name__ == "__main__":
    main()
