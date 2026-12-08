# Hospital AR para Android — Kotlin + ARCore

Aplicación Android nativa independiente de `hospital-ar-unity`. Usa la cámara de ARCore para leer los QR generados por el administrador, consulta el backend Spring Boot y muestra la ficha clínica en un plano 3D sobre el código. No incluye pacientes precargados, repositorio demo ni controles de simulación.

## Instalar y usar

El APK de desarrollo se genera en **`Builds/HospitalAR-Kotlin.apk`** al ejecutar `build.ps1`. Los APK no se guardan en Git. Puede coexistir con la app Unity: su identificador es `com.hospitalar.android.debug`.

1. Instalar el APK en un teléfono compatible con ARCore, con Android 8 o posterior y Google Play Services para RA actualizado. Se puede copiar al celular o ejecutar `adb install -r Builds/HospitalAR-Kotlin.apk` con la depuración USB autorizada.
2. Iniciar el backend existente con su configuración habitual. El backend debe escuchar en una interfaz accesible desde el teléfono. Para el backend local del repositorio, iniciar `hospital-ar-backend` según su README.
3. Abrir **Hospital AR · Kotlin**, permitir la cámara y entrar en **Ajustes**.
4. Configurar la URL completa de la API, por ejemplo `http://192.168.1.6:8080/api/v1`, reemplazando la IP por la de la PC. El teléfono y la PC deben poder comunicarse por la misma red; `localhost` en el teléfono apunta al propio teléfono. Con USB se puede usar `adb reverse tcp:8080 tcp:8080` y la URL `http://127.0.0.1:8080/api/v1`.
5. Configurar el lado físico del QR **incluido todo su margen blanco**. El valor inicial es **10 cm**. Usar el PNG o SVG descargado del administrador, sin recortar el margen.
6. Guardar e ingresar con un usuario **Médico** o **Enfermero** (por ejemplo `medico.rivas` / `MedicoDemo-2026!` o `enfermero.luna` / `EnfermeroDemo-2026!`). El administrador no puede usar la app. El encabezado muestra el usuario y su perfil, y **Salir** cierra la sesión. Después enfocar el QR completo con buena iluminación. La app envía `POST /api/v1/qr-scans` con `{"qrPublicId":"hospitalar://bed/…"}`. Los datos visibles provienen de esa respuesta.
7. Elegir un módulo en la barra inferior. **Anterior/Siguiente** recorre las páginas de la tarjeta 3D. **Ver ficha** abre todos los módulos en una vista nativa desplazable. **Actualizar** vuelve a consultar el servidor. **Nuevo QR** borra la selección actual.
8. Pulsar **Historia clínica y archivos** para consultar las entradas y los adjuntos actuales del paciente en el servidor. **Historia en PDF** abre la exportación; cada archivo tiene su botón **Ver**. El visor interno muestra PDF página a página, imágenes JPG/PNG y texto UTF-8. Usar **+ / −** para ampliar imágenes o PDF y desplazarse para leer.

Sin proveedor OIDC configurado, la app pide usuario y contraseña del backend local (`POST /api/v1/auth/login`), pensado para la demo en una red privada. El token se guarda sólo en memoria; reiniciar el backend obliga a ingresar de nuevo. No se genera una ficha si el servidor no responde o rechaza el QR.

Con el perfil Enfermero la tarjeta no muestra **Estudios positivos**, el servidor no envía las notas médicas ni los estudios adjuntos y no aparece **Historia en PDF**. La app es de consulta: los signos vitales y las notas de enfermería se cargan desde el panel web.

## Backend con autenticación

En Ajustes, configurar el issuer HTTPS del proveedor OIDC y el cliente público **`hospital-ar-mobile`**. Pulsar **Iniciar sesión**. El flujo usa el navegador del sistema, Authorization Code + PKCE y AppAuth; con OIDC la app no pide contraseñas. Después del login la app consulta `/me` y sólo habilita la sesión para Médico o Enfermero.

El redirect es **`hospitalar://oauth2redirect`**, ya declarado en `hospital-ar-infrastructure/keycloak/realm-hospital-ar.json`. Si Unity y esta app están instaladas y Android pregunta con qué aplicación abrir el retorno, elegir la app Kotlin.

Los tokens se mantienen sólo en memoria y se renuevan antes de consultar la API. Al finalizar el proceso hay que iniciar sesión otra vez. **Cerrar sesión** elimina el estado de autenticación de esta app; no cierra la sesión del navegador en el proveedor. Cambiar de API, issuer o cliente elimina la sesión anterior.

El APK de desarrollo acepta HTTP sólo para loopback y direcciones IPv4 privadas, mediante una validación adicional del cliente. La variante `release` exige HTTPS. Las fichas y tokens no se guardan en disco ni se escriben en logs. Los PDF se abren usando un archivo temporal en la caché privada de la app, eliminado al cerrar el visor; los originales permanecen en la base del servidor. El APK de desarrollo permite capturas y grabaciones de pantalla para presentar el trabajo; la variante `release` las bloquea mediante `FLAG_SECURE`, también en los visores de archivos.

## Qué implementa la realidad aumentada

