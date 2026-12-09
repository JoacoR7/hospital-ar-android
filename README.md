# Hospital AR — App móvil de realidad aumentada

## ¿Qué hace la app?

Hospital AR permite consultar la información de un paciente internado usando **realidad aumentada**. Cada cama tiene pegado un código QR. Un médico o enfermero apunta la cámara del celular a ese código y la app muestra, **sobre el QR y en el espacio real**, una tarjeta 3D con los datos del paciente que ocupa la cama.

La tarjeta no es un dibujo fijo sobre la pantalla: queda **anclada al papel**. Si el usuario se mueve alrededor de la cama, se acerca o se aleja, la tarjeta se ve en perspectiva y conserva su tamaño real, como si fuera un cartel físico apoyado sobre el código.

```
   Cama con QR            Cámara del celular               Pantalla
  ┌───────────┐         ┌───────────────────┐       ┌───────────────────────┐
  │  ▓▓ ▓ ▓▓  │ ──────▶ │ 1. Lee el QR      │       │   ┌───────────────┐   │
  │  ▓ ▓▓ ▓▓  │         │ 2. Calcula dónde  │ ────▶ │   │ Ana Pérez     │   │
  │  ▓▓ ▓ ▓▓  │         │    está en 3D     │       │   │ Signos vitales│   │
  └───────────┘         │ 3. Pide los datos │       │   └───────▲───────┘   │
                        │    al servidor    │       │       ▓▓ ▓ ▓▓ (QR)    │
                        └───────────────────┘       └───────────────────────┘
```

La app no guarda datos clínicos: los pide al servidor (`hospital-ar-backend`) cada vez que reconoce un QR, por lo que siempre muestra la información actualizada.

## Cómo funciona la realidad aumentada

El problema central es **ubicar un objeto virtual en el mundo real** y mantenerlo ahí mientras la cámara se mueve. La app lo resuelve combinando cuatro técnicas.

### 1. Seguimiento del mundo con ARCore

**ARCore** es la plataforma de realidad aumentada de Google. Analiza la imagen de la cámara junto con los sensores de movimiento del teléfono (acelerómetro y giroscopio) para saber en todo momento **dónde está el celular y hacia dónde apunta**. A esto se lo llama *seguimiento de 6 grados de libertad*: tres de posición y tres de rotación.

Gracias a esto, la app puede dejar un **ancla** (`Anchor`) en un punto del espacio. ARCore se encarga de que ese punto quede fijo en el mundo aunque el teléfono se mueva.

### 2. Lectura del QR

Sobre cada imagen de la cámara se busca un código QR con **ZXing**, una biblioteca de lectura de códigos. Si no lo encuentra en una imagen difícil (poca luz, ángulo pronunciado), prueba con el lector de **Google ML Kit**. El texto leído se envía al servidor para obtener la ficha del paciente.

### 3. Estimación de la pose del QR

Saber que hay un QR en la imagen no alcanza: hay que saber **dónde está en 3D y cómo está inclinado**. Para eso la app usa:

- **Las esquinas del QR en la imagen.** Los tres cuadrados grandes de las esquinas (patrones de búsqueda) y el patrón de alineación dan puntos de referencia fáciles de ubicar.
- **El tamaño real del código impreso.** Se configura en la app (10 cm por defecto). El servidor genera todos los QR con las mismas proporciones y márgenes, así que la app sabe exactamente dónde debería estar cada punto en un papel de ese tamaño.
- **La calibración de la cámara.** ARCore informa la distancia focal y el centro óptico de la cámara para cada imagen.

Con esos tres datos se resuelve un problema geométrico clásico de visión por computadora: a partir de cómo se ve un objeto de tamaño conocido, calcular su **posición y orientación** respecto de la cámara. El resultado indica dónde colocar la tarjeta y con qué inclinación.

### 4. Estabilización

Las mediciones de una sola imagen tienen ruido y, sin tratamiento, la tarjeta "temblaría". Para evitarlo:

- Se combina la información de varias imágenes seguidas (mediana temporal) y se descartan los saltos aislados.
- Los movimientos muy pequeños se ignoran; los movimientos sostenidos, como mover el papel, sí se siguen.
- Se mantiene **una sola ancla por cama**, que se ajusta suavemente en lugar de recrearse en cada imagen.
- Si el QR deja de verse por un instante (hasta 1,8 segundos), la tarjeta no desaparece.
- Si ARCore pierde el seguimiento del mundo pero el QR sigue visible, la tarjeta se ubica directamente con la posición del código en la imagen. Cuando ARCore se recupera, vuelve a usar el ancla.

### Dibujo de la escena

La imagen de la cámara y la tarjeta 3D se dibujan con **OpenGL ES**. La tarjeta es un plano con escala física, renderizado con la misma perspectiva que la cámara real, para que quede integrado con lo que el usuario ve.

## Qué ve cada perfil

