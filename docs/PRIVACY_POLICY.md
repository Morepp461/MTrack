# MTrack Privacy Policy

**Draft for review.** This policy must be reviewed and published at a public URL before a store release. Replace the effective date and contact placeholder before publication.

## Data stored on the device

MTrack is designed for local-first journey tracking. Location samples, journey routes, timestamps, transport modes, and journey statistics are stored in the app's private local database on the device. MTrack does not provide an account system, cloud sync, advertising SDK, analytics SDK, or an MTrack-operated location upload endpoint.

Deleting a journey in the app deletes its local journey, route samples, and transport segments. The History screen also provides a confirmed Delete all journeys action that removes all saved journey records, samples, and segments; it is blocked while a journey is active. App preferences are retained. Uninstalling the app normally removes its private app data, subject to Android backup and device behavior. MTrack disables Android app backup for its application data.

## Location permission and use

MTrack requires precise location permission to record a GPS journey while the user is tracking. Android may present approximate and precise choices together, but approximate-only access is not sufficient to start a recording. Location is processed on-device to calculate route distance, speed, elapsed time, and journey summaries. Tracking can continue through an Android foreground location service while the user has an active session.

The app does not intentionally upload raw GPS coordinates or saved journey history to an MTrack server.

## Online map tiles

The live map uses OpenStreetMap raster tiles when an internet connection is available. To render the visible map, the device requests map tiles from the map provider. Those requests may disclose the device's IP address and the geographic map tiles being viewed to the tile provider. This is separate from uploading the recorded GPS track. MTrack displays OpenStreetMap attribution in the map view.

OpenStreetMap tile service use is governed by the provider's own terms and privacy policy. See the [OpenStreetMap Tile Usage Policy](https://operations.osmfoundation.org/policies/tiles/) and [OpenStreetMap Foundation Privacy Policy](https://osmfoundation.org/wiki/Privacy_Policy).

## Text-to-speech

If enabled, MTrack uses the Android Text-to-Speech service selected on the device to announce journey information. The selected TTS engine may have its own privacy practices, including possible network processing. Review the provider's privacy information and Android TTS settings.

## Permissions

MTrack may request:
- Precise location: record the route and calculate journey metrics. Approximate-only access is not accepted for recording.
- Notifications: show the ongoing journey notification and its controls.
- Foreground service permission: keep an active journey visible and running under Android's foreground-service rules.
- Internet: retrieve map tiles. Journey recording does not require internet access.

MTrack does not request contacts, microphone, camera, or phone-call permissions.

## Children's privacy

MTrack does not require an account and does not knowingly collect personal information through an MTrack server. Parents and guardians should review device location permissions and the selected map and TTS providers.

## Data security and retention

Journey data remains in the app's private local storage. Anyone with access to an unlocked device or its app data may be able to access locally stored journeys. Users should protect their device with its built-in security features.

## Changes and contact

This policy may be updated as app functionality or third-party providers change. For privacy questions, contact: **[add a monitored support email before publication]**.

**Effective date:** [set before publication]
