# Boîtier de la balance

Programme : `ruche_connect_e.ino`. Diagnostic par USB : `diagnostic/diagnostic.ino`.

## Matériel, relevé sur le boîtier le 24/12/2026

| Élément | Branchement |
| --- | --- |
| Arduino Nano Every (ATmega4809) | USB, 9600 bauds |
| Balance HX711 | DOUT sur D4, SCK sur D5, 10 lectures par seconde |
| Capteur SHT30 (température, humidité) | I2C, adresse 0x44 |
| Module Bluetooth « ABEILLE » (port série classique, canal 1) | TXD sur D3, RXD sur D2, 9600 bauds |

Étalonnage : −24000 unités du HX711 par kg, valeur relevée dans le programme qui était en service.
À vérifier avec un poids connu : `nouvelle valeur = -24000 × poids affiché / poids réel`.

Le module n'accepte qu'un appareil à la fois : tant qu'un téléphone est connecté, les autres ne le voient pas.
Le code d'appairage `0000` est refusé.

## Commandes

Par Bluetooth ou par USB, avec ou sans fin de ligne :

- `start` : pèse (moyenne de 20 lectures, 2 secondes) et répond.
- `zero` : balance vide, enregistre le zéro en EEPROM, puis pèse et répond.

Réponse : `41.20kg/58.45%/20.11°C` puis `\r\n`. Un capteur qui ne répond pas donne `nan`.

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

Le fichier `.ino` doit être dans un dossier du même nom (`ruche_connect_e/`).

## Pour aller plus loin

1. **Peser tout seul, sans téléphone** : une horloge (DS3231) et une carte SD, une pesée par heure,
   que l'appli récupère à la connexion. Une miellée se voit en heures.
2. **Économiser la batterie** : veille entre deux pesées, HX711 en `power_down()`.
3. **Suivre la ruche depuis la maison** : ESP32 (Wi-Fi), ou LoRa / LTE-M sans Wi-Fi au rucher.
4. **Plusieurs ruches et deux températures** : un HX711 par ruche, une sonde dans le couvain et une dehors.
