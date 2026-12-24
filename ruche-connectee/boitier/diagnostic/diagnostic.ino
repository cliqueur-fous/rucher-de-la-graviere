// Diagnostic du boîtier, par le câble USB (115200 bauds) : module Bluetooth, balance, capteur.
// À flasher à la place du programme normal, le temps du test.
// Envoyer « d » : test complet. Envoyer « p » : écoute de la liaison à chaque vitesse, pendant qu'un
// téléphone ou un ordinateur connecté au module envoie du texte. Un HC-05 ne répond pas au test « AT ».
#include <HX711.h>
#include <SoftwareSerial.h>
#include <Wire.h>

const uint8_t BROCHE_A = 2;
const uint8_t BROCHE_B = 3;
const uint8_t SHT30 = 0x44;
const long VITESSES[] = {9600, 38400, 115200, 57600, 19200, 4800, 2400, 1200};

HX711 balance;

// Tire la broche à 0 un court instant, la relâche, et mesure le temps qu'elle met à remonter.
// Une sortie de module (TXD) remonte tout de suite ; une entrée (RXD) remonte lentement ou pas du tout.
void testerNiveau(uint8_t broche) {
  pinMode(broche, INPUT);
  delay(5);
  int repos = digitalRead(broche);
  digitalWrite(broche, LOW);
  pinMode(broche, OUTPUT);
  delayMicroseconds(5);
  pinMode(broche, INPUT);
  unsigned long debut = micros();
  while (digitalRead(broche) == LOW && micros() - debut < 20000) {}
  unsigned long duree = micros() - debut;
  Serial.print(F("  D")); Serial.print(broche);
  Serial.print(F(" au repos=")); Serial.print(repos);
  Serial.print(F(" remontee="));
  if (duree >= 20000) Serial.println(F("jamais")); else { Serial.print(duree); Serial.println(F(" us")); }
}

// Envoie « AT » au module et affiche ce qui revient. Vrai si le module a répondu OK.
bool essayerAT(uint8_t rx, uint8_t tx, long vitesse, const char *commande) {
  SoftwareSerial module(rx, tx);
  module.begin(vitesse);
  delay(20);
  while (module.available()) module.read();
  module.print(commande);
  String reponse = "";
  unsigned long debut = millis();
  while (millis() - debut < 1100) {
    while (module.available()) reponse += (char)module.read();
  }
  module.end();
  if (reponse.length() == 0) return false;
  Serial.print(F("  rx=D")); Serial.print(rx); Serial.print(F(" tx=D")); Serial.print(tx);
  Serial.print(' '); Serial.print(vitesse); Serial.print(F(" bauds, reponse : "));
  for (unsigned int i = 0; i < reponse.length(); i++) afficher(reponse[i]);
  Serial.println();
  return reponse.indexOf("OK") >= 0;
}

bool chercherModule(uint8_t rx, uint8_t tx) {
  for (long vitesse : VITESSES) {
    if (essayerAT(rx, tx, vitesse, "AT") || essayerAT(rx, tx, vitesse, "AT\r\n")) {
      essayerAT(rx, tx, vitesse, "AT+VERSION");
      essayerAT(rx, tx, vitesse, "AT+VERSION\r\n");
      return true;
    }
  }
  return false;
}

void testerBluetooth() {
  Serial.println(F("[bluetooth]"));
  testerNiveau(BROCHE_A);
  testerNiveau(BROCHE_B);
  if (chercherModule(BROCHE_A, BROCHE_B)) Serial.println(F("  => SoftwareSerial(2, 3)"));
  else if (chercherModule(BROCHE_B, BROCHE_A)) Serial.println(F("  => SoftwareSerial(3, 2)"));
  else Serial.println(F("  => aucune reponse (telephone connecte, module non alimente ou fil coupe)"));
}

void afficher(char c) {
  if (c >= 32 && c < 127) Serial.print(c);
  else { Serial.print('<'); Serial.print((uint8_t)c, HEX); Serial.print('>'); }
}

// Deux secondes par vitesse : affiche ce qui arrive du téléphone et lui envoie la vitesse essayée.
void ecouterLiaison() {
  Serial.println(F("[liaison]"));
  for (long vitesse : VITESSES) {
    SoftwareSerial module(BROCHE_B, BROCHE_A);
    module.begin(vitesse);
    module.print(F("vitesse ")); module.println(vitesse);
    Serial.print(F("  ")); Serial.print(vitesse); Serial.print(F(" bauds, recu : "));
    unsigned long debut = millis();
    while (millis() - debut < 2000) {
      while (module.available()) afficher((char)module.read());
    }
    Serial.println();
    module.end();
  }
}

void testerBalance() {
  Serial.println(F("[balance]"));
  balance.begin(4, 5);
  for (int i = 0; i < 10; i++) {
    unsigned long debut = millis();
    if (!balance.wait_ready_timeout(1000)) { Serial.println(F("  HX711 muet")); return; }
    unsigned long attente = millis() - debut;
    Serial.print(F("  brut=")); Serial.print(balance.read());
    Serial.print(F(" attente=")); Serial.print(attente); Serial.println(F(" ms"));
  }
}

void testerCapteur() {
  Serial.println(F("[i2c]"));
  Wire.begin();
  for (uint8_t adresse = 8; adresse < 120; adresse++) {
    Wire.beginTransmission(adresse);
    if (Wire.endTransmission() == 0) { Serial.print(F("  appareil 0x")); Serial.println(adresse, HEX); }
  }
  Wire.beginTransmission(SHT30);
  Wire.write(0x2C);
  Wire.write(0x06);
  if (Wire.endTransmission() != 0) { Serial.println(F("  SHT30 muet")); return; }
  delay(20);
  if (Wire.requestFrom(SHT30, (size_t)6) != 6) { Serial.println(F("  SHT30 : lecture incomplete")); return; }
  uint8_t d[6];
  for (uint8_t &octet : d) octet = Wire.read();
  Serial.print(F("  temperature=")); Serial.print(((d[0] << 8 | d[1]) & 0xFFFFUL) * 175.0 / 65535.0 - 45.0);
  Serial.print(F(" humidite=")); Serial.println(((d[3] << 8 | d[4]) & 0xFFFFUL) * 100.0 / 65535.0);
}

void diagnostic() {
  Serial.println(F("=== diagnostic du boitier"));
  testerBalance();
  testerCapteur();
  testerBluetooth();
  Serial.println(F("=== fin"));
}

void setup() {
  Serial.begin(115200);
}

void loop() {
  if (!Serial.available()) return;
  char commande = Serial.read();
  delay(20);
  while (Serial.available()) Serial.read();
  if (commande == 'p') { ecouterLiaison(); Serial.println(F("=== fin")); }
  else diagnostic();
}
