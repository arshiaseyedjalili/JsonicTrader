# Historical-data verification and private backup boundaries

## Default tests are offline
The deterministic simulated fixture has a fixed timestamp and an explicit
`Offline Sim` label. The historical exchange diagnostic is skipped by default;
it does not silently substitute synthetic data if the requested exchange is
unavailable.

The optional diagnostic can be enabled by running the existing Android unit
test target with `JSONIC_ENABLE_LIVE_DATA_TESTS=true` when the test owner
explicitly wants it to fetch public market history. By default this variable
must be unset. A failed request, unidentified source, insufficient closed
bars, or missing/duplicate/out-of-order bars is a diagnostic failure rather
than a successful historical validation. The expected sample is 650 closed
4H bars for each configured symbol.

Each historical calculation receives the timestamp of the last available
bar in its input prefix. The diagnostic remains a simplified 4H OHLC study:
price fills, fees, slippage, liquidation, 1D historical context, execution
latency, and exact intrabar ordering are not modeled. It is not profitability
validation and must not be presented as such.

## Replay
The position replay honors the supplied evaluation timestamp, and omits
bars whose range begins before the position/evaluation watermark. A partial
bar spanning entry or a previously processed tick is ambiguous; omitting it
is conservative, but does not reconstruct the missing price path. Point
ticks are processed as observations at their actual timestamp. Full gap
recovery and per-source history pagination are not implemented by this
change. Do not treat skipped price intervals or OHLC estimates as complete
execution records.

## Android backup rules
Both legacy and Android 12+ backup rules exclude the entire local database
domain, covering account verifiers, trade data, private configuration, and
SQLite sidecars. They also exclude `jsonic_auth_prefs.xml`, which stores
email, active session and biometric quick-login enrollment. On Android 12+
the same exclusions apply to device transfer. Other non-sensitive backup
behavior is unchanged. This does not encrypt the on-device database, change
the passcode algorithm, revoke previously created backups, or guarantee
manufacturer-specific behavior. Existing local users and sessions are not
migrated or erased by this change; on a new device the excluded records do
not restore through these mechanisms.
