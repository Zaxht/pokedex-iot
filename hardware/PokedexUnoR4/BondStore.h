#pragma once
#include <ArduinoBLE.h>
#include <EEPROM.h>

// BLE link keys, not PC/user credentials. Four peers; never print the keys.
// EEPROM is persistent but not protected against someone with physical access.
struct BondRecord {
  uint32_t magic;
  uint8_t address[6], ltk[16], irk[16], flags;
};
static BondRecord bonds[4];
static const uint32_t BOND_MAGIC = 0x504B4201;

static int bondSlot(const uint8_t* address, bool create) {
  for (int i = 0; i < 4; ++i)
    if (bonds[i].magic == BOND_MAGIC && memcmp(bonds[i].address, address, 6) == 0) return i;
  if (!create) return -1;
  for (int i = 0; i < 4; ++i) if (bonds[i].magic != BOND_MAGIC) {
    memset(&bonds[i], 0, sizeof(BondRecord));
    bonds[i].magic = BOND_MAGIC; memcpy(bonds[i].address, address, 6); return i;
  }
  // Do not silently remove another phone's bond.
  return -1;
}
static void setupBondStore() {
  for (int i = 0; i < 4; ++i) EEPROM.get(i * sizeof(BondRecord), bonds[i]);
  BLE.setStoreLTK([](uint8_t* address, uint8_t* key) {
    int i = bondSlot(address, true); if (i < 0) return 0;
    memcpy(bonds[i].ltk, key, 16); bonds[i].flags |= 1;
    EEPROM.put(i * sizeof(BondRecord), bonds[i]); return 1;
  });
  BLE.setGetLTK([](uint8_t* address, uint8_t* key) {
    int i = bondSlot(address, false); if (i < 0 || !(bonds[i].flags & 1)) return 0;
    memcpy(key, bonds[i].ltk, 16); return 1;
  });
  BLE.setStoreIRK([](uint8_t* address, uint8_t* key) {
    int i = bondSlot(address, true); if (i < 0) return 0;
    memcpy(bonds[i].irk, key, 16); bonds[i].flags |= 2;
    EEPROM.put(i * sizeof(BondRecord), bonds[i]); return 1;
  });
  BLE.setGetIRKs([](uint8_t* count, uint8_t** types, uint8_t*** addresses, uint8_t*** keys) {
    *count = 0;
    for (const auto& b : bonds) if (b.magic == BOND_MAGIC && (b.flags & 2)) ++*count;
    *types = new uint8_t[*count]; *addresses = new uint8_t*[*count]; *keys = new uint8_t*[*count];
    int j = 0;
    for (const auto& b : bonds) if (b.magic == BOND_MAGIC && (b.flags & 2)) {
      // ArduinoBLE's callback supplies the identity address but not its type.
      // Its host-side RPA resolution uses the IRK and address (not this type).
      (*types)[j] = 0;
      (*addresses)[j] = new uint8_t[6]; (*keys)[j] = new uint8_t[16];
      memcpy((*addresses)[j], b.address, 6); memcpy((*keys)[j], b.irk, 16); ++j;
    }
    return 1;
  });
}
