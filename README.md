# X39 Enlace · app Android de x39

> Construido sobre el [client-sdk-android de LiveKit](https://github.com/livekit/client-sdk-android) (Apache-2.0, commit 923ce1d0 del 16/09/2026). Los cambios al SDK se limitan a `RTCEngine.kt` y `SignalClient.kt`: sin servidores STUN por defecto; si el servidor propio no envía servidores ICE, no hay llamada. El README original del SDK está en `README.livekit.md`; su licencia y avisos, en `LICENSE` y `NOTICE`.

X39 Enlace reúne en una sola app Android llamadas, videollamadas y mensajes cifrados de extremo a extremo, un túnel WireGuard propio y billeteras de autocustodia de Bitcoin y de ICP (Internet Computer). Funciona sobre infraestructura propia, sin Google Play Services, sin Firebase y sin SDK de rastreo. Las claves de las llamadas se acuerdan con criptografía poscuántica (ML-KEM-1024 con ML-DSA-87). Cada versión se publica con su huella, su firma y su sello de tiempo, para que cualquiera la verifique antes de instalarla. Es la app hermana de [X39 Evidencia](https://github.com/x39matrix/x39-android) y lleva dentro el motor de billetera [x39-wallet](https://github.com/x39matrix/x39-wallet). Está pensada para quien necesita hablar y recibir bitcoin sin depender de intermediarios.

En la tienda aparece todavía como «x39 Comunicaciones»; el nombre X39 Enlace llegará con la próxima versión.

## Ediciones publicadas

La edición 47 se distribuye desde el repositorio F-Droid propio `https://fdroid.x39matrix.org/app/fdroid/repo` (huella del índice y del certificado de firma, SHA-256: `8d46f850509ebfd4778156195c14bb69719dd09f799a4fb661b940e7e2b22fbe`, CN=x39matrix). Las ediciones 46 (retirada el 31/12/2026) y 45 (retirada el 24/12/2026) ya no se distribuyen; siguen en la tabla como referencia para quien las tenga instaladas.

| Paquete | Nombre en tienda | Versión | Qué incluye | SHA-256 del APK |
|---|---|---|---|---|
| `org.x39matrix.llamadas` | x39 Comunicaciones | 1.0.9 (47) | llamadas, vídeo y mensajes cifrados, túnel, billeteras de Bitcoin y de ICP, enviar ubicación en el chat; sin módulos de minería | `41a2a4e92b482931c51617099fdb3fef0bf7e58908f80ddca81c8aeb239f8fcf` |
| `org.x39matrix.llamadas` | x39 Comunicaciones (retirada el 31/12/2026) | 1.0.8 (46) | llamadas, vídeo y mensajes cifrados, túnel, billetera Bitcoin; sin módulos de minería | `34f382f7a5b0d0645281502afd6e9c30af74cf72e84943bb409bc74369ba6225` |
| `org.x39matrix.llamadas.escritorio` | x39 (retirada el 24/12/2026) | 1.0.8-x39 (45) | lo anterior más telemetría de solo lectura del nodo Bitcoin y del pool propios | `02927c51c88a7a94fdd19338459fa916c3f4dd6a01139788a5ced080da8b1b26` |

Pruebas de existencia de cada APK, todas verificadas contra nuestro propio nodo Bitcoin Core:

- 47: OpenTimestamps, primer bloque 982430 (31/12/2026), `.ots` junto al APK en el repositorio F-Droid. Sello de tiempo cualificado (RFC 3161, ANF AC Qualified TSA, servicio cualificado conforme al Reglamento eIDAS de la UE) emitido el 01/01/2027, serie `0xC06323EB0829EB89354E288EDBB169`.
- 46 (retirada de la tienda el 31/12/2026): OpenTimestamps, primer bloque 975174 (09/11/2026). La prueba ya no se publica junto a la tienda; se conserva archivada.
- 45 (retirada de la tienda el 24/12/2026): OpenTimestamps por dos vías: el hash figura en `SHA256SUMS.txt`, sellado el 07/11/2026 (primer bloque 974899), y prueba directa del APK sellada el 09/11/2026 (bloque 975211). Estas pruebas ya no se publican junto a la tienda; se conservan archivadas.
- El `.tsr`, la cadena de certificados y el acta del sello cualificado de la 47 están en `https://fdroid.x39matrix.org/app/fdroid/sellos/`.
- Biblioteca nativa de la billetera Bitcoin en los APK 46 y 47 (`libx39wallet.so`, SHA-256): `244eaa581adbaa822f724c44f5922c627fb96a1488ceca4eaf4580f26bff5a43`.
- Bibliotecas nativas nuevas en el APK 47 (SHA-256): `libx39icp.so` `9e7e717617340719ff08053414f19a7da1ba51cfe37712cf9999a4d919b090e8`, `libx39icpllave.so` `34cdb642cb3ab8a09674f7fe8cc01093b99f4a40c18b309572d3cc06443b3af4`, `libx39hub.so` `c09e3d7ee8a454f9bca97f8034c6de1ca8c52c87a2990b8deb892bb985034fce`. Están en este repositorio ya compiladas (`sample-app/src/billetera/jniLibs/`); su código fuente en Rust todavía no es público.
- Procedencia del APK 47: sabor `general` (`assembleGeneralRelease`), compilado desde el commit «Edición 47 (1.0.9): billetera de ICP, enviar ubicación en el chat y módulo del HUB» de este repositorio.
- Procedencia del APK 46: sabor `general` (`assembleGeneralRelease`), compilado desde el commit `fdb8ccef` del repositorio de desarrollo (no público) más dos cambios que entonces estaban sin registrar: `sample-app/build.gradle` (sin el sufijo `.lab`) y `sample-app/src/general/java/io/livekit/android/sample/ExtraEscritorio.kt` (sin el panel del pool). Este repositorio los recoge desde el commit «Sabor general: paquete org.x39matrix.llamadas y sin panel del pool»; los commits anteriores no corresponden al APK 46 en esos dos ficheros.

## Verificar antes de instalar

```bash
sha256sum org.x39matrix.llamadas_47.apk                 # debe coincidir con la tabla
apksigner verify --print-certs org.x39matrix.llamadas_47.apk   # CN=x39matrix, SHA-256 8d46f850…
ots verify org.x39matrix.llamadas_47.apk.ots            # con un nodo Bitcoin propio, sin terceros
openssl ts -verify -data org.x39matrix.llamadas_47.apk -in org.x39matrix.llamadas_47.apk.tsr \
  -CAfile anf_root.pem -untrusted org.x39matrix.llamadas_47.apk.cadena.pem
```

Una huella correcta prueba que el fichero es el publicado; la firma, que lo firmó la clave de x39; los sellos, que existía en esa fecha. Ninguna de las tres prueba que el software sea seguro: eso solo lo da una auditoría independiente, que todavía no se ha hecho.

## Qué hay en este repositorio

| Carpeta | Contenido |
|---|---|
| `sample-app/` | la app de x39. El sabor `general` es la publicada como «x39 Comunicaciones» (`org.x39matrix.llamadas`): llamadas, mensajes, túnel y billetera, sin panel del pool. El sabor `escritorio` es la que se publicó como «x39» hasta el 24/12/2026 y añade la telemetría |
| `sample-app-common/` | código común heredado del ejemplo de LiveKit, adaptado |
| `livekit-android-sdk/`, `livekit-android-camerax/`, … | el SDK de LiveKit con los dos cambios descritos arriba |
| `protocol/` | el protocolo de LiveKit, como submódulo fijado a `v1.50.4` |
| `dist_web/` | la página de descarga pública y las plantillas de publicación |
| `firmar-y-empaquetar-x39.sh` | firma, verificación y empaquetado de una entrega (la contraseña se pide sin eco y no se guarda) |
| `docs/`, `RELEASE_NOTES.md`, `X39_RELEASE_AUDIT.json` | notas de versión y auditoría de entrega |

## Compilar

Requisitos: JDK 17, Android SDK y NDK `30.0.16248370`, Rust con los objetivos Android, y el repositorio hermano `x39-wallet` clonado al lado de este. Mientras `x39-chat` no esté publicado, hace falta también ese árbol al lado (`../x39-chat`).

```bash
git clone --recurse-submodules https://github.com/x39matrix/x39-enlace.git
git clone https://github.com/x39matrix/x39-wallet.git
cd x39-wallet && X39_MAINNET=1 ./android/build-native.sh --actualizar && cd ..
cd x39-enlace
X39_MAINNET=1 ./gradlew --no-daemon -Px39.mainnet=true :sample-app:assembleGeneralRelease     # edición 47
X39_MAINNET=1 ./gradlew --no-daemon -Px39.mainnet=true :sample-app:assembleEscritorioRelease  # sabor escritorio; hoy saldría con el código de versión 47, no 45
```

La edición 45 (retirada de la tienda el 24/12/2026) se compiló desde un commit anterior del repositorio de desarrollo (no público), cuando el código de versión era 45; con el `sample-app/build.gradle` de hoy (`versionCode 47`, sin valor propio para el sabor `escritorio`), ese sabor saldría con el código de versión 47.

La mensajería usa el módulo `x39-chat`, que todavía no está publicado; hasta que lo esté, la compilación completa requiere ese árbol al lado de este. Es el siguiente repositorio en salir. La firma de las entregas la hace el mantenedor con su propio almacén; los APK sin firmar no se publican.

## Transparencia

- **Privacidad.** El servidor nunca ve el contenido de las llamadas ni de los mensajes. Para conectar a dos personas ve lo que ve cualquier servidor (direcciones IP, horas y qué dos claves públicas se conectan): la app protege el contenido y no es una herramienta de anonimato en la red.
- **Revisión.** Cada entrega es verificable con su huella, su firma y sus sellos de tiempo. El módulo de comunicaciones no ha pasado todavía una auditoría externa: el acuerdo de clave ML-KEM-1024 autenticado con ML-DSA-87 y el cifrado AES-256-GCM son propiedades de la implementación pendientes de comprobación independiente.
- **Compilación reproducible.** La reproducción byte a byte por terceros está en curso; hoy se publican las huellas de cada entrega y de la biblioteca nativa.
- **Billetera.** De autocustodia: las claves no salen del dispositivo y nadie puede recuperarlas por el usuario.

## Licencia

Apache-2.0, la misma del SDK de LiveKit sobre el que se construye; véanse `LICENSE` y `NOTICE`. Las partes de x39 son © X39matrix. Contacto: security@x39matrix.org.

---

# X39 Enlace · x39 Android app

> Built on LiveKit's [client-sdk-android](https://github.com/livekit/client-sdk-android) (Apache-2.0, commit 923ce1d0 of 2026-09-16). Changes to the SDK are limited to `RTCEngine.kt` and `SignalClient.kt`: no default STUN servers; if our own server sends no ICE servers, the call does not happen. The SDK's original README is `README.livekit.md`; its license and notices are in `LICENSE` and `NOTICE`.

X39 Enlace brings end-to-end encrypted calls, video and messaging, a private WireGuard tunnel and non-custodial Bitcoin and ICP (Internet Computer) wallets together in one Android app. It runs on self-hosted infrastructure, with no Google Play Services, no Firebase and no tracking SDKs. Call keys are agreed with post-quantum cryptography (ML-KEM-1024 with ML-DSA-87). Every release ships with its hash, signature and timestamp, so anyone can verify it before installing. It is the sister app of [X39 Evidencia](https://github.com/x39matrix/x39-android) and embeds the [x39-wallet](https://github.com/x39matrix/x39-wallet) engine. It is built for people who need to talk and receive bitcoin without intermediaries.

In the store it still appears as "x39 Comunicaciones"; the name X39 Enlace arrives with the next version.

## Published editions

Edition 47 is distributed from our own F-Droid repository `https://fdroid.x39matrix.org/app/fdroid/repo` (index and signing-certificate fingerprint, SHA-256: `8d46f850509ebfd4778156195c14bb69719dd09f799a4fb661b940e7e2b22fbe`, CN=x39matrix). Editions 46 (withdrawn on 2026-12-31) and 45 (withdrawn on 2026-12-24) are no longer distributed; they stay in the table as a reference for anyone who has them installed.

| Package | Store name | Version | Contents | APK SHA-256 |
|---|---|---|---|---|
| `org.x39matrix.llamadas` | x39 Comunicaciones | 1.0.9 (47) | encrypted calls, video and messaging, tunnel, Bitcoin and ICP wallets, send location in chat; no mining modules | `41a2a4e92b482931c51617099fdb3fef0bf7e58908f80ddca81c8aeb239f8fcf` |
| `org.x39matrix.llamadas` | x39 Comunicaciones (withdrawn 2026-12-31) | 1.0.8 (46) | encrypted calls, video and messaging, tunnel, Bitcoin wallet; no mining modules | `34f382f7a5b0d0645281502afd6e9c30af74cf72e84943bb409bc74369ba6225` |
| `org.x39matrix.llamadas.escritorio` | x39 (withdrawn 2026-12-24) | 1.0.8-x39 (45) | the above plus read-only telemetry of our own Bitcoin node and pool | `02927c51c88a7a94fdd19338459fa916c3f4dd6a01139788a5ced080da8b1b26` |

Proofs of existence for each APK, all verified against our own Bitcoin Core node:

- 47: OpenTimestamps, first block 982430 (2026-12-31), `.ots` next to the APK in the F-Droid repository. Qualified time stamp (RFC 3161, ANF AC Qualified TSA, qualified service under the EU eIDAS Regulation) issued 2027-01-01, serial `0xC06323EB0829EB89354E288EDBB169`.
- 46 (withdrawn from the store on 2026-12-31): OpenTimestamps, first block 975174 (2026-11-09). The proof is no longer published alongside the store; it is kept archived.
- 45 (withdrawn from the store on 2026-12-24): OpenTimestamps in two ways: the hash is listed in `SHA256SUMS.txt` stamped 2026-11-07 (first block 974899), and a direct proof of the APK stamped 2026-11-09 (block 975211). These proofs are no longer published alongside the store; they are kept archived.
- The `.tsr` file, certificate chain and record of the qualified stamp of edition 47 are at `https://fdroid.x39matrix.org/app/fdroid/sellos/`.
- Native Bitcoin wallet library in APKs 46 and 47 (`libx39wallet.so`, SHA-256): `244eaa581adbaa822f724c44f5922c627fb96a1488ceca4eaf4580f26bff5a43`.
- New native libraries in APK 47 (SHA-256): `libx39icp.so` `9e7e717617340719ff08053414f19a7da1ba51cfe37712cf9999a4d919b090e8`, `libx39icpllave.so` `34cdb642cb3ab8a09674f7fe8cc01093b99f4a40c18b309572d3cc06443b3af4`, `libx39hub.so` `c09e3d7ee8a454f9bca97f8034c6de1ca8c52c87a2990b8deb892bb985034fce`. They are in this repository as prebuilt binaries (`sample-app/src/billetera/jniLibs/`); their Rust source code is not public yet.
- Provenance of APK 47: `general` flavor (`assembleGeneralRelease`), built from the commit "Edición 47 (1.0.9): billetera de ICP, enviar ubicación en el chat y módulo del HUB" of this repository.
- Provenance of APK 46: `general` flavor (`assembleGeneralRelease`), built from commit `fdb8ccef` of the development repository (not public) plus two changes that were not yet committed at the time: `sample-app/build.gradle` (without the `.lab` suffix) and `sample-app/src/general/java/io/livekit/android/sample/ExtraEscritorio.kt` (without the pool panel). This repository includes them from the commit "Sabor general: paquete org.x39matrix.llamadas y sin panel del pool" onward; earlier commits do not match APK 46 in those two files.

## Verify before installing

```bash
sha256sum org.x39matrix.llamadas_47.apk                 # must match the table
apksigner verify --print-certs org.x39matrix.llamadas_47.apk   # CN=x39matrix, SHA-256 8d46f850…
ots verify org.x39matrix.llamadas_47.apk.ots            # against your own Bitcoin node, no third parties
openssl ts -verify -data org.x39matrix.llamadas_47.apk -in org.x39matrix.llamadas_47.apk.tsr \
  -CAfile anf_root.pem -untrusted org.x39matrix.llamadas_47.apk.cadena.pem
```

A matching hash proves the file is the published one; the signature, that x39's key signed it; the stamps, that it existed on that date. None of the three proves the software is secure: only an independent audit does, and it has not happened yet.

## What is in this repository

| Folder | Contents |
|---|---|
| `sample-app/` | the x39 app. The `general` flavor is the one published as "x39 Comunicaciones" (`org.x39matrix.llamadas`): calls, messaging, tunnel and wallet, no pool panel. The `escritorio` flavor is the one that was published as "x39" until 2026-12-24 and adds telemetry |
| `sample-app-common/` | shared code inherited from the LiveKit sample, adapted |
| `livekit-android-sdk/`, `livekit-android-camerax/`, … | LiveKit's SDK with the two changes described above |
| `protocol/` | LiveKit's protocol, as a submodule pinned to `v1.50.4` |
| `dist_web/` | the public download page and publishing templates |
| `firmar-y-empaquetar-x39.sh` | signing, verification and packaging of a release (the password is read without echo and never stored) |
| `docs/`, `RELEASE_NOTES.md`, `X39_RELEASE_AUDIT.json` | release notes and release audit |

## Build

Requirements: JDK 17, Android SDK and NDK `30.0.16248370`, Rust with the Android targets, and the sibling repository `x39-wallet` cloned next to this one. While `x39-chat` is not published, that tree is also needed next to this one (`../x39-chat`).

```bash
git clone --recurse-submodules https://github.com/x39matrix/x39-enlace.git
git clone https://github.com/x39matrix/x39-wallet.git
cd x39-wallet && X39_MAINNET=1 ./android/build-native.sh --actualizar && cd ..
cd x39-enlace
X39_MAINNET=1 ./gradlew --no-daemon -Px39.mainnet=true :sample-app:assembleGeneralRelease     # edition 47
X39_MAINNET=1 ./gradlew --no-daemon -Px39.mainnet=true :sample-app:assembleEscritorioRelease  # escritorio flavor; today it would get version code 47, not 45
```

Edition 45 (withdrawn from the store on 2026-12-24) was built from an earlier commit of the development repository (not public), when the version code was 45; with today's `sample-app/build.gradle` (`versionCode 47`, with no value of its own for the `escritorio` flavor), that flavor would come out with version code 47.

Messaging uses the `x39-chat` module, which is not published yet; until it is, a complete build requires that tree next to this one. It is the next repository to be released. Releases are signed by the maintainer with his own keystore; unsigned APKs are never published.

## Transparency

- **Privacy.** The server never sees the content of calls or messages. To connect two people it sees what any server sees (IP addresses, times and which two public keys connect): the app protects the content and is not a network anonymity tool.
- **Review.** Every release can be verified with its hash, signature and timestamps. The communications module has not yet undergone an external audit: the ML-KEM-1024 key agreement authenticated with ML-DSA-87 and the AES-256-GCM encryption are properties of the implementation pending independent verification.
- **Reproducible builds.** Byte-for-byte reproduction by third parties is in progress; today we publish the hashes of each release and of the native library.
- **Wallet.** Non-custodial: keys never leave the device and nobody can recover them on the user's behalf.

## License

Apache-2.0, the same as the LiveKit SDK it is built on; see `LICENSE` and `NOTICE`. The x39 parts are © X39matrix. Contact: security@x39matrix.org.
