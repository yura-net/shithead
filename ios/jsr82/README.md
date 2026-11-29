# JSR-82 (Java APIs for Bluetooth) for iOS

`javax.bluetooth` and `javax.obex` for the iOS version of the game, implemented on top of
CoreBluetooth through the Multi-OS Engine (MOE) bindings.

It implements JSR-82 **1.1.1**, the last final release (Final Release 3, 2008), which reports
`bluetooth.api.version` and `obex.api.version` as `1.1.1`. A 2010 maintenance draft proposed a 1.2
(adding CLDC/MIDP permission classes), but it was never released as final. Those classes don't apply
on iOS anyway.

## Layout

| Where | What |
| --- | --- |
| `ios/jsr82/src/main/java/javax/bluetooth`, `javax/obex` | The JSR-82 API, from BlueCove |
| `ios/jsr82/src/main/java/com/intel/bluetooth` | BlueCove's stack-independent engine: URL parsing, connections, SDP, the full OBEX client/server |
| `ios/jsr82/src/main/java/com/intel/bluetooth/BluetoothStackIOS.java` | The iOS `BluetoothStack`: maps JSR-82 onto Bluetooth LE |
| `ios/jsr82/src/main/java/net/yura/ios/bluetooth` | `BLETransport`/`BLEChannel` (the few BLE primitives the stack needs) and `Jsr82Wire` (the on-air format) |
| `ios/src/main/java/net/yura/ios/bluetooth/CoreBluetoothTransport.java` | `BLETransport` implemented with CoreBluetooth through the MOE bindings |
| `ios/src/main/java/javax/microedition/io/Connector.java` | swingme's Connector, plus the `btspp:`, `btl2cap:`, `btgoep:`, `tcpobex:` and `irdaobex:` protocols |

`ios/jsr82` is plain Java (no MOE), so all of it except `CoreBluetoothTransport` is unit tested on a
normal JVM.

swingme-binding-ios ships stub `javax.bluetooth` classes and a `Connector` without the JSR-82
protocols. `ios/build.gradle` gives ProGuard a copy of that jar without them, because MOE passes the
ProGuard input jars in no particular order.

## How JSR-82 maps onto iOS

iOS apps only get Bluetooth Low Energy. There is no BR/EDR, RFCOMM or SDP, and the real Bluetooth
address is never exposed. So:

| JSR-82 | iOS |
| --- | --- |
| Bluetooth address | Stable random 48-bit address, saved in `NSUserDefaults` |
| `setDiscoverable` | Advertises a GATT "bridge" service that has one readable device-info characteristic: address, class of device, name, discoverable mode, PSMs. |
| `startInquiry` | BLE scan for the bridge service, then reads each device's device info. Every inquiry access code works; LIAC devices also answer GIAC, like BR/EDR. |
| RFCOMM channels, L2CAP PSMs | Virtual, so URLs and service records look normal (channels 1-30, PSMs 0x1001+). |
| Connections | iOS 11+ L2CAP connection-oriented channel, with a small handshake that selects the virtual channel/PSM and exchanges the MTUs. L2CAP packets are framed, so packet boundaries are kept. |
| Service search / `populateRecord` | Service records travel over the same channel, so any UUID pattern and any attribute works. |
| `authenticate=true` / `encrypt=true`, `RemoteDevice.authenticate()` | L2CAP channel published with encryption required, so iOS pairs the devices. |
| OBEX (`btgoep`, `tcpobex`) | BlueCove's pure-Java OBEX, over the above or over sockets. |

Being connectable is independent of being discoverable, as with BR/EDR page scan. A device advertises
while it has an open server or after `setDiscoverable`. An inquiry only reports devices in a matching
discoverable mode, but a known address can always be connected to. The initial mode is GIAC.

### Limitations

* Only devices running this stack can be found and connected to. Classic Bluetooth phones and PCs
  can't be reached from an iOS app.
* `irdaobex` is not available (`ConnectionNotFoundException`).
* `RemoteDevice.isTrustedDevice()` is always false, `encrypt(conn, on)` can't change a link (returns
  false), and BlueCove's `removeAuthentication` is not supported.
