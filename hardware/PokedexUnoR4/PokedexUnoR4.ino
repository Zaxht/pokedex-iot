/*
  Pokédex: UNO R4 WiFi (RA4M1 + ESP32-S3 bridge), one joystick and LCD 16x2.
  Select Arduino UNO R4 WiFi, NOT ESP32S3 Dev Module.
  Libraries: ArduinoBLE 2.1.1, LiquidCrystal 1.0.7, ArduinoJson 7.4.3.
  See README.md before wiring. This sketch is for the 16-pin parallel LCD.
*/
#include <ArduinoBLE.h>
#include <ArduinoJson.h>
#include <LiquidCrystal.h>
#include "BondStore.h"

#if !defined(ARDUINO_UNOR4_WIFI)
#error "Select Arduino UNO R4 WiFi (arduino:renesas_uno:unor4wifi)."
#endif

constexpr int JOY_X = A0, JOY_Y = A1, JOY_SW = 2;
LiquidCrystal lcd(8, 9, 4, 5, 6, 7); // RS, E, D4, D5, D6, D7 (board labels)
BLEService service("6e400001-b5a3-f393-e0a9-e50e24dcca9e");
BLECharacteristic rx("6e400002-b5a3-f393-e0a9-e50e24dcca9e", BLEWrite | BLEEncryption, 20);
BLECharacteristic tx("6e400003-b5a3-f393-e0a9-e50e24dcca9e", BLENotify | BLERead | BLEEncryption, 20);
BLEByteCharacteristic auth("6e400004-b5a3-f393-e0a9-e50e24dcca9e", BLERead | BLEEncryption);

char incoming[4097];
size_t incomingSize = 0;
char session[41] = "";
uint32_t sequence = 0, eventNumber = 0;
bool applied = false, active = false, connected = false;
unsigned long lastState = 0, lastHello = 0, lastSample = 0, lastTx = 0;
unsigned long pairUntil = 0, heldSince = 0, lastRawChange = 0;
bool pairingOpened = false, rawPressed = false, stablePressed = false, centered = true;
bool pairingDisplayed = false;
int volume = 70, pokemon = 0, lastX = -1, lastY = -1;
bool lastPressed = false;
char pokemonName[41] = "";
bool revealed = false;

// Bounded queue, 20-byte BLE chunks. Telemetry is optional; ACKs are never silently dropped.
struct Frame { char text[320]; size_t length; };
Frame outgoing[5];
uint8_t queueHead = 0, queueCount = 0;
size_t txOffset = 0;

