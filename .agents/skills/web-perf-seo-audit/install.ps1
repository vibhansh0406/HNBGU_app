# Universal PowerShell Installer for Windows
$ErrorActionPreference = "SilentlyContinue"
$SkillName = "web-perf-seo-audit"
$Source = Join-Path $PSScriptRoot "skills\$SkillName"

Write-Host "============================================================" -ForegroundColor Cyan
Write-Host " Installing '$SkillName' across AI Platforms (Windows) " -ForegroundColor Cyan
Write-Host "============================================================" -ForegroundColor Cyan

# 1. Google Antigravity IDE / CLI (Global)
$AntigravityDir = Join-Path $HOME ".gemini\config\skills\$SkillName"
New-Item -ItemType Directory -Force -Path (Split-Path $AntigravityDir) | Out-Null
Copy-Item -Recurse -Force $Source (Split-Path $AntigravityDir)
Write-Host "  [OK] Google Antigravity (Global): $AntigravityDir" -ForegroundColor Green

# 2. Claude Code (Global)
$ClaudeDir = Join-Path $HOME ".claude\skills\$SkillName"
New-Item -ItemType Directory -Force -Path (Split-Path $ClaudeDir) | Out-Null
Copy-Item -Recurse -Force $Source (Split-Path $ClaudeDir)
Write-Host "  [OK] Claude Code (Global): $ClaudeDir" -ForegroundColor Green

# 3. OpenCode (Global)
$OpenCodeDir = Join-Path $HOME ".opencode\skills\$SkillName"
New-Item -ItemType Directory -Force -Path (Split-Path $OpenCodeDir) | Out-Null
Copy-Item -Recurse -Force $Source (Split-Path $OpenCodeDir)
Write-Host "  [OK] OpenCode (Global): $OpenCodeDir" -ForegroundColor Green

# 4. Local Workspace Targets
$LocalAgents = Join-Path $PSScriptRoot ".agents\skills\$SkillName"
$LocalClaude = Join-Path $PSScriptRoot ".claude\skills\$SkillName"
New-Item -ItemType Directory -Force -Path (Split-Path $LocalAgents) | Out-Null
New-Item -ItemType Directory -Force -Path (Split-Path $LocalClaude) | Out-Null
Copy-Item -Recurse -Force $Source (Split-Path $LocalAgents)
Copy-Item -Recurse -Force $Source (Split-Path $LocalClaude)
Write-Host "  [OK] Local Workspace: .agents\skills & .claude\skills" -ForegroundColor Green

Write-Host "`nInstallation complete! All agents are ready to use." -ForegroundColor Yellow