- ARCore administra la cámara y el seguimiento espacial. La imagen se muestra mediante OpenGL ES.
- ZXing decodifica el QR sobre la imagen CPU de ARCore, con el lector de Google ML Kit incluido en el APK como alternativa para las capturas difíciles. No se necesita descargar un modelo después de instalar. La lectura y la consulta del QR funcionan aunque ARCore aún no haya establecido el seguimiento espacial; la app avisa con un mensaje al reconocerlo.
- Cada observación usada para colocar la tarjeta conserva la calibración y la pose física de la cámara de **ese mismo fotograma**. Los fallos de imagen y procesamiento se muestran en pantalla.
- La posición del QR se estima con sus tres patrones de búsqueda y su patrón de alineación. La geometría de referencia se reconstruye con el mismo escritor y dimensiones que usa `QrImageService` en el backend, para contemplar las distintas versiones de QR y sus márgenes.
- El plano de la tarjeta conserva un único `Anchor` de ARCore por cama. Las observaciones actualizan suavemente su posición relativa, incluso al mover el papel, sin destruir y recrear el ancla en cada captura. La tarjeta tiene escala física y perspectiva; no sigue a la pantalla ni cambia de tamaño para entrar en ella.
- El seguimiento prefiere las cuatro esquinas de un mismo detector y estabiliza las poses con una mediana temporal, rechazo de saltos aislados y un margen de quietud para posición e inclinación. Las variaciones pequeñas no desplazan la tarjeta; los movimientos persistentes sí se siguen. El filtro se reinicia al cambiar de cama o recuperar el QR después de una pérdida prolongada.
- Las pérdidas de lectura de hasta 1,8 segundos no ocultan la tarjeta. Una lectura válida renueva ese margen aunque la estimación geométrica puntual sea ruidosa. Si ARCore pierde el seguimiento mundial pero el QR sigue visible, el plano se representa directamente con la posición óptica del marcador y la calibración de la imagen CPU. Esto evita ocultarlo ante pérdidas cortas de ARCore, por ejemplo al enfocar un monitor. El retorno al ancla espera 1,5 segundos de seguimiento estable para evitar alternar continuamente entre ambos métodos. La ficha se conserva para recuperar el mismo módulo al reenfocar.
- Los QR de otra cama descartan la tarjeta anterior y las respuestas HTTP pendientes. Los errores 401, 403, 404 y 429 se muestran sin reemplazarlos por datos ficticios.

La estimación utiliza los patrones de búsqueda/alineación de ZXing o las cuatro esquinas detectadas por ML Kit, teniendo en cuenta el margen blanco de la imagen generada por el backend. No utiliza raycasts sobre superficies arbitrarias para colocar una ficha cuando no se puede determinar el plano del QR.

## Abrir y compilar

Abrir esta carpeta con Android Studio. Herramientas usadas: JDK 21 (también admite JDK 17), Gradle 8.14.3, Android Gradle Plugin 8.10.1, Kotlin 2.1.20 y Android SDK 36. Se incluyen los wrappers para Windows y Unix. Android Studio puede configurar la ruta del SDK en `local.properties`.

En PowerShell, con `JAVA_HOME` y el SDK disponibles:

```powershell
.\build.ps1
# Para compilar, comprobar e instalar en un único celular conectado:
.\build.ps1 -Install
```

O ejecutar directamente:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

El APK original se genera en `app/build/outputs/apk/debug/app-debug.apk`. `build.ps1` también lo copia a `Builds/HospitalAR-Kotlin.apk`. Para generar la variante HTTPS: `gradlew.bat :app:assembleRelease`; su APK se genera sin firmar y requiere una clave propia para distribuirlo.

## Arquitectura

El código sigue las mismas capas que el backend:

- `data/dto`: una clase por respuesta o pedido del servidor, con sufijo `DTO` y los mismos nombres de campo que el JSON (`desdeJson` / `aJson`).
- `data/dto/adapter`: convierten un DTO en el modelo que usa la pantalla (`BaseAdapter.aModelo`).
- `data/model`: modelos de pantalla (`ClinicalRecord`, `PatientHistory`, `UserProfile`…).
- `service`: un servicio por recurso (`QrScanService`, `AuthService`, `PatientRecordService`) sobre un `HttpClient` común que traduce los errores HTTP a `ErrorServiceException`.
- `error`, `util`, `security`: errores, validación de la URL de la API y sesión (local u OIDC).
- `ui` y `ar`: pantallas y realidad aumentada; no arman pedidos HTTP ni leen JSON.

Los métodos nuevos llevan nombres en español; los nombres de campos siguen el contrato del backend.

## Verificación

Las pruebas cubren la recuperación de escala/pose con puntos calibrados, la detección de geometría degenerada, las referencias de los QR del servidor, los siete módulos del DTO, camas sin paciente y la política de URLs. `LiveBackendTest` consulta por HTTP una instancia real de Spring Boot cuando se configura `HOSPITAL_AR_TEST_API`; usa el QR de la cama inicial del perfil local y comprueba también un QR inexistente.

```powershell
$env:HOSPITAL_AR_TEST_API='http://127.0.0.1:8080/api/v1'
.\gradlew.bat :app:testDebugUnitTest --rerun-tasks
```

La compilación y las pruebas de servidor no reemplazan la comprobación en teléfono. Para validar el anclaje: enfocar un QR impreso con la medida configurada, trasladar y girar el celular, acercarse y alejarse, mover el papel, tapar el QR y volver a mostrarlo. Comprobar también que otro QR carga otra cama, que un QR revocado muestra error y que no se pierde información al recorrer páginas largas.

El proyecto original está destinado a un trabajo académico con datos ficticios. Esta implementación conserva ese alcance.
