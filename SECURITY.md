# Security

## Supported versions

Only the [latest release](https://github.com/MZainKh/alfaaz/releases/latest) gets fixes.

## Reporting a vulnerability

Please don't post a vulnerability in a public issue. Use the **Report a vulnerability** button under the
repository's [Security tab](https://github.com/MZainKh/alfaaz/security/advisories/new) to tell the maintainer
privately. If the button isn't there, open an issue that says only that you have a security report, with no
details, and the maintainer will arrange a private way to receive it.

You can expect a first answer within a week. Alfaaz has no server and no accounts. Reports are most useful
about the notification listener and media browser services, the LRCLIB client and album-art downloads (both
handle data Alfaaz doesn't control), and the release signing and build workflows.

## Checking a download

Every release APK is signed with a single key and has a build attestation. The certificate fingerprint and the
commands to verify both are in the [README](README.md#check-the-download-optional). A file that fails either
check is not from this project: don't install it.
