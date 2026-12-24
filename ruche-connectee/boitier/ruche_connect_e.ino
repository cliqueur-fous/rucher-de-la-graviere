// Balance de ruche connectée : Arduino Nano Every, balance HX711, capteur SHT30, module Bluetooth « ABEILLE ».
//
// Commandes, par Bluetooth ou par le câble USB (9600 bauds), avec ou sans fin de ligne :
//   start : pèse et répond
//   zero  : balance vide, enregistre le zéro (gardé après une coupure), puis pèse et répond
// Réponse : poids, humidité, température, par exemple « 41.20kg/58.45%/20.11°C ».
// Un capteur qui ne répond pas donne « nan » à la place de sa valeur.

#include <EEPROM.h>
#include <HX711.h>
#include <SoftwareSerial.h>
#include <Wire.h>

const uint8_t BROCHE_BLUETOOTH_RX = 3;   // reçoit : relié au TXD du module
const uint8_t BROCHE_BLUETOOTH_TX = 2;   // envoie : relié au RXD du module
const uint8_t BROCHE_BALANCE_DOUT = 4;
const uint8_t BROCHE_BALANCE_SCK = 5;
const uint8_t ADRESSE_SHT30 = 0x44;

const float ECHELLE = -24000.0;          // étalonnage : unités du HX711 par kg
const uint8_t LECTURES = 20;             // moyenne d'une pesée, 2 secondes à 10 lectures par seconde
const unsigned long SILENCE_MS = 100;    // une commande sans fin de ligne est finie après ce silence
const uint32_t ZERO_ENREGISTRE = 0x52554348;  // marque en EEPROM : « un zéro a été enregistré »

struct Zero { uint32_t marque; long valeur; };

SoftwareSerial bluetooth(BROCHE_BLUETOOTH_RX, BROCHE_BLUETOOTH_TX);
HX711 balance;

void setup()
{
  Serial.begin(9600);
  bluetooth.begin(9600);
  Wire.begin();
  balance.begin(BROCHE_BALANCE_DOUT, BROCHE_BALANCE_SCK);
  balance.set_scale(ECHELLE);

  Zero zero;
  EEPROM.get(0, zero);
  if (zero.marque == ZERO_ENREGISTRE) balance.set_offset(zero.valeur);
  else if (balance.wait_ready_timeout(1000)) balance.tare(LECTURES);
}

void loop()
{
  traiterCommande(bluetooth);
  traiterCommande(Serial);
}

void traiterCommande(Stream &lien)
{
  if (!lien.available()) return;
  String commande = lireCommande(lien);
  if (commande == "zero") enregistrerZero();
  else if (commande != "start") return;
  envoyerMesure(lien);
}

String lireCommande(Stream &lien)
{
  String commande = "";
  unsigned long dernier = millis();
  while (millis() - dernier < SILENCE_MS)
  {
    if (!lien.available()) continue;
    char c = lien.read();
    dernier = millis();
    if (c == '\n') break;
    if (commande.length() < 16) commande += c;
  }
  commande.trim();
  return commande;
}

void enregistrerZero()
{
  if (!balance.wait_ready_timeout(1000)) return;   // balance muette : on garde l'ancien zéro
  balance.tare(LECTURES);
  Zero zero = {ZERO_ENREGISTRE, balance.get_offset()};
  EEPROM.put(0, zero);
}

void envoyerMesure(Stream &lien)
{
  float poids = balance.wait_ready_timeout(1000) ? balance.get_units(LECTURES) : NAN;
  float temperature, humidite;
  lireCapteur(temperature, humidite);

  lien.print(poids, 2);
  lien.print(F("kg/"));
  lien.print(humidite, 2);
  lien.print(F("%/"));
  lien.print(temperature, 2);
  lien.print(F("°C\r\n"));
}

// SHT30 : mesure unique, puis 2 octets et un contrôle pour la température, pareil pour l'humidité.
void lireCapteur(float &temperature, float &humidite)
{
  temperature = NAN;
  humidite = NAN;
  Wire.beginTransmission(ADRESSE_SHT30);
  Wire.write(0x2C);
  Wire.write(0x06);
  if (Wire.endTransmission() != 0) return;
  delay(20);
  if (Wire.requestFrom(ADRESSE_SHT30, (size_t)6) != 6) return;

  uint8_t octets[6];
  for (uint8_t &octet : octets) octet = Wire.read();
  if (controle(octets) == octets[2]) temperature = valeurBrute(octets) * 175.0 / 65535.0 - 45.0;
  if (controle(octets + 3) == octets[5]) humidite = valeurBrute(octets + 3) * 100.0 / 65535.0;
}

uint16_t valeurBrute(const uint8_t *octets)
{
  return (uint16_t)octets[0] << 8 | octets[1];
}

// CRC-8 du SHT30 (polynôme 0x31, départ 0xFF) sur deux octets.
uint8_t controle(const uint8_t *octets)
{
  uint8_t crc = 0xFF;
  for (uint8_t i = 0; i < 2; i++)
  {
    crc ^= octets[i];
    for (uint8_t bit = 0; bit < 8; bit++) crc = crc & 0x80 ? crc << 1 ^ 0x31 : crc << 1;
  }
  return crc;
}
