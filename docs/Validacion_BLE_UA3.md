# Validación de la integración BLE — v0.12.0

Fecha: 1 de diciembre de 2026. Resultado: compilación Android y firmware correctas, 38 pruebas JVM aprobadas, sin fallos, errores ni casos omitidos. Android Lint terminó con cero errores y 19 advertencias. Esta evidencia no sustituye pruebas con hardware.

## Comprobaciones ejecutadas

- `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug`, con JDK 17 y Android SDK 35. La ejecución final terminó con `BUILD SUCCESSFUL`.
- Las seis pruebas nuevas cubren fragmentación BLE con UTF-8, límite de cola y limpieza, cinco reintentos, agrupación de cambios rápidos, validación de lecturas y tiempo de vinculación. Las pruebas existentes cubren, entre otros casos, ACK antiguos, pérdida del enlace y 1000 ciclos del dispositivo **simulado**.
- `tools/Build-UnoR4.ps1`, para `arduino:renesas_uno:unor4wifi`, core 1.6.0, ArduinoBLE 2.1.1, LiquidCrystal 1.0.7 y ArduinoJson 7.4.3. Resultado: 103724 bytes de programa (39 %) y 16024 bytes de variables globales (48 %).
- `git diff --check`, sin errores de espacios.

Las advertencias de Lint incluyen atributos disponibles solo en Android reciente, recomendaciones de estilo y mantenimiento de dependencias. El soporte de Android anterior utiliza permisos y llamadas GATT alternativos. No se modificó ni volvió a probar el servidor en esta ejecución.

## Archivos locales generados

- `artifacts/Pokedex-0.12.0-BLE.apk`: APK de depuración para pruebas, Android 8 o posterior.
- `artifacts/Pokedex-UNO-R4-BLE.zip`: sketch, código para guardar vínculos BLE y guía de cableado; no contiene claves de dispositivos.
- `artifacts/ble-validation/summary.json`: resultados, versiones y hashes SHA-256.
- `artifacts/ble-validation/junit/`: resultados de las nueve suites.
- `artifacts/ble-validation/lint-results-debug.xml` y `ble-build.log`: detalle de Lint y compilación final.

Los artefactos están excluidos de Git. Las evidencias de UA2 en `docs/evidencia` se conservan como registro histórico, sin sustituirlas con resultados de otro alcance.

## Pendiente en equipos reales

No había teléfonos ADB ni puertos serie detectables al comprobar USB. No se cargó el firmware ni se ejecutó la APK en un teléfono durante esta validación. La fotografía posterior confirmó una NDS1602A V2 paralela de 16 pines; se añadió el [montaje con coordenadas de protoboard](../hardware/PokedexUnoR4/MONTAJE_PROTOBOARD.md). La identificación visual no sustituye la prueba física.

También se revisaron los recursos del portal INACAP: [CajaNegra y su relación con este protocolo](Contexto_CajaNegra_UA3.md). Sus laboratorios usan otro formato de mensajes y UUID; los resultados de las pruebas de Pokédex no certifican esos ejercicios.

Seguir [la guía de montaje y vinculación](../hardware/PokedexUnoR4/README.md) para comprobar entradas, pantalla, comparación de código, reinicio de placa, reconexión y cancelación manual en dos Android. Consumo, alcance, latencia por radio y compatibilidad física aún no se han medido. La evaluación UA3 completa también requiere resolver la persistencia y sincronización de lecturas sin conexión.