void lcdLine(uint8_t row, const char* text) {
  lcd.setCursor(0, row);
  uint8_t written = 0;
  for (size_t i = 0; text[i] && written < 16; ++i) {
    uint8_t c = text[i];
    if ((c & 0xC0) == 0x80) continue;
    lcd.write(c >= 32 && c < 127 ? c : '?'); ++written;
  }
  while (written++ < 16) lcd.write(' ');
}
void showState() {
  char line[40];
  if (!active) { lcdLine(0, "Pokedex en pausa"); lcdLine(1, "Abre la app"); return; }
  if (pokemon > 0) snprintf(line, sizeof(line), "%03d %s", pokemon, revealed ? pokemonName : "???");
  else snprintf(line, sizeof(line), "Pokedex BLE");
  lcdLine(0, line);
  snprintf(line, sizeof(line), "Vol:%3d%%  BLE OK", volume); lcdLine(1, line);
}
void resetLink() {
  incomingSize = 0; queueHead = 0; queueCount = 0; txOffset = 0;
  session[0] = 0; sequence = 0; eventNumber = 0; applied = false; active = false;
  pairingDisplayed = false; lastX = -1; lastY = -1; centered = false;
  lcdLine(0, "Pokedex sin BLE"); lcdLine(1, "Click 3s: vinculo");
}
bool enqueue(JsonDocument& doc, bool optional = false) {
  if (!BLE.connected() || !BLE.paired() || !tx.subscribed()) return false;
  if (queueCount == 5) { if (!optional) BLE.disconnect(); return false; }
  Frame& f = outgoing[(queueHead + queueCount) % 5];
  size_t size = measureJson(doc);
  if (size + 1 >= sizeof(f.text)) { BLE.disconnect(); return false; }
  f.length = serializeJson(doc, f.text, sizeof(f.text));
  f.text[f.length++] = '\n'; ++queueCount; return true;
}
void flushTx() {
  if (!queueCount || millis() - lastTx < 10 || !BLE.paired() || !tx.subscribed()) return;
  Frame& f = outgoing[queueHead];
  size_t size = min(size_t(20), f.length - txOffset);
  if (!tx.writeValue(reinterpret_cast<const uint8_t*>(f.text + txOffset), size)) { BLE.disconnect(); return; }
  lastTx = millis(); txOffset += size;
  if (txOffset == f.length) { queueHead = (queueHead + 1) % 5; --queueCount; txOffset = 0; }
}
void hello() {
  JsonDocument doc; doc["v"] = 1; doc["type"] = "hello";
  auto caps = doc["capabilities"].to<JsonObject>();
  caps["display"] = true; caps["audio"] = false; caps["leds"] = false;
  caps["buttons"] = true; caps["knob"] = true;
  enqueue(doc, true);
}
void acceptState() {
  JsonDocument doc;
  if (deserializeJson(doc, incoming, incomingSize) || !doc["v"].is<int>() || doc["v"].as<int>() != 1 ||
      !doc["type"].is<const char*>() || strcmp(doc["type"], "state") != 0 ||
      !doc["session"].is<const char*>() || !doc["seq"].is<uint32_t>() || !doc["state"].is<JsonObject>()) return;
  const char* candidate = doc["session"]; size_t length = strlen(candidate);
  uint32_t seq = doc["seq"];
  if (length != 36 || seq == 0 || (session[0] && strcmp(session, candidate)) || (applied && seq <= sequence)) return;
  JsonObject state = doc["state"];
  if (!state["active"].is<bool>() || !state["revealed"].is<bool>() || !state["volume"].is<int>() ||
      !state["name"].is<const char*>() || !state["description"].is<const char*>() ||
      (!state["pokemon"].isNull() && !state["pokemon"].is<int>())) return;
  int id = state["pokemon"].isNull() ? 0 : state["pokemon"].as<int>();
  int nextVolume = state["volume"]; bool nextRevealed = state["revealed"];
  const char* name = state["name"]; const char* description = state["description"];
  if (id < 0 || id > 151 || nextVolume < 0 || nextVolume > 100 || strlen(name) > 40 || strlen(description) > 2000 ||
      (nextRevealed && id == 0) || (!nextRevealed && (name[0] || description[0]))) return;
  if (!session[0]) { strcpy(session, candidate); eventNumber = 0; }
  sequence = seq; volume = nextVolume; pokemon = id; revealed = nextRevealed;
  strncpy(pokemonName, name, sizeof(pokemonName) - 1); pokemonName[40] = 0;
  active = state["active"]; applied = true; lastState = millis(); pairingDisplayed = false;
  showState(); // Confirm only after the LCD state has been applied.
  JsonDocument ack; ack["v"] = 1; ack["type"] = "ack"; ack["session"] = session; ack["seq"] = sequence;
  enqueue(ack);
}
void onWrite(BLEDevice central, BLECharacteristic characteristic) {
  if (!BLE.paired()) { central.disconnect(); return; }
  const uint8_t* bytes = characteristic.value();
  for (int i = 0; i < characteristic.valueLength(); ++i) {
    if (bytes[i] == '\n') {
      incoming[incomingSize] = 0;
      if (incomingSize) acceptState();
      incomingSize = 0;
    } else if (bytes[i] != '\r') {
      if (bytes[i] == 0 || incomingSize == sizeof(incoming) - 1) { central.disconnect(); incomingSize = 0; return; }
      incoming[incomingSize++] = char(bytes[i]);
    }
  }
}
void input(const char* action, int value = 0) {
  if (!active || !applied || !BLE.paired()) return;
  JsonDocument doc; doc["v"] = 1; doc["type"] = "input"; doc["session"] = session;
  doc["seq"] = sequence; doc["event"] = ++eventNumber; doc["action"] = action; doc["value"] = value;
  enqueue(doc);
}
void joystick() {
  bool pressed = digitalRead(JOY_SW) == LOW;
  if (pressed != rawPressed) { rawPressed = pressed; lastRawChange = millis(); }
  if (millis() - lastRawChange >= 35 && stablePressed != rawPressed) {
    stablePressed = rawPressed;
    if (stablePressed && active && applied) input("SCAN");
  }
  if (!BLE.paired()) {
    if (pressed && !heldSince) heldSince = millis();
    if (!pressed) { heldSince = 0; pairingOpened = false; }
    if (heldSince && !pairingOpened && millis() - heldSince >= 3000) {
      pairingOpened = true; pairUntil = millis() + 60000; BLE.setPairable(YES);
      lcdLine(0, "Vincular: 60 seg"); lcdLine(1, "Busca en la app");
      Serial.println("Vinculacion abierta durante 60 segundos.");
    }
  }
  if (millis() - lastSample < 250 || !active || !applied || !BLE.paired()) return;
  lastSample = millis();
  int x = analogRead(JOY_X), y = analogRead(JOY_Y);
  bool neutral = x > 1300 && x < 2800 && y > 1300 && y < 2800;
  if (neutral) centered = true;
  else if (centered) {
    centered = false;
    if (x > 3300) input("NEXT");
    else if (x < 800) input("PREVIOUS");
    else if (y < 800) input("VOLUME", min(100, volume + 5));
    else if (y > 3300) input("VOLUME", max(0, volume - 5));
  }
  if (lastX < 0 || abs(x - lastX) >= 32 || abs(y - lastY) >= 32 || stablePressed != lastPressed) {
    JsonDocument doc; doc["v"] = 1; doc["type"] = "joystick"; doc["session"] = session;
    doc["seq"] = sequence; doc["x"] = x; doc["y"] = y; doc["pressed"] = stablePressed;
    if (enqueue(doc, true)) { lastX = x; lastY = y; lastPressed = stablePressed; }
  }
}
void setup() {
  pinMode(JOY_SW, INPUT_PULLUP); analogReadResolution(12);
  Serial.begin(115200); // Do not wait for the USB monitor: the board works on USB power alone.
  lcd.begin(16, 2); lcdLine(0, "Pokedex UNO R4"); lcdLine(1, "Iniciando BLE...");
  setupBondStore();
  BLE.setDisplayCode([](uint32_t code) {
    char line[17]; snprintf(line, sizeof(line), "Codigo: %06lu", (unsigned long)code);
    lcdLine(0, line); lcdLine(1, "Click si igual");
    Serial.println(line); Serial.println("Comprueba que coincide con Android; pulsa el joystick para aceptar.");
    pairingDisplayed = true;
  });
  BLE.setBinaryConfirmPairing([]() {
    if (!pairingDisplayed || !pairUntil || int32_t(pairUntil - millis()) <= 0) return false;
    unsigned long start = millis();
    // A fresh click, not the 3-second press which opened pairing.
    while (digitalRead(JOY_SW) == LOW && millis() - start < 5000) delay(5);
    if (digitalRead(JOY_SW) == LOW) return false;
    while (millis() - start < 25000) {
      if (digitalRead(JOY_SW) == LOW) {
        delay(40);
        if (digitalRead(JOY_SW) == LOW) {
          pairingDisplayed = false; centered = false; stablePressed = true; rawPressed = true;
          return true;
        }
      }
      delay(5);
    }
    pairingDisplayed = false; return false;
  });
  if (!BLE.begin()) {
    lcdLine(0, "Error modulo BLE"); lcdLine(1, "Ver monitor USB");
    Serial.println("BLE.begin fallo. Selecciona UNO R4 WiFi y comprueba firmware de conectividad >= 0.2.0.");
    while (true) delay(1000);
  }
  BLE.setPairable(NO);
  BLE.setLocalName("Pokedex-R4"); BLE.setDeviceName("Pokedex-R4"); BLE.setAdvertisedService(service);
  service.addCharacteristic(rx); service.addCharacteristic(tx); service.addCharacteristic(auth);
  BLE.addService(service); auth.writeValue(uint8_t(1)); rx.setEventHandler(BLEWritten, onWrite);
  BLE.setEventHandler(BLEConnected, [](BLEDevice central) {
    resetLink(); connected = true; lastState = millis();
    lcdLine(0, "Conectando BLE"); lcdLine(1, "Confirma vinculo");
  });
  BLE.setEventHandler(BLEDisconnected, [](BLEDevice central) { connected = false; resetLink(); BLE.advertise(); });
  BLE.advertise(); resetLink();
  Serial.println("Pokedex-R4 lista. Mantener SW 3 segundos para permitir un nuevo celular.");
}
void loop() {
  BLE.poll(); joystick();
  if (pairUntil && (int32_t(pairUntil - millis()) <= 0 || BLE.paired())) {
    pairUntil = 0; BLE.setPairable(NO);
    if (!connected) resetLink();
  }
  if (connected && !applied && BLE.paired() && tx.subscribed() && millis() - lastHello >= 1000) {
    lastHello = millis(); hello();
  }
  flushTx();
  if (connected && ((applied && millis() - lastState > 6000) || (!applied && millis() - lastState > 90000))) BLE.disconnect();
  delay(1);
}