* The app needs `NSBluetoothAlwaysUsageDescription` (added to `Info.plist`) and iOS 11 or later.
  On older iOS, `LocalDevice.getLocalDevice()` throws `BluetoothStateException`.
* No Bluetooth background modes are configured, so discovery only works while the app is in the
  foreground.
* Since iOS 16, `UIDevice.name` (the friendly name) is the generic device model unless the app has the
  user-assigned-device-name entitlement.

## Tests

```bash
./gradlew :ios:jsr82:test
```

* `Jsr82SignatureTest` checks the public API is exactly JSR-82 1.1.1, like the signature tests of the
  TCK. It checks every class, constructor, method, field, constant value and checked exception, and
  fails on extra public API. The signature files are BlueCove's (`src/test/resources`).
* `BluetoothStackIOSTest` runs the JSR-82 API end to end on `BluetoothStackIOS`. Every device is a
  thread with its own stack on an in-memory `LoopbackTransport`. It covers `LocalDevice`, inquiry with
  all access codes, cancel, service search and `populateRecord`, `selectService`, RFCOMM, L2CAP (MTUs,
  packet boundaries, truncation, empty packets), `UNKNOWN_PSM`/`SECURITY_BLOCK`/`UNACCEPTABLE_PARAMS`,
  authentication, `updateRecord` and device service classes, notifier close and OBEX PUT/GET.
* BlueCove's own tests (only deprecated Java APIs replaced):
  * The unit tests: `UUIDTest`, `SDPStreamTest`, `UtilsTest`, `UtilsStringTokenizerTest`, OBEX
    `HeaderTest`, `OBEXAuthenticationTest` and `OBEXUtilsTest`.
  * Its emulator-based OBEX suite (`net.sf.bluecove.obex.*`). `EmulatorTestsHelper` gives it
    BlueCove's emulator API, but backed by `BluetoothStackIOS` + `LoopbackTransport`.
* `Jsr82WireTest` covers the on-air format.

### JSR-82 TCK

The official TCK (`Bluetooth_1-1-1_002_TCK`, `OBEX_1-1-1_002_TCK`) was released by Motorola under
the Motorola Extensible License. It runs with the Gatling harness inside a MIDP container, and needs
a second device running the TCK agent. BlueCove used it, with MicroEmulator, to certify its stacks,
and BlueCove's sources include the TCK agent (`bluecove-examples/tck-agent`). The Motorola
opensource site that hosted the TCK is gone, and there is no MIDP container on iOS, so it can't be
run here or in CI. The signature test and the BlueCove suites above stand in for it. Running the TCK
for real would mean porting the agent and running the client against two iPhones.

## Where the BlueCove code comes from

BlueCove 2.1.1-SNAPSHOT trunk (the last code, after the 2.1.0 release), Apache License 2.0
(`LICENSE-BlueCove.txt`, `AUTHORS-BlueCove.txt`), from the git conversion
https://github.com/machaval/bluecove at commit `250f37497eccd00404e698291619631a6322f090`.

* `src/main` is `bluecove/src/main/java` without:
  * the native stacks (Winsock, WIDCOMM, BlueSoleil, Toshiba, OS X) and `NativeLibLoader`;
  * the IBM J9/CDC/MIDP connection glue;
  * `javax.microedition.io`, which swingme provides.
* `BlueCoveImpl`, `BlueCoveConfigProperties` and `UtilsJavaSE` are modified for iOS, and
  `BluetoothConnectionNotifierBase` has a fix for a race in BlueCove's shutdown.
* Deprecated Java APIs are replaced with their Java 5 equivalents, which MOE has: wrapper
  constructors such as `new Long(x)` became `Long.valueOf(x)`, `Class.newInstance()` became
  `getDeclaredConstructor().newInstance()`, and the WebStart-only `AccessController` code was
  removed.
  * The two `finalize()` methods that close leaked connections stay. Their replacement,
    `java.lang.ref.Cleaner`, needs Java 9 and is not in MOE.
* Every modified file says so in its header.
* `src/test` has BlueCove's tests from `bluecove/src/test` and `bluecove-tests`. Only deprecated APIs
  are replaced: wrapper constructors, `junit.framework.Assert`, and `Thread.stop()`, which throws on
  Java 20+.