Al iniciar sesión, la app muestra el usuario y su perfil. Pueden usarla médicos y enfermeros; el administrador trabaja sólo desde el panel web.

| | Médico | Enfermero |
|---|---|---|
| Resumen, signos vitales, patologías, evolución, tratamiento e indicaciones | Sí | Sí |
| Estudios positivos | Sí | No |
| Historia clínica y archivos adjuntos | Completa | Sólo notas de enfermería y archivos generales |
| Exportar la historia en PDF | Sí | No |

El filtrado lo hace el servidor: la app sólo recibe lo que el perfil puede ver. La app es de consulta; la carga de datos se hace desde el panel web.

## Uso

1. Escanear el QR completo, con buena iluminación.
2. Elegir un módulo en la barra inferior (resumen, signos vitales, tratamiento, etc.). **Anterior/Siguiente** recorre las páginas de la tarjeta 3D.
3. **Ver ficha** abre todos los módulos en una vista desplazable. **Actualizar** vuelve a consultar el servidor. **Nuevo QR** limpia la selección.
4. **Historia clínica y archivos** muestra las entradas de la historia y los archivos adjuntos (PDF, imágenes y texto), con zoom. **Historia en PDF** abre la exportación completa.

Si se enfoca el QR de otra cama, la tarjeta anterior se descarta y se carga la nueva. Si el servidor rechaza el código o no responde, la app muestra el error y no genera ninguna ficha.

## Seguridad y privacidad

- El QR **no contiene datos del paciente**: sólo un identificador que el servidor canjea por la ficha si el usuario tiene permiso.
- Las fichas y las credenciales se mantienen **sólo en memoria**. No se guardan en el teléfono ni se escriben en los registros del sistema.
- Los PDF se abren desde un archivo temporal privado que se elimina al cerrar el visor.
- La versión de distribución (`release`) exige conexión HTTPS y bloquea las capturas de pantalla. La versión de desarrollo las permite y acepta HTTP sólo dentro de la red local.
- En el modo de producción, el inicio de sesión se hace con el navegador del sistema contra un proveedor de identidad (OpenID Connect con PKCE), de modo que la app nunca ve la contraseña.

## Instalación

Requisitos: un teléfono compatible con ARCore, con Android 8 o posterior y Google Play Services para RA actualizado.

1. Generar el APK (ver [Compilación](#compilación)) e instalarlo copiándolo al teléfono o con `adb install -r Builds/HospitalAR-Kotlin.apk`.
2. Iniciar el backend según su README. El teléfono y la PC deben estar en la misma red.
3. Abrir **Hospital AR · Kotlin**, permitir el uso de la cámara y entrar en **Ajustes**.
4. Cargar la dirección del servidor, por ejemplo `http://192.168.1.6:8080/api/v1`, reemplazando la IP por la de la PC. Con el teléfono conectado por USB también se puede usar `adb reverse tcp:8080 tcp:8080` y la dirección `http://127.0.0.1:8080/api/v1`.
5. Cargar el **tamaño del lado del QR impreso, incluido su margen blanco** (10 cm por defecto). Usar el PNG o SVG descargado del panel web sin recortar el margen: de esta medida depende que la tarjeta tenga la escala correcta.
6. Guardar e ingresar con un usuario médico o enfermero, por ejemplo `medico.rivas` / `MedicoDemo-2026!` o `enfermero.luna` / `EnfermeroDemo-2026!`.

En el modo de producción, en lugar de usuario y contraseña se configura el proveedor de identidad (dirección HTTPS y el cliente `hospital-ar-mobile`) y se pulsa **Iniciar sesión**.

## Compilación

Se abre con Android Studio. Tecnologías: Kotlin 2.1, JDK 21 (también admite JDK 17), Gradle 8.14, Android SDK 36, ARCore, ZXing, ML Kit y OpenGL ES.

En PowerShell, con `JAVA_HOME` y el SDK de Android disponibles:

```powershell
.\build.ps1           # compila, prueba y copia el APK a Builds/HospitalAR-Kotlin.apk
.\build.ps1 -Install  # además lo instala en el celular conectado
```

Para generar la versión de distribución: `gradlew.bat :app:assembleRelease`. El APK resultante no está firmado; requiere una clave propia para distribuirlo.

## Pruebas

Las pruebas automáticas verifican el cálculo de la pose a partir de puntos conocidos, la detección de casos geométricos imposibles, la geometría de los QR generados por el servidor, la lectura de la ficha y las reglas de conexión segura.

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Con el backend en marcha también se puede probar la integración real:

```powershell
$env:HOSPITAL_AR_TEST_API='http://127.0.0.1:8080/api/v1'
.\gradlew.bat :app:testDebugUnitTest --rerun-tasks
```

El anclaje se valida en el teléfono: enfocar un QR impreso con la medida configurada, girar el celular, acercarse y alejarse, mover el papel, tapar el código y volver a mostrarlo. Comprobar también que otro QR carga otra cama y que un QR revocado muestra un error.
