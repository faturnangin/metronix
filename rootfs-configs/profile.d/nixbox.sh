export LANG=C.UTF-8 XDG_RUNTIME_DIR=/run/user/1000 DISPLAY=${DISPLAY:-:0} DBUS_SESSION_BUS_ADDRESS=unix:path=/run/user/1000/bus
# As on any Linux, programs may not raise their own priority. Android lets apps do it, and Chromium's helper threads then take the fast cores from the page
ulimit -e 20 2>/dev/null
# GPU mode: cpu (SwiftShader), vulkan (Default Android Vulkan via Mesa Venus), or kgsl/turnip (optional Adreno native driver)
[ -n "$NIXBOX_GPU" ] || NIXBOX_GPU=$(cat /run/nixbox/gpu-mode 2>/dev/null || sed -n 's/^NIXBOX_GPU=//p' /run/nixbox/env 2>/dev/null)
export NIXBOX_GPU
case $NIXBOX_GPU in
    cpu)
        export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=softpipe VK_DRIVER_FILES=/dev/null
        for f in {~/.local/pkg,}/usr/lib/chromium/vk_swiftshader_icd.json; do [ ! -e $f ] || VK_DRIVER_FILES=$f; done
        ;;
    kgsl|turnip)
        unset LIBGL_ALWAYS_SOFTWARE GALLIUM_DRIVER VTEST_SOCKET_NAME
        export VK_DRIVER_FILES=/usr/share/vulkan/icd.d/freedreno_icd.aarch64.json MESA_LOADER_DRIVER_OVERRIDE=zink MESA_VK_WSI_DEBUG=sw
        ;;
    vulkan|*)
        unset LIBGL_ALWAYS_SOFTWARE GALLIUM_DRIVER
        if [ -S /run/nixbox/venus.sock ] && [ -f /usr/share/vulkan/icd.d/virtio_icd.json ]; then
            export VK_DRIVER_FILES=/usr/share/vulkan/icd.d/virtio_icd.json VTEST_SOCKET_NAME=/run/nixbox/venus.sock MESA_VK_WSI_DEBUG=sw
        else
            export VK_DRIVER_FILES=/usr/share/vulkan/icd.d/freedreno_icd.aarch64.json MESA_LOADER_DRIVER_OVERRIDE=zink MESA_VK_WSI_DEBUG=sw
        fi
        ;;
esac

# Sync chromium-flags.conf with active GPU mode
if [ -f "/usr/lib/nixbox/chromium/$NIXBOX_GPU" ] && [ -w /home/nixbox/.config ]; then
    cp -f "/usr/lib/nixbox/chromium/$NIXBOX_GPU" /home/nixbox/.config/chromium-flags.conf 2>/dev/null || true
fi
export MOZ_DISABLE_CONTENT_SANDBOX=1 MOZ_DISABLE_GMP_SANDBOX=1 MOZ_DISABLE_RDD_SANDBOX=1 MOZ_DISABLE_SOCKET_PROCESS_SANDBOX=1 MOZ_DISABLE_UTILITY_SANDBOX=1 MOZ_DISABLE_GPU_SANDBOX=1 MOZ_USE_XINPUT2=1
export XDG_DATA_DIRS=/home/nixbox/.local/pkg/usr/share:/usr/local/share:/usr/share
export GLYCIN_DISABLE_SANDBOX=1
export TZ=Asia/Makassar
