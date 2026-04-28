
Our defense code are in 3 modules: Bluetooth, Settings, FrameworksBase. Their relative paths in AOSP project are:

- packages/modules/Bluetooth
- packages/apps/Settings
- frameworks/base

To compile with our defense, first get the Android `15.0.0_r8` version of AOSP, as shown in https://cs.android.com/android/platform/superproject/+/android-15.0.0_r8:packages/modules/Bluetooth/. Then simply replace the original contents with our code in the 3 paths, respectively. 

Special note for FrameworksBase: Since the codebase is too large, we only include our modified files in this artifact. Please preserve the original AOSP codebase, and only replace files with newer versions. 