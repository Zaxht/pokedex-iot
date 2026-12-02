# Enlace Pokédex ↔ Arduino, versión 1

## Canal BLE disponible en v0.12

`BleArduinoChannel` implementa el canal GATT de Android y `hardware/PokedexUnoR4` el firmware para UNO R4 WiFi. Consultar su README para pines y vinculación. Se conservan los mensajes de versión 1. La app exige vinculación Android y una lectura de característica protegida por cifrado antes de habilitar datos. El firmware permite nuevas vinculaciones mediante pulsación física y confirmación del código en LCD/USB y Android.

Servicio `6e400001-b5a3-f393-e0a9-e50e24dcca9e`; RX `6e400002-…` (write con respuesta), TX `6e400003-…` (notify) y comprobación cifrada `6e400004-…` (read, byte 1). Todas usan el mismo sufijo completo del servicio. Se fragmenta a 20 bytes para funcionar con MTU 23. El tiempo inicial permite hasta 90 segundos para vincular; una vez enviada una orden, el límite para recibir ACK sigue siendo cinco segundos. Solo hay un snapshot en vuelo; los cambios posteriores se agrupan en el último estado solicitado.

El nuevo mensaje opcional `joystick` contiene `v`, `session`, `seq`, `x`, `y` y `pressed`. X/Y son enteros 0–4095. La app lo muestra únicamente para una sesión y secuencia actuales, activa y confirmada. El dispositivo anuncia `display/buttons/knob=true`, `audio/leds=false`; no declara salidas físicas que no estén implementadas. La LCD conserva la privacidad de las fichas ocultas.

La validación por radio y las pruebas de hardware permanecen pendientes. La especificación de mensajes de UA2 se conserva para que el simulador y la placa compartan el modelo de datos.

La app coordina el estado. El Arduino aplica salidas y comunica acciones de sus entradas. El simulador ejecuta este mismo intercambio. El reconocimiento y la base de datos siguen en el PC; el Arduino no recibe credenciales de usuarios ni ejecuta el modelo.

## Código preparado

- `DeviceSnapshot`: ficha actual, datos visibles, LEDs, sonido, volumen, vista, petición de voz y actividad de la app.
- `DeviceSynchronizer`: sesión del enlace, secuencia, confirmaciones, eventos y comprobación de disponibilidad.
- `SimulatedArduinoTransport`: dispositivo virtual que aplica snapshots y devuelve ACK.
- `FramedArduinoTransport`: JSON UTF-8 delimitado por salto de línea, con reensamblado de paquetes, límite de 4096 bytes y rechazo de UTF-8 inválido.
- `ArduinoChannel`: interfaz para el canal Wi-Fi/BLE/USB que se elija. `write` debe preservar el orden y fragmentar según el límite del transporte; `open` entrega fragmentos arbitrarios y avisa al perder la conexión; `close` es idempotente. La apertura y escritura deben hacer su trabajo de E/S fuera del hilo de la interfaz, sin bloquearlo. Al reiniciarse la placa, el adaptador debe cerrar/reabrir el enlace para obtener una nueva sesión y reiniciar sus contadores.

`PokedexModel` conecta `BleArduinoChannel` mediante `FramedArduinoTransport`, con callbacks en el hilo principal. El canal solicita permisos, vincula el dispositivo elegido por el usuario y comprueba la característica cifrada antes de entregar datos. No reutiliza la clave de los usuarios del PC. El identificador `session` evita respuestas viejas: **no es una credencial de seguridad**.

## Mensajes

Cada objeto ocupa una línea terminada en LF; se admite CRLF. El límite de 4096 bytes es por mensaje, no por fragmento BLE. No se incluyen imágenes ni audio en base64. Un mensaje demasiado grande o UTF-8 inválido cierra el canal; un JSON, versión o evento no válido no ejecuta acciones.

1. El dispositivo anuncia sus capacidades al conectar:

```json
{"v":1,"type":"hello","capabilities":{"display":true,"audio":false,"leds":true,"buttons":true,"knob":true}}
```

Declarar solo componentes funcionales. `display` indica pantalla utilizable, no garantiza resolución o color; `audio` requiere poder reproducir la narración, no solamente emitir un pitido. Una capacidad ausente conserva la función equivalente en el celular. La app actual usa el parlante del celular; la reproducción física se implementará según el módulo elegido.

2. La app responde con un estado completo y una secuencia creciente:

