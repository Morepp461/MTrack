# Android Platform Notes

## Location foreground service

MTrack starts the location foreground service only after an explicit user action from a visible Activity and after location permission has been granted. The service declares the `location` foreground-service type and the matching `FOREGROUND_SERVICE_LOCATION` permission.

Android 14+ requires the matching foreground-service type permission and runtime prerequisites. A location service needs location services enabled and at least coarse or fine location permission. Starting a location foreground service from the background is restricted by while-in-use permission rules. MTrack therefore starts the journey from its visible UI rather than silently launching location tracking in the background.

## Permissions

- Request fine and coarse location together when the user starts a journey.
- Request notification permission on Android 13+.
- Do not request background location by default. A foreground location service started while the app is visible can continue location access while the app is backgrounded, subject to Android and OEM behavior.
- Explain denied permission and disabled GPS with an actionable message.

## Device limitations

- Tracking cannot continue while the device is powered off.
- Force Stop prevents the app from silently restarting its service.
- Battery optimization and OEM power managers can still interrupt service behavior.
- Reboot recovery must use Android-permitted mechanisms and must offer a user-visible recovery path.
- Physical testing is required on Android versions and OEM devices, including Infinix/XOS.

## References

- [Foreground service types are required](https://developer.android.com/about/versions/14/changes/fgs-types-required)
- [Request location permissions](https://developer.android.com/develop/sensors-and-location/location/permissions)
- [Restrictions on starting a foreground service from the background](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- [Launch a foreground service](https://developer.android.com/develop/background-work/services/fgs/launch)
