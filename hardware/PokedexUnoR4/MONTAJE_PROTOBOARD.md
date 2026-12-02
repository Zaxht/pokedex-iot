# Montaje de la Pokédex en la protoboard

Para la placa con diseño UNO R4 WiFi de la foto, la LCD NDS1602A V2 y un joystick. Coincide con `LiquidCrystal lcd(8, 9, 4, 5, 6, 7)` y `JOY_X=A0`, `JOY_Y=A1`, `JOY_SW=2` del sketch. La ESP32-S3 es el módulo de radio de esta placa; esta asignación no corresponde a una ESP32 independiente.

## Preparar la protoboard

1. Desconectar el USB y cualquier alimentación externa antes de cablear.
2. Girar la protoboard de la foto **90 grados hacia la izquierda**: el número 1 queda a la izquierda, el bloque F–J arriba y A–E abajo. La letra J queda en el borde superior de agujeros y la A en el inferior. A1–E1 están unidos internamente; F1–J1 forman otro grupo independiente. El canal central separa ambos bloques.
3. Conectar **5V de la UNO al riel +** y **GND al riel −** del borde superior. Tras el giro, el riel azul/− está más arriba y el rojo/+ más cerca del bloque F–J. Los rieles no están numerados: cada cable va a un agujero libre del riel indicado. Usar su primer tramo para todo el montaje; no asumir continuidad entre lados o mitades de la protoboard.
4. Insertar los **16 pines de la LCD directamente en A1–A16**, uno por cada número consecutivo. El cuerpo de la pantalla queda hacia fuera del borde inferior de la protoboard. Los jumpers se conectan en E1–E16, que quedan accesibles. Insertar también los cinco pines del único joystick directamente en J27–J31, con el cuerpo hacia fuera del borde superior. Los cinco jumpers salen de F27–F31, que quedan libres.

Esta versión corrige la orientación a partir de la foto cercana de la protoboard. **Sustituye el dibujo anterior que indicaba J1–J16 para la pantalla.** Seguir las letras del [dibujo vigente](montaje-protoboard.png): pantalla A1–A16, jumpers E1–E16, resistencia C15–C18 y un solo joystick insertado en J27–J31, con jumpers desde F27–F31. Los conectores de la placa conservan el orden y el lado de la foto: alimentación y entradas analógicas a la izquierda, digitales a la derecha y USB arriba.

![Montaje de una pantalla y un joystick insertados en la protoboard](montaje-protoboard.png)

[Versión vectorial ampliable](montaje-protoboard.svg).

## LCD insertada: jumpers desde el mismo grupo de cinco agujeros

Identificar primero el pin 1 por la numeración o la etiqueta VSS/GND de la LCD. No deducirlo solo por la orientación de la foto. Estas instrucciones usan el orden estándar de la cabecera de 16 pines.

- LCD 1 / VSS insertado en **A1**; **E1 → riel −**.
- LCD 2 / VDD insertado en **A2**; **E2 → riel +**.
- LCD 3 / VO insertado en **A3**; **E3 → riel −**, contraste máximo temporal.
- LCD 4 / RS insertado en **A4**; **E4 → pin 8 de la UNO**.
- LCD 5 / R/W insertado en **A5**; **E5 → riel −**.
- LCD 6 / E insertado en **A6**; **E6 → pin 9 de la UNO**.
- LCD 7, 8, 9 y 10 / D0–D3 insertados en A7–A10: **sin jumper externo**.
- LCD 11 / D4 insertado en **A11**; **E11 → pin 4 de la UNO**.
- LCD 12 / D5 insertado en **A12**; **E12 → pin 5 de la UNO**.
- LCD 13 / D6 insertado en **A13**; **E13 → pin 6 de la UNO**.
- LCD 14 / D7 insertado en **A14**; **E14 → pin 7 de la UNO**.
- LCD 15 / A, luz positiva, insertado en **A15**; resistencia de **10 kΩ entre C15 y C18**; **E18 → riel +**.
- LCD 16 / K, luz negativa, insertado en **A16**; **E16 → riel −**.

La resistencia no tiene polaridad. Sus patas van a filas distintas (15 y 18); ambas en la misma fila quedarían puenteadas. El usuario dispone de 10 kΩ y 220 kΩ: usar una de **10 kΩ** para esta prueba. No sustituirla por 220 kΩ ni puentearla. Una resistencia de 10 kΩ limita la corriente a menos de 0,5 mA con 5 V, por lo que la luz puede quedar muy tenue o casi apagada. Para brillo normal hace falta una resistencia de menor valor apropiada para la retroiluminación, como la de 330 Ω propuesta inicialmente. Mantener las patas sin tocar filas vecinas. La luz puede verse tenue con esta resistencia, lo que no demuestra un fallo de datos.

Si se incorpora un potenciómetro de 10 kΩ, retirar E3 → riel − y conectar el cursor central a E3, y sus extremos a los rieles + y −. No mantener el puente directo a tierra a la vez.

## Un solo joystick insertado en la protoboard

Los cinco pines del módulo entran en cinco números consecutivos, nunca juntos en una tira F–J del mismo número. Comprobar las etiquetas GND, +5V, VRx, VRy y SW del módulo antes de alimentar.

- GND insertado en **J27**; **F27 → riel −**.
- +5V/VCC insertado en **J28**; **F28 → riel +**.
- VRx insertado en **J29**; **F29 → A0 de la UNO**.
- VRy insertado en **J30**; **F30 → A1 de la UNO**.
- SW insertado en **J31**; **F31 → pin 2 de la UNO**.

SW usa la resistencia interna `INPUT_PULLUP`; no requiere una resistencia externa. Identificar los pines por las etiquetas del módulo, no por el color del cable.

## Primera comprobación

Revisar que no haya un puente directo entre los rieles + y −. Reconectar USB solo después de revisar el cableado. Cargar `PokedexUnoR4.ino` como **Arduino UNO R4 WiFi** con las bibliotecas del README. El mensaje inicial esperado incluye `Pokedex sin BLE` y `Click 3s: vinculo`. Una pantalla iluminada sin texto no confirma que las señales estén bien conectadas.

Este documento describe el montaje propuesto. Aún no se ha verificado físicamente la placa, el contraste, el joystick ni el enlace BLE.
