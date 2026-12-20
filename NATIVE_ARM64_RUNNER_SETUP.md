# Native ARM64 runner setup

The native hook gate cannot be proven by the current GitHub-hosted macOS ARM runner: it has no usable hardware virtualization for the Android ARM64 guest, and TCG did not boot Android within the job limit.

## Required runner

Register a trusted, bare-metal (or nested-virtualization-capable) Linux ARM64 machine as a GitHub Actions self-hosted runner with these labels:

- `self-hosted`
- `Linux`
- `ARM64`
- `opexless-kvm`

The machine must expose a usable `/dev/kvm` device to the runner user. Verify:

```bash
uname -s
uname -m
test -c /dev/kvm
test -r /dev/kvm
test -w /dev/kvm
```

Install Java 17 and make enough disk/memory available for the Android 35 Google APIs ARM64 emulator. The workflow installs the Android SDK packages and creates the AVD itself.

## Enable the gate

After registering and validating the runner, add the repository Actions variable:

```text
OPEXLESS_NATIVE_ARM64_RUNNER=true
```

Until this variable is enabled, the native ARM64 job is intentionally skipped. The x86_64 probe remains active and must not be reported as native-hook proof.

Only use a trusted runner dedicated to this repository. A self-hosted runner executes repository workflow code with the runner user's permissions.
