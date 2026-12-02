# Pokédex física: UNO R4 WiFi, joystick y LCD

La foto cercana corresponde al diseño de una **UNO R4 WiFi o placa compatible**, con RA4M1, matriz 12×8 y módulo ESP32-S3-MINI-1. El programa se carga en el RA4M1 con la opción **Arduino UNO R4 WiFi**. ArduinoBLE utiliza el módulo ESP32 como radio. No seleccionar «ESP32S3 Dev Module» ni reemplazar el firmware del puente ESP32 para cargar este sketch.

La foto posterior confirma una **NDS1602A V2, LCD paralela de 16 pines y 16×2**, sin adaptador I²C. Este programa usa la interfaz paralela en modo de cuatro bits.

**Montaje con la protoboard:** seguir [MONTAJE_PROTOBOARD.md](MONTAJE_PROTOBOARD.md), que asigna un agujero a cada cable y coloca la resistencia de retroiluminación entre dos filas diferentes. Las conexiones siguientes describen las mismas señales, no sustituyen ese recorrido físico.

## 1. Conectar el joystick

Desconectar el USB antes de colocar cables. Usar los conectores con etiquetas de la placa, no inferir alimentación por los colores de la expansión.

- Joystick GND → GND de la UNO R4.
- Joystick +5V/VCC → 5V de la UNO R4.
- Joystick VRx → A0.
- Joystick VRy → A1.
- Joystick SW → D2.

El programa activa `INPUT_PULLUP` en D2: el pulsador conecta a tierra al presionarlo. No añadir una resistencia externa para SW. La lectura se configura a 12 bits, de 0 a 4095. Estos pines y la alimentación son para la **UNO R4**, cuyos GPIO funcionan a 5 V; no trasladar este cableado a una placa ESP32 independiente de 3,3 V.

## 2. Conectar la LCD paralela

Seguir la numeración y las etiquetas impresas de la LCD. No determinar pin 1 solo por cómo está orientada la foto.

- LCD 1 VSS → GND.
- LCD 2 VDD → 5V.
- LCD 3 V0/VO → cursor central de un potenciómetro de contraste de 10 kΩ, con extremos en 5V y GND.
- LCD 4 RS → D8.
- LCD 5 R/W → GND (solo escritura).
- LCD 6 E → D9.
- LCD 7–10 (D0–D3) → sin conectar.
- LCD 11 D4 → D4 de la UNO.
- LCD 12 D5 → D5 de la UNO.
- LCD 13 D6 → D6 de la UNO.
- LCD 14 D7 → D7 de la UNO.
- LCD 15 A/+ → 5V **a través de una resistencia de 10 kΩ** para la primera prueba con los materiales disponibles (luz muy tenue; 330 Ω era la propuesta inicial para más brillo), tras verificar la polaridad de la retroiluminación.
- LCD 16 K/− → GND.

El potenciómetro de contraste no se distingue en la foto. Para la primera prueba con lo disponible, el plano de protoboard conecta temporalmente V0 a GND (contraste máximo). No dejar V0 flotante. Si solo aparecen bloques, revisar la carga del programa y los seis cables RS/E/D4–D7; un potenciómetro de 10 kΩ permite ajustar el contraste. No conectar la retroiluminación a un GPIO.

La referencia de Arduino para LCD usa otra asignación de pines. **Para este sketch se usan los pines de esta guía**, que coinciden con `LiquidCrystal lcd(8, 9, 4, 5, 6, 7)`.

## 3. Cargar el programa

En Arduino IDE instalar estas versiones (las usadas para la compilación del proyecto):

- Paquete **Arduino Renesas UNO R4 Boards 1.6.0**.
- Biblioteca **ArduinoBLE 2.1.1**.
- Biblioteca **LiquidCrystal 1.0.7**.
- Biblioteca **ArduinoJson 7.4.3**.

Abrir `PokedexUnoR4.ino`, seleccionar **Arduino UNO R4 WiFi** y el puerto de la placa, y cargar. El archivo `BondStore.h` debe permanecer en la misma carpeta. No se ha cargado el programa en una placa desde este equipo.

Si `BLE.begin()` falla, comprobar la versión del firmware de conectividad con las herramientas oficiales de UNO R4. ArduinoBLE requiere firmware ESP32-S3 **0.2.0 o posterior**. No utilizar un borrado general de ESP32 ni cambiar sus pines de arranque como solución.

El programa no espera a que se abra el monitor serie. El monitor a **115200 baudios** muestra errores y el código de comparación durante la vinculación, sin imprimir las claves BLE. Si no hay pantalla funcional todavía, el código también se puede consultar por USB para probar el joystick.

Para recompilar desde este repositorio con las herramientas locales preparadas:

```powershell
.\tools\Build-UnoR4.ps1
```

La utilidad requiere el Arduino CLI y el archivo de configuración locales. Usa una unión de directorio bajo `.local/gcc` para evitar el límite de rutas del compilador GCC en Windows. Las herramientas y los binarios de compilación están excluidos de Git.

## 4. Instalar la app y vincular por BLE

La app es la versión **0.12.0**. Puede probarse el enlace sin iniciar sesión en el PC:

