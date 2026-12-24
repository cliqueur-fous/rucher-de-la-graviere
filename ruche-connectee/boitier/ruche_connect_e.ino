// Balance de ruche connectée : Arduino Nano Every, balance HX711, capteur SHT30, module Bluetooth « ABEILLE ».
//
// Le boîtier pèse tout seul à intervalle régulier et garde ses relevés en mémoire vive, sans téléphone :
// une coupure de courant les efface. Il n'a pas d'horloge : il donne l'âge de chaque relevé, en minutes,
// et le téléphone en déduit la date.
//
// Commandes, par Bluetooth ou par le câble USB (9600 bauds), avec ou sans fin de ligne :
//   start                : pèse et répond
//   zero                 : tare ; ce qui est posé compte pour 0, même après une coupure ; pèse et répond
//   etalon <kg>          : règle l'échelle sur le poids connu posé après la tare ; pèse et répond
//   intervalle <minutes> : temps entre deux relevés automatiques, de 1 à 120
//   journal <démarrage> <numéro> : relevés à partir de ce numéro (tous si le boîtier a redémarré depuis)
// Une pesée : « 41.20kg/58.45%/20.11°C », poids, humidité, température ; « nan » pour un capteur muet.
// Le journal :
//   journal <démarrage> <minutes depuis l'allumage> <intervalle> <premier numéro> <nombre> <programme>
//   <âge>;<pesée>        ou  <âge>;<pesée>;tare
//   fin

#include <EEPROM.h>
#include <HX711.h>
#include <SoftwareSerial.h>
#include <Wire.h>
#include <avr/wdt.h>

const uint8_t PROGRAMME = 3;             // numéro affiché en bas de l'appli : l'augmenter à chaque changement
const uint8_t BROCHE_BLUETOOTH_RX = 3;   // reçoit : relié au TXD du module
const uint8_t BROCHE_BLUETOOTH_TX = 2;   // envoie : relié au RXD du module
const uint8_t BROCHE_BALANCE_DOUT = 4;
const uint8_t BROCHE_BALANCE_SCK = 5;
const uint8_t ADRESSE_SHT30 = 0x44;

const float ECHELLE_DEFAUT = -24000.0;   // unités du HX711 par kg, avant tout étalonnage
const uint8_t LECTURES = 20;             // moyenne d'une pesée, 2 secondes à 10 lectures par seconde
const unsigned long SILENCE_MS = 100;    // une commande sans fin de ligne est finie après ce silence
const unsigned long MINUTE_MS = 60000;
const uint16_t INTERVALLE_DEFAUT = 60;
const uint16_t INTERVALLE_MAX = 120;     // au-delà, les minutes d'un relevé (16 bits) ne suffiraient plus
const uint16_t CAPACITE = 480;           // relevés gardés : 20 jours à un par heure
const int16_t ABSENT = INT16_MIN;
const uint32_t ZERO_ENREGISTRE = 0x52554348;  // marque en EEPROM : « une tare a été enregistrée »

// En EEPROM. Jamais écrite, elle vaut 0xFF partout : échelle « nan », intervalle 65535.
struct Reglages { uint32_t marque; long zero; float echelle; uint16_t intervalle; uint16_t demarrage; };

struct Mesure { float poids; float humidite; float temperature; };

// Une mesure tassée : centièmes, et minute de l'allumage sur 16 bits.
struct Releve { uint16_t minute; int16_t poids; int16_t temperature; uint8_t humidite; bool tare; };

SoftwareSerial bluetooth(BROCHE_BLUETOOTH_RX, BROCHE_BLUETOOTH_TX);
HX711 balance;
Reglages reglages;
Releve releves[CAPACITE];                // le relevé numéro n est dans releves[n % CAPACITE]
uint32_t total = 0;                      // relevés faits depuis l'allumage
uint32_t minutes = 0;                    // depuis l'allumage
uint32_t dernierReleve = 0;              // minute du dernier relevé automatique
unsigned long debutMinute = 0;

void setup()
{
  // Chien de garde : les bibliothèques HX711 et Wire attendent sans limite si un fil bouge en pleine lecture.
  // Bloqué plus de 8 secondes, le boîtier redémarre seul et reprend ses pesées.
  _PROTECTED_WRITE(WDT.CTRLA, WDT_PERIOD_8KCLK_gc);

  Serial.begin(9600);
  bluetooth.begin(9600);
  Wire.begin();
  balance.begin(BROCHE_BALANCE_DOUT, BROCHE_BALANCE_SCK);

  EEPROM.get(0, reglages);
  if (isnan(reglages.echelle)) reglages.echelle = ECHELLE_DEFAUT;
  if (reglages.intervalle > INTERVALLE_MAX) reglages.intervalle = INTERVALLE_DEFAUT;
  reglages.demarrage++;
  EEPROM.put(0, reglages);

  balance.set_scale(reglages.echelle);
  if (reglages.marque == ZERO_ENREGISTRE) balance.set_offset(reglages.zero);
  else if (balance.wait_ready_timeout(1000)) balance.tare(LECTURES);

  noter(mesurer(), false);
}

