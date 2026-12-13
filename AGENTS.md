# Workspace Instructions for AI Coding Agents

This workspace contains the **Routiq** repository under `routiq-blueprint/`.

## Where to start
1. Always read `routiq-blueprint/HANDOFF.md` and `routiq-blueprint/AGENTS.md` first before editing any code or docs.
2. Read the scoped instructions for the area you touch:
   - Backend: `routiq-blueprint/services/api/AGENTS.md` and `routiq-blueprint/agents/backend-agent.md`
   - Frontend / Mobile PWA: `routiq-blueprint/apps/web/AGENTS.md` and `routiq-blueprint/agents/mobile-pwa-agent.md`
   - Database / PostGIS: `routiq-blueprint/database/AGENTS.md`
   - Architecture & Screens / Ping rules: `routiq-blueprint/docs/SYSTEM_DESIGN.md`, `routiq-blueprint/docs/GIS_AND_NAVIGATION.md`, `routiq-blueprint/docs/MOBILE_AND_PING_ARCHITECTURE.md`

## Verified local toolchain (Windows)
- **Repository root:** `routiq-blueprint/`
- **Java / Backend:** Temurin JDK 21 LTS (`services/api`, Spring Boot `4.2.0`, Gradle `9.9.4` wrapper `.\gradlew.bat`).
- **Node / Frontend:** Node 24 + `npm.cmd` (`apps/web`, Next.js `16.5.1`, Jest + `ts-jest`, TypeScript). Use `npm.cmd` in PowerShell if `.ps1` execution policy blocks `npm`.
- **Database:** Local PostgreSQL 19 + PostGIS 3.7 on `localhost:5432` (database `routiq`, user `routiq`). Connection defaults live in `routiq-blueprint/.env` (gitignored).
- **OneDrive notice:** Because this workspace resides under `OneDrive`, `services/api/build.gradle.kts` redirects Gradle's build directory to `%LOCALAPPDATA%\routiq-gradle-build\api` to avoid OneDrive file locks.

## Do not edit
- Treat `Routiq_Master_Blueprint.md` at the workspace root as the original reference snapshot; make active code and doc updates inside `routiq-blueprint/`.
