# Opexless validation note

This directory is an unchanged source snapshot of the ExteraGram plugin SDK at revision
`b4d852f48f2734a0bee1a74a0939be621612262a`. The original upstream sources, tests, examples,
and SDK build/signing tools retain their original file contents and copyright notices.

The Opexless CI validation runs on Python 3.11 and:
- Executes the upstream SDK's pure unit tests for metadata parsing, Elyx wheel management,
  and peer-credential policy.
- Excludes only the upstream `ServerTest` socket integration class from the Linux host run;
  Android/ADB server startup must be checked in the Android emulator probe.
- Builds deterministic stable and beta bytecode archives for arm64-v8a, armeabi-v7a,
  x86 and x86_64.
- Verifies ZIP integrity, required SDK bytecode modules, embedded `v.txt` channel marker,
  and identical archive SHA-256 per ABI for each channel.

This file documents the downstream CI test harness and is not part of the upstream SDK or
the archive packaged into the app.