void loop()
{
  wdt_reset();
  compterMinutes();
  if (minutes - dernierReleve >= reglages.intervalle)
  {
    dernierReleve = minutes;
    noter(mesurer(), false);
  }
  traiterCommande(bluetooth);
  traiterCommande(Serial);
}

void compterMinutes()
{
  while (millis() - debutMinute >= MINUTE_MS)
  {
    debutMinute += MINUTE_MS;
    minutes++;
  }
}

void traiterCommande(Stream &lien)
{
  if (!lien.available()) return;
  String commande = lireCommande(lien);
  unsigned int demarrage;
  unsigned long numero;
  if (commande == "start") envoyerPesee(lien, mesurer());
  else if (commande == "zero") faireLaTare(lien);
  else if (commande.startsWith("etalon ")) etalonner(lien, commande.substring(7).toFloat());
  else if (commande.startsWith("intervalle ")) changerIntervalle(lien, commande.substring(11).toInt());
  else if (sscanf(commande.c_str(), "journal %u %lu", &demarrage, &numero) == 2) envoyerJournal(lien, demarrage, numero);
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
    if (commande.length() < 32) commande += c;
  }
  commande.trim();
  return commande;
}

void faireLaTare(Stream &lien)
{
  if (balance.wait_ready_timeout(1000))            // balance muette : on garde l'ancienne tare
  {
    balance.tare(LECTURES);
    reglages.zero = balance.get_offset();
    reglages.marque = ZERO_ENREGISTRE;
    EEPROM.put(0, reglages);
    Mesure mesure = mesurer();
    noter(mesure, true);
    envoyerPesee(lien, mesure);
  }
  else envoyerPesee(lien, mesurer());
}

// Refusé si l'échelle trouvée s'écarte trop de celle d'origine : poids oublié, ou faute de frappe.
void etalonner(Stream &lien, float kilos)
{
  if (kilos > 0 && balance.wait_ready_timeout(1000))
  {
    float echelle = balance.get_value(LECTURES) / kilos;
    float rapport = echelle / ECHELLE_DEFAUT;
    if (rapport > 0.5 && rapport < 2)
    {
      balance.set_scale(echelle);
      reglages.echelle = echelle;
      EEPROM.put(0, reglages);
    }
  }
  envoyerPesee(lien, mesurer());
}

void changerIntervalle(Stream &lien, long valeur)
{
  if (valeur >= 1 && valeur <= INTERVALLE_MAX)
  {
    reglages.intervalle = valeur;
    EEPROM.put(0, reglages);
  }
  envoyerJournal(lien, reglages.demarrage, total);  // en-tête seul : confirme l'intervalle retenu
}

void envoyerJournal(Stream &lien, uint16_t demarrage, uint32_t numero)
{
  uint32_t premier = total > CAPACITE ? total - CAPACITE : 0;
  if (demarrage == reglages.demarrage && numero > premier) premier = min(numero, total);

  lien.print(F("journal "));
  lien.print(reglages.demarrage); lien.print(' ');
  lien.print(minutes); lien.print(' ');
  lien.print(reglages.intervalle); lien.print(' ');
  lien.print(premier); lien.print(' ');
  lien.print(total - premier); lien.print(' ');
  lien.print(PROGRAMME);
  lien.print(F("\r\n"));
  for (uint32_t n = premier; n < total; n++)
  {
    wdt_reset();                                   // un journal plein dure une vingtaine de secondes
    const Releve &releve = releves[n % CAPACITE];
    Mesure mesure;
    mesure.poids = releve.poids == ABSENT ? NAN : releve.poids / 100.0;
    mesure.temperature = releve.temperature == ABSENT ? NAN : releve.temperature / 100.0;
    mesure.humidite = releve.humidite == UINT8_MAX ? NAN : releve.humidite;
    lien.print((uint16_t)(minutes - releve.minute));
    lien.print(';');
    envoyerValeurs(lien, mesure);
    if (releve.tare) lien.print(F(";tare"));
    lien.print(F("\r\n"));
  }
  lien.print(F("fin\r\n"));
}

void noter(const Mesure &mesure, bool tare)
{
  Releve &releve = releves[total % CAPACITE];
  releve.minute = minutes;
  releve.poids = centiemes(mesure.poids);
  releve.temperature = centiemes(mesure.temperature);
  releve.humidite = isnan(mesure.humidite) ? UINT8_MAX : round(mesure.humidite);
  releve.tare = tare;
  total++;
}

int16_t centiemes(float valeur)
{
  return isnan(valeur) ? ABSENT : (int16_t)constrain(round(valeur * 100), -32000, 32000);
}

Mesure mesurer()
{
  wdt_reset();
  Mesure mesure;
  mesure.poids = balance.wait_ready_timeout(1000) ? balance.get_units(LECTURES) : NAN;
  lireCapteur(mesure.temperature, mesure.humidite);
  return mesure;
}

void envoyerPesee(Stream &lien, const Mesure &mesure)
{
  envoyerValeurs(lien, mesure);
  lien.print(F("\r\n"));
}

void envoyerValeurs(Stream &lien, const Mesure &mesure)
{
  lien.print(mesure.poids, 2);
  lien.print(F("kg/"));
  lien.print(mesure.humidite, 2);
  lien.print(F("%/"));
  lien.print(mesure.temperature, 2);
  lien.print(F("°C"));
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
