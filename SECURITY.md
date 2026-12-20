# Security Policy

## Supported Versions

Security fixes and dependency updates are continuously applied to the **latest release** on the default branch (`master`).

| Version | Supported |
| :--- | :---: |
| Latest release (`latest`) | :white_check_mark: |
| Older versions | :x: |

## Verifying Official Release Artifacts

All official release artifacts (`.msi`, portable `.zip`, and `.jar`) are built exclusively through **GitHub Actions** and include:

1. **GitHub Artifact Attestations (SLSA / Sigstore):**
   ```bash
   gh attestation verify <downloaded-file> --owner Dhionata
   ```
2. **BLAKE3 Digest:** published in the integrity table of each GitHub Release description.
3. **SHA-256 Digest:** displayed natively by GitHub in the release **Assets** section.

## Reporting a Vulnerability

Please do **not** report security vulnerabilities through public GitHub issues.

- Use **Security → Advisories → Report a vulnerability** in this repository to submit a private report.
- Include the affected version, impact assessment, and minimal reproduction steps.
- Reports are reviewed promptly and disclosed only after a fix or mitigation is available.