```json
{"v":1,"type":"state","session":"identificador-del-enlace","seq":1,"state":{"pokemon":25,"revealed":true,"name":"Pikachu","description":"Pikachu. Tipo Eléctrico.","led":true,"sound":true,"volume":70,"notifications":1,"view":"entry","speech":0,"active":true}}
```

- `pokemon`: número 1–151 o `null`. `revealed=false` exige silueta/???; `name` y `description` van vacíos. Nunca revelar datos mediante la pantalla o la voz del Arduino.
- `led`: LED verde de actividad/manual. `notifications>0`: LED amarillo intermitente; cero: apagado.
- `sound`: habilitación del parlante. `volume`: entero 0–100; la perilla física debe normalizar su lectura a ese rango.
- `view`: `collection`, `entry`, `scan`, `friends` o `settings`; una pantalla limitada puede mostrar solo el estado y la especie seleccionada.
- `speech`: cero detiene/limpia la narración. Un valor positivo distinto del último ejecutado solicita una narración, únicamente con `revealed`, `sound` y `active` verdaderos. Recordar el último valor: reenviar un estado o un latido no vuelve a hablar. Cada reconexión empieza sin voz pendiente.
- `active=false`: detener audio y no aceptar acciones de botones. Al cerrar sesión, la app envía una ficha vacía y LEDs apagados. Si se pierde el enlace, aplicar también un límite local de inactividad para detener audio y marcar la pantalla sin conexión.

El firmware debe validar el mensaje, aplicar solo las funciones soportadas y confirmar después, no antes. Mantener el orden de las secuencias y no aplicar snapshots anteriores al último aceptado.

3. Confirmación del estado aplicado:

```json
{"v":1,"type":"ack","session":"identificador-del-enlace","seq":1}
```

Un ACK confirma la aplicación del snapshot a las capacidades anunciadas; no demuestra que un parlante esté produciendo sonido ni que un LED averiado ilumine. La app ignora ACK de otra sesión o de una secuencia anterior. Comprueba el enlace aproximadamente cada dos segundos en primer plano y deja de presentar salidas como confirmadas tras cinco segundos sin ACK. El firmware debe impedir que los latidos reproduzcan de nuevo audio o generen eventos de botones.

4. Una pulsación o lectura física produce un evento:

```json
{"v":1,"type":"input","session":"identificador-del-enlace","seq":1,"event":1,"action":"NEXT","value":0}
```

`seq` identifica el último estado aplicado; `event` es un contador creciente de acciones dentro de la conexión. La app ignora eventos repetidos, antiguos, sin estado confirmado o mientras esté inactiva. Tras procesar el evento, envía otro snapshot que el dispositivo aplica y confirma. Recibir un estado no debe generar otro evento de entrada: así se evita un bucle de eco.

| Acción | Valor | Efecto |
| --- | --- | --- |
| `NEXT` / `PREVIOUS` | 0 | Cambia la ficha dentro de 1–151, sin registrar encuentros. |
| `SCAN` | 0 | Abre el visor del celular en primer plano. |
| `FRIENDS` | 0 | Abre solicitudes; no acepta ninguna automáticamente. |
| `SPEAK` | 0 | Solicita narrar la especie visible si fue descubierta y el sonido está habilitado. |
| `LED` | 0 o 1 | Cambia el LED verde y su control en la app. |
| `SOUND` | 0 o 1 | Silencia o habilita ambas salidas. |
| `VOLUME` | 0–100 | Lectura normalizada de la perilla; actualiza el volumen de la app. |

Filtrar rebotes de botones en el firmware y enviar la perilla solo cuando cambie su valor normalizado, con una frecuencia limitada. La interfaz de la app utiliza el mismo formato.

## Validación física pendiente

1. Seguir el montaje de la LCD NDS1602A V2 paralela descrito en `PokedexUnoR4/MONTAJE_PROTOBOARD.md`. La placa corresponde al diseño UNO R4 WiFi; el módulo ESP32-S3 actúa como radio.
2. Cargar el sketch en la placa y comprobar contraste, lectura de ejes y pulsador. El firmware anuncia solo LCD, botones y control de volumen; la voz sigue en el celular.
3. Validar vinculación, rechazo de códigos distintos, enlace cifrado y reconexión después de reiniciar la placa.
4. Validar ida y vuelta, rebotes, eventos simultáneos, límites de volumen, pérdida de enlace, cancelación manual, privacidad de fichas ocultas y ausencia de repeticiones de voz en dos celulares físicos.
