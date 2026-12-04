# Device owner access

SDK 1 plugins can change Android settings through Kiosk Satellite's device owner admin. Declare `device.owner` in `capabilities` and set `minAppVersion` to `2026.12.2` or later. Older releases throw `UnsupportedOperationException` from these methods.

This works only on a kiosk where Kiosk Satellite is the device owner. See [Device Ownership](https://github.com/jxlarrea/kiosk-satellite/blob/main/docs/kiosk.md#going-further-device-ownership) for how to set that up. On every other kiosk the methods still read settings, and every write throws `IllegalStateException`.

The review before an install or update shows a notice when a plugin declares `device.owner`, so the user knows the plugin can change Android settings. Each change is written to the plugin's log as `Changed the global setting adb_enabled to 1 with device owner access`.

Use this capability instead of reaching for Kiosk Satellite's `Context` or `DevicePolicyManager` through reflection. Community Plugins does not list plugins that use Kiosk Satellite's device owner rights without declaring it.

## SDK methods

```java
Map<String, Object> state = host.deviceOwnerState();
if (Boolean.TRUE.equals(state.get("owner"))) {
    String value = host.readDeviceSetting("global", "adb_enabled");
    if (!"1".equals(value)) host.writeDeviceSetting("global", "adb_enabled", "1");
}
```

| Method | What it does |
| --- | --- |
| `deviceOwnerState()` | Returns `{owner: boolean}`, whether Kiosk Satellite is the device owner right now. |
| `readDeviceSetting(namespace, key)` | Returns the setting's value as a string, or `null` when it is unset. |
| `writeDeviceSetting(namespace, key, value)` | Changes the setting with `DevicePolicyManager.setGlobalSetting`, `setSecureSetting` or `setSystemSetting`. |

`namespace` is `global`, `secure` or `system`. `key` is 1 to 100 letters, digits, underscores and dots. `value` is at most 1000 characters. Anything else throws `IllegalArgumentException`.

Android decides which keys a device owner may change. It throws `SecurityException` for the rest, such as `airplane_mode_on`. Writes to `system` need Android 9 or later and throw `UnsupportedOperationException` before that. Android can also refuse to read some keys for apps that target recent Android releases and throws `SecurityException` for them. Catch these exceptions and report them with `host.status()` instead of letting them reach `start()`.

The methods are revoked when the plugin stops, like other host calls. They are binder calls to Android, so call them from your own thread rather than the main thread if you call them often.

## Watching a setting

There is no change event. To keep a setting at a value, read it on a schedule from your own thread, such as every 30 seconds after start and less often later, and write it when it differs.
