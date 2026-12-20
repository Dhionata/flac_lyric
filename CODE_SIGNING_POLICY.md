# Code Signing Policy

Free code signing provided by [SignPath.io](https://signpath.io/), certificate by [SignPath Foundation](https://signpath.org/).

## Code Signing Roles

| Role | Member |
| :--- | :--- |
| **Committers / Authors** | Dhionatã Carlos Vieira (`@Dhionata`) |
| **Reviewers** | Dhionatã Carlos Vieira (`@Dhionata`) |
| **Approvers** | Dhionatã Carlos Vieira (`@Dhionata`) |

All repository and signing accounts require Multi-Factor Authentication (MFA).

## Build & Signing Pipeline

- All signed binaries (`FlacLyric.exe` and `flac_lyric-*-windows-x64-installer.msi`) are built exclusively from this public repository using GitHub Actions (`.github/workflows/reusable-release.yml`).
- Release artifacts are additionally protected by **BLAKE3** digests, native GitHub **SHA-256** checksums, and **GitHub Artifact Attestations (SLSA / Sigstore)**.

## Privacy Policy

This program operates locally on user-selected audio/lyric files and **does not collect or transmit telemetry or personal user data**. Network requests occur only when explicitly triggered by the user to query public lyrics/metadata APIs.
