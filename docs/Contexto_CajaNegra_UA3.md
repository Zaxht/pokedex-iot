# CajaNegra en el portal INACAP

Revisión de los recursos de la Unidad 3 del curso TI3042 en el portal INACAP. Las actividades descritas son requisitos de las guías; no se registran como experimentos realizados.

## Recursos revisados

- [CajaNegra BLE](https://aai.inacap.cl/mod/resource/view.php?id=2439571): sketch para Arduino UNO R4 WiFi, ArduinoBLE y la matriz LED 12×8 integrada.
- [Guía CajaNegra: envío desde Android](https://aai.inacap.cl/mod/resource/view.php?id=2439573): descubrir el comportamiento mediante entradas y salidas, registrar experimentos y después implementar el receptor.
- [MiCaja BLE](https://aai.inacap.cl/mod/resource/view.php?id=2461536): plantilla de recepción que debe completar el estudiante.
- [AppBase CajaNegra Android](https://aai.inacap.cl/mod/resource/view.php?id=2461713): archivos base Kotlin; el ZIP no es por sí solo un proyecto Gradle completo.
- [Guía Arduino envía / Android recibe](https://aai.inacap.cl/mod/resource/view.php?id=2503389) y [CajaEmisora BLE](https://aai.inacap.cl/mod/resource/view.php?id=2503391): recepción de telemetría y rechazo de mensajes incorrectos.
- [Protocolo.kt resuelto](https://aai.inacap.cl/mod/resource/view.php?id=2503461): implementación de referencia que indica adaptar comandos, tipos y rangos al proyecto.

## Qué significa CajaNegra en esta asignatura

Es un ejercicio concreto con firmware preparado por el docente. Primero se predice una salida, se envía una trama desde Android, se observa la matriz LED o la respuesta del receptor y se registra el resultado. Después se abre la implementación y se adapta el protocolo. No se refiere a una carcasa física.

El laboratorio inicial usa una trama de cuatro bytes:

`[0xA5, comando, valor, comando XOR valor]`

Servicio BLE: `19b10000-e8f2-537e-4f6c-d104768a1214`.
Característica de escritura: `19b10001-e8f2-537e-4f6c-d104768a1214`.

El receptor valida longitud, cabecera, checksum y comando/valor antes de ejecutar la acción. Por ejemplo, `A5 01 01 00` pide mostrar la sonrisa; `A5 02 03 01` pide tres parpadeos. El XOR detecta ciertas alteraciones; no cifra ni autentica el enlace.

La segunda guía añade notificaciones en `19b10002-e8f2-537e-4f6c-d104768a1214`: tipo `0x10` para A0 escalado a un byte y `0x11` para un contador. El emisor introduce deliberadamente un checksum incorrecto cada seis envíos para comprobar el rechazo en Android. Las bitácoras, predicciones y verificaciones deben completarse con observaciones reales.

## Relación con la Pokédex actual

La versión BLE local 0.12.0 usa UUID `6e400001…`, JSON delimitado por salto de línea, confirmaciones de estado y vinculación cifrada. **No es compatible directamente con los sketches ni con la app base de CajaNegra.** Compilar la Pokédex o aprobar sus pruebas JVM no demuestra que se hayan realizado esos laboratorios.

Las guías contemplan adaptar comandos, tipos y rangos al proyecto. Para la evaluación se debe documentar el protocolo elegido y justificar su correspondencia con las actividades; no se puede asumir que cualquier formato alternativo satisface un requisito específico del docente. La validación física y la bitácora siguen pendientes.

El joystick proporciona entradas A0/A1 y botón, y la LCD es una salida local. El primer ensayo de CajaNegra puede ejecutarse con la matriz integrada, antes de terminar el cableado externo. Después se debe volver a cargar el firmware correspondiente a la app que se va a probar: no mezclar CajaNegra con la APK de Pokédex esperando que sus protocolos coincidan.
