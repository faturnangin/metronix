# MetroNix

**MetroNix** (`org.metronix`) is a fork of [ecooxai/nixbox](https://github.com/ecooxai/nixbox) with a Metro dark UI, Wayland (Sway + Waybar + dock) desktop, and **cross-device hardware Vulkan acceleration** using **upstream Mesa Venus (`vulkan-virtio`)** + **Android Bionic `virglrenderer`** with **zero-copy `AHardwareBuffer` (`AHARDWAREBUFFER_FORMAT_BLOB`) → DMA-BUF** backing.

> **Version:** `0.1.0`  
> **Primary test device:** Xiaomi Pad 8 (`SM8735P`, Adreno 825, HyperOS 4 / Android 17)

## Highlights
- **Rebranded Android package & UI:** `org.metronix` with the MetroNix 4-tile logo and dark Metro start hub.
- **Hot-swappable GPU driver modes** (`VirGL` removed):
  - **Automatic (`Default Android (Vulkan)`)** — cross-device Mesa Venus over plain `AF_UNIX` socket (`/run/nixbox/venus.sock`), zero QEMU, zero root.
  - **Default Android (Vulkan)** — verified `Virtio-GPU Venus (Adreno (TM) 825)` (Vulkan `1.3.284`, Mesa `26.3.3`) and **60 FPS** WebGL Aquarium (`500 fish`, `1024×1024`).
  - **Turnip (`kgsl`)** — optional native Snapdragon/Adreno Vulkan `1.4.370` driver (`/dev/kgsl-3d0`).
  - **CPU** — SwiftShader / software fallback.
- **Zero-copy `AHardwareBuffer` patch for `virglrenderer 1.3.0`:** Qualcomm's proprietary Android Vulkan driver does not support `DMA_BUF`, `HOST_ALLOC`, or working `OPAQUE_FD` export (`vkGetMemoryFdKHR` returns `-1`). Our patch (`patches/virglrenderer-ahb.patch`) allocates `AHARDWAREBUFFER_FORMAT_BLOB` buffers and exports their underlying kernel DMA-BUF fd directly to Mesa Venus.
- **JNI bridge (`native/mx_native_bridge.c`):** Clean `libmxdisplay.so` wrapper forwarding `Java_org_metronix_Native_*` to `libnbdisplay.so` without modifying upstream binaries.

## Repository Layout
```
metronix/
├── app/                         # Android app source (org.metronix), manifest, resources, prebuilt libs
├── native/
│   ├── mx_native_bridge.c       # JNI bridge for libnbdisplay.so -> libmxdisplay.so
│   └── android-arm64.cross      # Meson cross-file for Android NDK 30 (API 35, 16KB page align)
├── patches/
│   └── virglrenderer-ahb.patch  # virglrenderer 1.3.0 Venus AHB zero-copy DMA-BUF patch
├── rootfs-configs/
│   ├── profile.d/nixbox.sh      # Runtime GPU selector + automatic chromium-flags.conf sync
│   └── chromium/                # Flag presets for cpu, vulkan, kgsl
└── build.ps1                    # Windows PowerShell APK build script
```

## Build `MetroNix.apk`
Requires Android SDK (`build-tools/36.0.0`, `platforms/android-35`), JDK 17+, Python 3, and your own signing keystore:
```powershell
.\build.ps1 -Keystore path\to\your.keystore -StorePass yourpass
```

## Build `libvenus.so` (`virglrenderer 1.3.0 --venus`)
```powershell
git clone --depth 1 https://gitlab.freedesktop.org/virgl/virglrenderer.git
git clone --depth 1 --branch v1.1.3 https://gitlab.freedesktop.org/virgl/venus-protocol.git virglrenderer/subprojects/venus-protocol
git -C virglrenderer apply ..\patches\virglrenderer-ahb.patch
meson setup build virglrenderer --cross-file native/android-arm64.cross -Ddefault_library=static -Dvrend=false -Dvenus=true -Dvulkan-dload=true -Drender-server-mode=thread -Drender-server-worker=thread -Dvideo=false -Dtests=false -Dtracing=none
ninja -C build vtest/virgl_test_server
```
Copy `build/vtest/virgl_test_server` to `app/lib/arm64-v8a/libvenus.so`.

## Notes on Internal Runtime Paths
The prebuilt upstream runtime binary `libnixbox.so` internally expects `/usr/lib/nixbox`, `/run/nixbox`, `/var/log/nixbox`, and `NIXBOX_*` environment variables, so those internal Linux runtime paths are intentionally retained while the Android package, UI, branding, and hostname are rebranded to **MetroNix**.

## Credits
- Upstream runtime & base app: [ecooxai/nixbox](https://github.com/ecooxai/nixbox)
- Venus protocol & renderer: [virglrenderer](https://gitlab.freedesktop.org/virgl/virglrenderer) & [Mesa](https://www.mesa3d.org/) (`vulkan-virtio`)
- Optional Adreno A8xx Turnip build: The412Banner / whitebelyash
