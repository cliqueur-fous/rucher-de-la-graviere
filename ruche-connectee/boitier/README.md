# Boîtier de la balance

Programme : `ruche_connect_e.ino`. Diagnostic par USB : `diagnostic/diagnostic.ino`.

## Matériel, relevé sur le boîtier le 24/12/2026

| Élément | Branchement |
| --- | --- |
| Arduino Nano Every (ATmega4809) | USB, 9600 bauds |
| Balance HX711 | DOUT sur D4, SCK sur D5, 10 lectures par seconde |
| Capteur SHT30 (température, humidité) | I2C, adresse 0x44 |
| Module Bluetooth « ABEILLE » (port série classique, canal 1) | TXD sur D3, RXD sur D2, 9600 bauds |

Étalonnage d'origine : −24000 unités du HX711 par kg, valeur relevée dans le programme qui était en service.
Pas encore vérifié avec un poids connu : le faire depuis l'appli (« Étalonner avec un poids connu »).

Le boîtier doit rester alimenté : il garde ses pesées automatiques en mémoire vive. Une coupure efface
celles qui n'ont pas été récupérées ; la tare, l'étalonnage et l'intervalle sont en EEPROM et restent.

Le module n'accepte qu'un appareil à la fois : tant qu'un téléphone est connecté, les autres ne le voient pas.
Le code d'appairage `0000` est refusé.

## Commandes

Par Bluetooth ou par USB, avec ou sans fin de ligne :

- `start` : pèse (moyenne de 20 lectures, 2 secondes) et répond.
- `zero` : tare. Ce qui est posé (rien, ou la ruche) compte pour 0 ; enregistrée en EEPROM, puis pèse et répond.
- `etalon <kg>` : règle l'échelle sur le poids connu posé après la tare, puis pèse et répond. Refusé, sans
  changer l'échelle, si elle s'écarte de plus du simple au double de celle d'origine.
- `intervalle <minutes>` : temps entre deux pesées automatiques, de 1 à 120 (60 au départ). Répond un journal vide.
- `journal <démarrage> <numéro>` : les relevés à partir de ce numéro, ou tous si le boîtier a redémarré depuis.

Une pesée : `41.20kg/58.45%/20.11°C` puis `\r\n`. Un capteur qui ne répond pas donne `nan`.

Le journal, relevé sur le boîtier :

```
journal 4 0 1 2 3 3          démarrage, minutes depuis l'allumage, intervalle, premier numéro, nombre, programme
0;0.00kg/58.00%/20.56°C;tare âge en minutes ; pesée ; « tare » si c'en est une
0;0.00kg/58.00%/20.54°C;tare
0;0.00kg/58.00%/20.57°C;tare
fin
```

## Pesées automatiques

Le boîtier pèse à l'allumage, puis à chaque intervalle, avec ou sans téléphone. Il garde les 480 derniers
relevés : 5 jours à 15 minutes, 10 jours à 30 minutes, 20 jours à une heure, 40 jours à deux heures.
Il n'a pas d'horloge : il donne l'âge de chaque relevé et le téléphone en déduit la date. Son oscillateur dérive
un peu ; l'appli mesure cette dérive entre deux récupérations et la corrige.

Un blocage de plus de 8 secondes (fil de la balance ou du capteur qui bouge pendant une lecture) redémarre le
boîtier tout seul : il perd les relevés non récupérés mais reprend ses pesées.

Ouvrir le port USB depuis un ordinateur redémarre le boîtier, donc efface les relevés non récupérés.

Tant qu'aucun zéro n'a été enregistré, le boîtier refait sa tare à chaque allumage, comme avant :
il faut alors l'allumer balance vide. Une fois `zero` envoyé, il garde son zéro après une coupure.

## Ce qui n'allait pas

- Le fichier transmis en octobre n'était pas le programme en service. Il avait RX et TX inversés
  (`SoftwareSerial(2, 3)`) et un autre étalonnage (20987.22) : le flasher tel quel aurait coupé la liaison.
- Le boîtier répondait avec des unités et dans l'ordre poids, humidité, température. L'appli 2.0 attendait
  des nombres nus dans un autre ordre et rejetait chaque réponse.

## Flasher

```
arduino-cli core install arduino:megaavr
arduino-cli lib install "HX711 Arduino Library"
arduino-cli compile -b arduino:megaavr:nona4809 ruche_connect_e
arduino-cli upload  -b arduino:megaavr:nona4809 -p <port> ruche_connect_e
```

Le fichier `.ino` doit être dans un dossier du même nom (`ruche_connect_e/`). Augmenter `PROGRAMME` à chaque
changement : l'appli affiche ce numéro en bas de l'écran. Le flashage garde la tare et les réglages.

## Pour aller plus loin

1. **Garder les relevés après une coupure** : une petite mémoire FRAM en I2C, à côté du SHT30.
2. **Économiser la batterie** : veille entre deux pesées, HX711 en `power_down()`.
3. **Suivre la ruche depuis la maison** : ESP32 (Wi-Fi), ou LoRa / LTE-M sans Wi-Fi au rucher.
4. **Plusieurs ruches et deux températures** : un HX711 par ruche, une sonde dans le couvain et une dehors.
