# Public Defense Artifact for EuroS&P 2026 Paper 

Paper: Unidentifiable Identifier: Attacking Bluetooth Applications with Duplicated UUIDs

For responsible disclosure and misuse mitigation reasons, we do not publicly release weaponized attack code in this repository, because some affected apps are still in the remediation process, and patch completeness across device models, OS versions, and legacy deployments remains uncertain. To help readers understand the attack scenarios, we provide video demonstrations instead of exploit code.

## Repository Structure

Our defense code is implemented across three AOSP modules:

- `Bluetooth/`
- `Settings/`
- `FrameworksBase/`

Their corresponding paths in the AOSP source tree are:

- `packages/modules/Bluetooth`
- `packages/apps/Settings`
- `frameworks/base`

In addition, this repository contains:

- `attackDemos/`: video demonstrations of representative attack scenarios discussed in the paper.

## Target AOSP Version

This artifact targets `15.0.0_r8` version of AOSP.

Reference:
https://cs.android.com/android/platform/superproject/+/android-15.0.0_r8:packages/modules/Bluetooth/

## How to Apply the Defense

1. Obtain the AOSP source tree for Android `15.0.0_r8`.
2. Replace the contents of the following paths with the corresponding code in this repository:
   - `packages/modules/Bluetooth`
   - `packages/apps/Settings`
   - `frameworks/base`
3. Build AOSP as usual for your target device or emulator.

## Special Note for `FrameworksBase`

Because `frameworks/base` is large, this artifact includes **only the files modified by our defense** rather than the entire original module.

When applying this part of the artifact:
- keep the original AOSP `frameworks/base` directory;
- replace only the files provided in this repository with the newer versions.
