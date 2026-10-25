# Boîtier de la balance : audit du programme

Programme : `ruche_connect_e.ino`. Matériel d'après le code : Arduino, balance HX711
(broches 4 et 5), capteur de température et d'humidité SHT30 en I2C (adresse 0x44),
module Bluetooth HC-06 sur un port série logiciel (broches 2 et 3, 9600 bauds).

Le boîtier n'est pas reflashé pour l'instant : l'appli fonctionne avec ce programme tel quel.
Ce qui suit sert pour la prochaine version.

## À corriger, par ordre d'importance

### 1. Le zéro est refait à chaque allumage

`setup()` appelle `scale.tare(1000)`. Allumé avec la ruche dessus (coupure, changement de
batterie, redémarrage), le boîtier prend le poids de la ruche pour zéro et affiche ensuite
environ 0 kg. Le suivi du poids dans le temps est alors perdu, et l'appli ne peut pas le rattraper.

Correction : mesurer le zéro une fois, balance vide, et le garder en EEPROM.

```cpp
#include <EEPROM.h>
long zero;                                   // lecture brute du HX711, balance vide

void setup() {
  // ...
  scale.begin(4, 5);
  EEPROM.get(0, zero);
  scale.set_offset(zero);                    // plus de tare() au démarrage
  scale.set_scale(20987.22);
}

void faireLeZero() {                         // appelé sur la commande « zero »
  zero = scale.read_average(20);
  scale.set_offset(zero);
  EEPROM.put(0, zero);
}
```

### 2. La température n'est jamais envoyée

`Get_Temp_humi(float Value1, float &Value2)` reçoit la température par copie : la valeur
calculée reste dans la fonction et la variable globale `Temperature` reste à 0.
Le boîtier envoie donc toujours `0.00`.

Correction : `void Get_Temp_humi(float &Value1, float &Value2)`.

### 3. Une pesée dure environ 1 min 40

`scale.get_units(1000)` fait la moyenne de 1 000 lectures. Un HX711 réglé à 10 lectures par
seconde (broche RATE à la masse, le cas des modules courants) met environ 100 secondes.
20 lectures (2 secondes) suffisent largement pour une ruche, ou la médiane de 15 lectures
pour écarter un à-coup (vent, abeilles sur le plateau).

### 4. N'importe quel message lance une mesure

`loop()` mesure dès que quelque chose arrive, sans lire le contenu. Impossible d'ajouter
d'autres commandes (zéro, calibration). Correction : lire une ligne et la comparer.

```cpp
String commande = hc06.readStringUntil('\n');
commande.trim();
if (commande == "start") { /* pesée */ }
else if (commande == "zero") { faireLeZero(); hc06.println("ok"); }
```

L'appli envoie aujourd'hui `start` sans fin de ligne : `readStringUntil` le rend quand même
après une seconde. La version suivante de l'appli enverra `start\n`, puis `zero\n` pour la
remise à zéro, qui passera alors du téléphone au boîtier.

### 5. La ligne envoyée finit par un `/` en trop

`Trame()` écrit `poids/température/humidité/` puis `\r\n`. Avec ce `/` final, l'ancienne
appli découpait 4 morceaux au lieu de 3 et affichait « erreur » à chaque ligne complète.
Elle affichait aussi la température à la place de l'humidité, et inversement.
La nouvelle appli tolère le `/` final ; autant l'enlever.

### 6. Un capteur en panne envoie de fausses valeurs

- SHT30 : si la lecture échoue (`Wire.available() != 6`), `data[]` n'est pas initialisé et
  le calcul donne n'importe quoi. Le CRC envoyé par le capteur n'est pas vérifié.
- HX711 : si `scale.is_ready()` est faux, l'ancien poids remis à 0 par `Trame()` part tel quel.

Correction : envoyer `nan` dans ces cas (l'appli l'affiche comme une valeur absente), et
utiliser `scale.wait_ready_timeout(1000)` avant de peser.

### 7. Petites choses

- `Serial.print(Value1, Value2)` imprime la température avec autant de décimales que
  l'humidité (ex. 61) : à remplacer par deux `Serial.println`, ou à retirer.
- `return 0;` dans des fonctions `void` : ça ne compile que grâce à la tolérance de
  l'environnement Arduino. À retirer.
- `delay(500)` après la commande au SHT30 : 20 ms suffisent.
- Les concaténations de `String` fragmentent la mémoire d'un Arduino qui tourne des mois :
  envoyer les valeurs directement avec `hc06.print(Weight, 2); hc06.print('/'); ...`.

## Pour aller plus loin

Dans l'ordre, chaque étape garde la précédente.

1. **Reflasher avec les corrections ci-dessus.** Zéro fixe, température, pesée en 2 secondes,
   commandes. C'est le gros du gain, sans changer de matériel.
2. **Peser tout seul, sans téléphone.** Ajouter une horloge (DS3231) et une carte SD :
   le boîtier pèse toutes les heures et garde l'historique. L'appli le récupère à la connexion.
   C'est là que la courbe devient vraiment parlante : une miellée se voit en heures.
3. **Économiser la batterie.** Aujourd'hui l'Arduino et le HC-06 sont allumés en permanence.
   Mise en veille entre deux pesées, HX711 en `power_down()`, module Bluetooth alimenté
   seulement à la demande. Avec un petit panneau solaire, le boîtier tient l'année.
4. **Suivre la ruche depuis la maison.** Passer à un ESP32 (Wi-Fi et Bluetooth intégrés),
   ou LoRa / LTE-M si le rucher n'a pas de Wi-Fi. Les pesées partent vers un serveur ;
   le poids peut alors s'afficher sur lerucherdelagraviere.fr.
5. **Plusieurs ruches et deux températures.** Un HX711 par ruche ; une sonde dans la ruche
   (couvain vers 35 °C, signe de colonie en bonne santé) et une dehors, pour séparer la météo
   de ce qui se passe à l'intérieur et corriger la légère dérive des capteurs de poids avec
   la température.