1. Abrir el engranaje de la pantalla de acceso y bajar a **Pokédex por Bluetooth**. Con sesión iniciada: Ajustes → Dispositivo → desactivar Simular Arduino.
2. Mantener pulsado el joystick durante tres segundos y soltar. La LCD indica una ventana de vinculación de 60 segundos.
3. En la app, pulsar **Buscar Pokédex** y conceder Dispositivos cercanos. En Android 8–11 se necesita permiso de ubicación y el servicio Ubicación activado para buscar BLE.
4. Seleccionar **Pokedex-R4**. No hay PIN fijo ni se escribe una clave en el código.
5. Comparar los seis dígitos del aviso de Android con la LCD (o monitor USB). Solo si coinciden, confirmar en Android y dar una nueva pulsación al joystick. Si no coinciden, cancelar. El firmware rechaza la vinculación al agotarse el tiempo.
6. Comprobar que la app indica conexión BLE y muestra X, Y y el estado del botón. Mover el control Volumen de la app: el valor debe aparecer en la LCD después de la confirmación del dispositivo.
7. Para navegar por las fichas, iniciar sesión en el servidor PC existente. Los botones físicos no navegan por la colección antes del login.

Hay espacio persistente para cuatro vínculos BLE. Las claves de enlace están en EEPROM; no son las credenciales de usuarios del PC. El almacenamiento no está protegido contra acceso físico. No hay todavía una pantalla para borrar esos vínculos. Si se borra la memoria de la placa, también habrá que olvidar su vínculo en los ajustes Bluetooth de Android y volver a vincular. No se borran vínculos automáticamente al fallar una conexión.

## 5. Comportamiento del joystick y la LCD

- Derecha/izquierda: siguiente/anterior Pokémon. Volver al centro entre acciones.
- Arriba/abajo: volumen +5/−5. El audio sigue saliendo del celular.
- Pulsación corta, con sesión iniciada: abrir el escáner del celular.
- Pulsación de tres segundos, sin enlace cifrado: habilitar un nuevo vínculo.
- LCD: número y nombre de la especie visible, o `???` si todavía está oculta; segunda línea con volumen y estado BLE. No presenta imágenes ni reproduce audio.

Las direcciones dependen de la orientación del módulo. Probar el joystick suelto sobre la mesa antes de fijarlo a una carcasa. Las lecturas se muestrean cada 250 ms y se transmiten cuando cambian lo suficiente o cambia el botón. El centro tiene una zona muerta para evitar navegación involuntaria.

La app transmite el estado más reciente, espera su confirmación y agrupa cambios rápidos del volumen. La conexión lleva fragmentos de 20 bytes con escritura confirmada; no depende de negociar un MTU grande. La app reconstruye el JSON y rechaza mensajes sobredimensionados o UTF-8 inválido.

Si se pierde el enlace involuntariamente, la app intenta volver a conectarse cinco veces con esperas de 2, 4, 6, 8 y 10 segundos. Desconectar manualmente cancela los intentos. En segundo plano se detienen búsqueda, reintentos y comprobaciones periódicas. La placa termina una conexión sin estados durante seis segundos. Al volver al primer plano, la app puede recuperar el dispositivo seleccionado. Tras reconectar se envía el estado actual sin repetir una narración antigua.

## 6. Prueba física pendiente

Marcar estos puntos únicamente después de realizarlos con la placa y un teléfono:

- Compilar y cargar el sketch en la placa correcta; ver texto legible en la LCD.
- Vincular comparando y confirmando el código en ambos extremos. Rechazar un intento para comprobar que no habilita órdenes.
- Ver X/Y y el botón en la app; confirmar que el centro no genera acciones repetidas.
- Cambiar el volumen desde Android y verlo en la LCD.
- Con sesión iniciada, mover izquierda/derecha y comprobar que ambas pantallas cambian de ficha sin revelar especies ocultas.
- Apagar y encender la placa; comprobar recuperación del vínculo y nueva sesión.
- Desconectar manualmente y comprobar que no se reconecta sola.
- Apagar Bluetooth, denegar permisos y agotar los reintentos; revisar los mensajes.
- Probar en un segundo Android y registrar versiones y resultado.

Compilar o aprobar pruebas JVM no demuestra radio, cableado, contraste, consumo ni emparejamiento físico. Esta fase agrega BLE y los periféricos; todavía falta el almacenamiento de lecturas sin conexión y su sincronización al PC exigidos por la evaluación completa.

## Referencias

- [UNO R4 WiFi: arquitectura y niveles eléctricos](https://docs.arduino.cc/hardware/uno-r4-wifi/).
- [ArduinoBLE y versiones del firmware de conectividad](https://github.com/arduino-libraries/ArduinoBLE).
- [Ejemplo oficial de enlace cifrado y confirmación física](https://github.com/arduino-libraries/ArduinoBLE/blob/master/examples/Peripheral/EncryptedBatteryMonitor/EncryptedBatteryMonitor.ino).
- [LCD de caracteres: señales y contraste](https://docs.arduino.cc/learn/electronics/lcd-displays/).
- [Permisos Bluetooth en Android](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions).
