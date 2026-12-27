# KLIQ Lite dependency and license inventory

Generated from `:briar-android:kliqRuntimeInventory` for KLIQ Lite 0.1.3.

The runtime inventory currently contains 121 resolved components, including the Tor Android and Lyrebird Android components used by the derived Briar transport stack. This document is a review queue, not a replacement for the license text shipped with each dependency.

## Review items

The following artifacts did not expose a direct `<license>` element in their resolved POM, or expose a parent POM instead. Their license must be confirmed from the artifact's repository and the corresponding notice must be retained in the distribution bundle:

- `com.github.chrisbanes:PhotoView:2.3.0`
- `com.google.guava:listenablefuture:1.0` (parent POM: Guava)
- `com.google.zxing:core:3.3.3` (parent POM: ZXing)
- `org.nanohttpd:nanohttpd:2.3.1` (parent POM: NanoHTTPD)
- `org.slf4j:slf4j-api:2.0.6` (parent POM: SLF4J)

The inventory also includes `org.briarproject:tor-android:0.4.9.15` and `org.briarproject:lyrebird-android:0.6.2`. Their upstream notices remain applicable and must not be removed from the shipped notices.

## Distribution rule

KLIQ must ship the applicable upstream copyright and license notices for all runtime dependencies, including dependencies inherited from Briar/Bramble. KLIQ-specific code and artwork are identified separately in `docs/KLIQ_DISTRIBUTION.md`; retaining an upstream notice does not mean that KLIQ claims ownership of that upstream component.

Before a production Play upload, regenerate the inventory, resolve the five review items above from authoritative upstream license files, and attach the resulting notice set to the release artifact. Do not label the release "fully reviewed" until that manual step is complete.
