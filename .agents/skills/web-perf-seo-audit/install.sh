#!/usr/bin/env bash
# Universal Shell Installer for Linux/macOS
set -e

SKILL_NAME="web-perf-seo-audit"
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SOURCE="$DIR/skills/$SKILL_NAME"

echo "============================================================"
echo " Installing '$SKILL_NAME' across AI Platforms"
echo "============================================================"

# 1. Antigravity IDE / CLI (Global)
mkdir -p "$HOME/.gemini/config/skills"
cp -r "$SOURCE" "$HOME/.gemini/config/skills/"
echo "  [OK] Installed to Google Antigravity: $HOME/.gemini/config/skills/$SKILL_NAME"

# 2. Claude Code (Global)
mkdir -p "$HOME/.claude/skills"
cp -r "$SOURCE" "$HOME/.claude/skills/"
echo "  [OK] Installed to Claude Code: $HOME/.claude/skills/$SKILL_NAME"

# 3. OpenCode (Global)
mkdir -p "$HOME/.opencode/skills"
cp -r "$SOURCE" "$HOME/.opencode/skills/"
echo "  [OK] Installed to OpenCode: $HOME/.opencode/skills/$SKILL_NAME"

# 4. Local Workspace
mkdir -p "$DIR/.agents/skills" "$DIR/.claude/skills"
cp -r "$SOURCE" "$DIR/.agents/skills/"
cp -r "$SOURCE" "$DIR/.claude/skills/"
echo "  [OK] Installed to Local Workspace: $DIR/.agents/skills & .claude/skills"

echo ""
echo "Installation complete! All agents are ready to use."
