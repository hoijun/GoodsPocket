#!/bin/bash
set -euo pipefail
repo=$(cd "$(dirname "$0")/../.." && pwd)
probe_dir="$repo/scripts/ios-host-lifecycle"
work=$(mktemp -d /tmp/goodspocket-ios-lifecycle.XXXXXX)
export GOODSPOCKET_PROBE_SOURCE="$probe_dir/kotlin"
cd "$repo"
cat > "$work/probe.gradle" <<'GRADLE'
allprojects {
    afterEvaluate {
        if (name == 'composeApp') {
            kotlin.sourceSets.getByName('iosSimulatorArm64Main').kotlin.srcDir(System.getenv('GOODSPOCKET_PROBE_SOURCE'))
        }
    }
}
GRADLE
# Compile the real representable, adding only an observation hook at controller creation.
python3 - "$repo" "$work" <<'PY'
import pathlib, sys, plistlib
repo, work = map(pathlib.Path, sys.argv[1:])
s = (repo / 'iosApp/iosApp/ContentView.swift').read_text()
needle = '        MainViewControllerKt.MainViewController(owner: context.coordinator)'
assert s.count(needle) == 1
s = s.replace(needle, '        HostLifecycleProbe.shared.bind(owner: context.coordinator)\n        return MainViewControllerKt.MainViewController(owner: context.coordinator)')
(work / 'ContentView.swift').write_text(s)
app = work / 'HostCheck.app'
app.mkdir()
with (app / 'Info.plist').open('wb') as f:
    plistlib.dump({'CFBundleIdentifier':'goods.pocket.lifecycleprobe', 'CFBundleExecutable':'HostCheck',
        'CFBundleName':'HostCheck', 'CFBundlePackageType':'APPL', 'CFBundleVersion':'1',
        'CFBundleShortVersionString':'1.0', 'MinimumOSVersion':'18.0', 'LSRequiresIPhoneOS':True,
        'CADisableMinimumFrameDurationOnPhone':True, 'UILaunchScreen':{},
        'UIApplicationSceneManifest':{'UIApplicationSupportsMultipleScenes':False}}, f)
PY
cleanup() {
    xcrun simctl terminate booted goods.pocket.lifecycleprobe >/dev/null 2>&1 || true
    xcrun simctl uninstall booted goods.pocket.lifecycleprobe >/dev/null 2>&1 || true
    bash ./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64 --no-configuration-cache > "$work/restore.log" 2>&1
}
trap cleanup EXIT
bash ./gradlew --init-script "$work/probe.gradle" :composeApp:linkDebugFrameworkIosSimulatorArm64 --no-configuration-cache > "$work/build.log" 2>&1
sdk=$(xcrun --sdk iphonesimulator --show-sdk-path)
SDKROOT="$sdk" xcrun --sdk iphonesimulator swiftc "$probe_dir/Host.swift" "$work/ContentView.swift" \
    -parse-as-library -target arm64-apple-ios18.0-simulator -sdk "$sdk" \
    -F composeApp/build/bin/iosSimulatorArm64/debugFramework -framework ComposeApp -lsqlite3 \
    -Xlinker -dead_strip -o "$work/HostCheck.app/HostCheck"
mkdir -p "$work/HostCheck.app/compose-resources"
cp -R composeApp/build/processedResources/iosSimulatorArm64/main/composeResources "$work/HostCheck.app/compose-resources/"
codesign --force --sign - "$work/HostCheck.app"
xcrun simctl install booted "$work/HostCheck.app"
xcrun simctl launch --console-pty booted goods.pocket.lifecycleprobe > "$work/runtime.log" 2>&1 &
launch_pid=$!
for attempt in $(seq 1 40); do
    if rg -q 'RESULT: PASS' "$work/runtime.log"; then
        cat "$work/runtime.log"
        echo "Evidence: $work"
        exit 0
    fi
    if ! kill -0 "$launch_pid" 2>/dev/null; then
        cat "$work/runtime.log"
        echo "Host exited before passing. Evidence: $work" >&2
        exit 1
    fi
    sleep 1
done
cat "$work/runtime.log"
echo "Timed out. Evidence: $work" >&2
exit 1
